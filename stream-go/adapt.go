package main

import (
	"context"
	"io"
	"net/http"
	"os"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Many source files keep audio and video far apart. Chromium then jumps between the two
// places and drops each response after a few hundred KB, so a fixed 6MB window was ~80%
// waste. The window now follows what the client really consumed: it doubles while reading
// is sequential and shrinks to about twice the used part when the client jumps away.
const (
	adaptMinWindow  = 256 * 1024
	adaptInitWindow = 1024 * 1024
	adaptMaxWindow  = 6 * 1024 * 1024
	adaptHeadTTL    = 3 * time.Minute
	adaptMaxHeads   = 6
	adaptMaxClients = 3000
	adaptSlack      = 64 * 1024

	paceBytesPerSec = 2_500_000 // about 5x the bitrate of a typical episode
	paceJumpRate    = 1_250_000 // for readers that keep dropping responses
	paceBurst       = 6 * 1024 * 1024
	dlBytesPerSec   = 8_000_000
	dlBurst         = 16 * 1024 * 1024
)

type readHead struct {
	start, end, win int64 // end is exclusive
	ts              time.Time
}

type clientHeads struct {
	heads []readHead
	ts    time.Time
}

var (
	adaptMu      sync.Mutex
	adaptClients = make(map[string]*clientHeads)

	statWinShrunk atomic.Int64
	statPacedMs   atomic.Int64
)

// nextWindow returns how much to send for a read starting at `start`, and whether the
// client dropped most of its previous response at this position.
func nextWindow(key string, start int64, now time.Time) (win int64, jumpy bool) {
	adaptMu.Lock()
	defer adaptMu.Unlock()

	c := adaptClients[key]
	if c == nil {
		if len(adaptClients) >= adaptMaxClients {
			for k, v := range adaptClients {
				if now.Sub(v.ts) > adaptHeadTTL {
					delete(adaptClients, k)
				}
			}
			if len(adaptClients) >= adaptMaxClients {
				adaptClients = make(map[string]*clientHeads)
			}
		}
		c = &clientHeads{}
		adaptClients[key] = c
	}
	c.ts = now

	best, oldest := -1, 0
	for i, h := range c.heads {
		if h.ts.Before(c.heads[oldest].ts) {
			oldest = i
		}
		if now.Sub(h.ts) > adaptHeadTTL || start < h.start-adaptInitWindow || start > h.end+adaptSlack {
			continue
		}
		if best < 0 || h.start > c.heads[best].start {
			best = i
		}
	}

	win = adaptInitWindow
	if best >= 0 {
		h := c.heads[best]
		if start >= h.end-adaptSlack {
			win = min(h.win*2, adaptMaxWindow)
		} else {
			win, jumpy = min(max((start-h.start)*2, adaptMinWindow), adaptMaxWindow), true
			if win < h.win {
				statWinShrunk.Add(1)
			}
		}
	}
	nh := readHead{start: start, end: start + win, win: win, ts: now}
	switch {
	case best >= 0:
		c.heads[best] = nh
	case len(c.heads) < adaptMaxHeads:
		c.heads = append(c.heads, nh)
	default:
		c.heads[oldest] = nh
	}
	return win, jumpy
}

// noteWindowEnd records the end really sent, after alignment or clamping to the file end.
func noteWindowEnd(key string, start, end int64) {
	adaptMu.Lock()
	defer adaptMu.Unlock()
	if c := adaptClients[key]; c != nil {
		for i := range c.heads {
			if c.heads[i].start == start {
				c.heads[i].end = end
			}
		}
	}
}

// windowEnd picks the inclusive last byte. Ends sit on block borders so the next read
// starts on one; a read near the end of the file (moov atom) always runs to the end.
func windowEnd(start, win, total int64) int64 {
	if total-start <= win+tailCacheSize {
		return total - 1
	}
	align := int64(seekFirstChunk)
	if win >= chunkAlign {
		align = chunkAlign
	}
	end := (start + win + align - 1) / align * align
	return min(end, total) - 1
}

// openEnded reports "bytes=N-".
func openEnded(hdr string) bool {
	m := rangeRegex.FindStringSubmatch(strings.TrimSpace(hdr))
	return len(m) == 3 && m[1] != "" && m[2] == ""
}

// isChromium is true for browsers known to continue after a shortened 206. The native app
// uses a Chrome-like agent but reads a short 206 as end of file, so it is excluded.
func isChromium(ua string) bool {
	if strings.Contains(ua, "DarkMora/") {
		return false
	}
	// Telegram's in-app browser is a Chromium WebView that leaves "Chrome/" out of its agent.
	return strings.Contains(ua, "Chrome/") || strings.Contains(ua, "Telegram-Android/")
}

// pacer sends a burst at full speed and then holds a steady rate, so data that the viewer
// never watches is not pushed into proxy buffers.
type pacer struct {
	burst, rate int64
	sent        int64
	t0          time.Time
}

func (p *pacer) wait(ctx context.Context, n int64) bool {
	p.sent += n
	over := p.sent - p.burst
	if over <= 0 {
		p.t0 = time.Time{}
		return ctx.Err() == nil
	}
	if p.t0.IsZero() {
		p.t0 = time.Now()
	}
	d := time.Duration(float64(over)/float64(p.rate)*float64(time.Second)) - time.Since(p.t0)
	if d <= 0 {
		return ctx.Err() == nil
	}
	t := time.NewTimer(d)
	defer t.Stop()
	select {
	case <-t.C:
		statPacedMs.Add(d.Milliseconds())
		return true
	case <-ctx.Done():
		return false
	}
}

// copyFilePart sends [off, off+n) of f; io.CopyN on a plain file uses sendfile.
func copyFilePart(ctx context.Context, w http.ResponseWriter, f *os.File, off, n int64, p *pacer) (int64, error) {
	if _, err := f.Seek(off, io.SeekStart); err != nil {
		return 0, err
	}
	fl, _ := w.(http.Flusher)
	var done int64
	for done < n {
		if !p.wait(ctx, 0) {
			return done, context.Canceled
		}
		m, err := io.CopyN(w, f, min(n-done, chunkSize))
		done += m
		statBytes.Add(m)
		if err != nil {
			return done, err
		}
		if fl != nil {
			fl.Flush()
		}
		if !p.wait(ctx, m) {
			return done, context.Canceled
		}
	}
	return done, nil
}

// openBlock opens a cached 1MB block and marks it as recently used.
func openBlock(path string) *os.File {
	f, err := os.Open(path)
	if err != nil {
		return nil
	}
	if fi, err := f.Stat(); err == nil && time.Since(fi.ModTime()) > 3*time.Second {
		now := time.Now()
		_ = os.Chtimes(path, now, now)
	}
	return f
}
