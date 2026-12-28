package main

import (
	"bytes"
	"context"
	"fmt"
	"io"
	"math/rand"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
	"time"
)

const chromeUA = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36"

func TestSequentialWindowGrows(t *testing.T) {
	now := time.Now()
	pos, total := int64(0), int64(400<<20)
	for i, want := range []int64{1 << 20, 2 << 20, 4 << 20, 6 << 20, 6 << 20} {
		win, jumpy := nextWindow("seq", pos, now)
		if win != want || jumpy {
			t.Fatalf("step %d: %d want %d", i, win, want)
		}
		end := windowEnd(pos, win, total)
		noteWindowEnd("seq", pos, end+1)
		pos = end + 1
	}
}

// Replays the pattern seen in production: audio at 57MB, video at 268MB, by turns.
func TestInterleavedReaderWastesLittle(t *testing.T) {
	now, total := time.Now(), int64(625484010)
	audio, video := int64(57049088), int64(268206080)
	var used, sent int64
	for i := 0; i < 200; i++ {
		now = now.Add(600 * time.Millisecond)
		p, step := &audio, int64(130_000)
		if i%2 == 1 {
			p, step = &video, 420_000
		}
		win, _ := nextWindow("jump", *p, now)
		end := windowEnd(*p, win, total)
		noteWindowEnd("jump", *p, end+1)
		n := min(step, end+1-*p)
		used += n
		sent += end + 1 - *p
		*p += n
	}
	if r := float64(sent) / float64(used); r > 2.6 {
		t.Fatalf("overhead x%.1f", r)
	} else {
		t.Logf("overhead x%.2f (fixed 6MB window: x%.1f)", r, float64(200*6<<20)/float64(used))
	}
}

func TestWindowEnd(t *testing.T) {
	total := int64(100 << 20)
	if e := windowEnd(99<<20, 256<<10, total); e != total-1 {
		t.Fatal("tail read must run to the end", e)
	}
	if e := windowEnd(300<<10, 256<<10, total); (e+1)%(64<<10) != 0 || e < 556<<10-1 {
		t.Fatal(e)
	}
	if !openEnded("bytes=5-") || openEnded("bytes=5-9") || openEnded("bytes=-5") || openEnded("") {
		t.Fatal("openEnded")
	}
	if isChromium(chromeUA+" DarkMora/2.4") || !isChromium(chromeUA) || !isChromium("Mozilla/5.0 (Linux; Android 15; K) Telegram-Android/1.8.6 (Xiaomi)") {
		t.Fatal("isChromium")
	}
}

func TestPacer(t *testing.T) {
	p := &pacer{burst: 1000, rate: 10000}
	t0 := time.Now()
	p.wait(context.Background(), 1000)
	if time.Since(t0) > 20*time.Millisecond {
		t.Fatal("burst was delayed")
	}
	p.wait(context.Background(), 1000)
	if d := time.Since(t0); d < 80*time.Millisecond || d > 400*time.Millisecond {
		t.Fatal(d)
	}
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	if p.wait(ctx, 1_000_000) {
		t.Fatal("cancel ignored")
	}
}

func readAll(t *testing.T, url, ua string, total int) []byte {
	t.Helper()
	var got []byte
	for len(got) < total {
		req, _ := http.NewRequest("GET", url, nil)
		req.Header.Set("Range", fmt.Sprintf("bytes=%d-", len(got)))
		req.Header.Set("User-Agent", ua)
		res, err := http.DefaultClient.Do(req)
		if err != nil {
			t.Fatal(err)
		}
		b, err := io.ReadAll(res.Body)
		res.Body.Close()
		want := fmt.Sprintf("bytes %d-%d/%d", len(got), len(got)+len(b)-1, total)
		if err != nil || res.StatusCode != 206 || res.Header.Get("Content-Range") != want {
			t.Fatal(err, res.StatusCode, res.Header.Get("Content-Range"), want)
		}
		got = append(got, b...)
	}
	return got
}

// Both sources (whole file on SSD, 1MB blocks in SHM) must return the exact bytes.
func TestHandlerBytes(t *testing.T) {
	shmDir, transcodedDir, streamSecret = t.TempDir(), t.TempDir(), "test"
	data := make([]byte, 9<<20)
	rand.New(rand.NewSource(1)).Read(data)
	os.WriteFile(filepath.Join(transcodedDir, ssdFileName(71)), data, 0644)
	for off := 0; off < len(data); off += chunkSize {
		os.WriteFile(filepath.Join(shmDir, fmt.Sprintf("blk_72_%d.bin", off)), data[off:min(off+chunkSize, len(data))], 0644)
	}
	os.WriteFile(filepath.Join(shmDir, "tail_72.bin"), data[len(data)-tailCacheSize:], 0644)
	metaCache[72] = mediaMeta{size: int64(len(data)), mime: "video/mp4", ts: time.Now()}
	srv := httptest.NewServer(http.HandlerFunc(handleStream))
	defer func() {
		srv.Close()
		for { // background prefetch still reads shmDir
			prefetchMu.Lock()
			n := len(activePrefetch)
			prefetchMu.Unlock()
			if n == 0 {
				return
			}
			time.Sleep(5 * time.Millisecond)
		}
	}()
	for _, id := range []int{71, 72} {
		u := fmt.Sprintf("%s/stream/%d", srv.URL, id)
		if !bytes.Equal(readAll(t, u, chromeUA, len(data)), data) {
			t.Fatal("chromium bytes differ", id)
		}
		if !bytes.Equal(readAll(t, u, chromeUA+" DarkMora/2.4", len(data)), data) {
			t.Fatal("app bytes differ", id)
		}
		for _, r := range [][2]int{{1234567, 3456789}, {0, 1}, {len(data) - 5, len(data) - 1}, {6 << 20, 8<<20 + 77}} {
			req, _ := http.NewRequest("GET", u, nil)
			req.Header.Set("Range", fmt.Sprintf("bytes=%d-%d", r[0], r[1]))
			res, err := http.DefaultClient.Do(req)
			if err != nil {
				t.Fatal(err)
			}
			b, _ := io.ReadAll(res.Body)
			res.Body.Close()
			if !bytes.Equal(b, data[r[0]:r[1]+1]) {
				t.Fatal("explicit range differs", id, r, len(b))
			}
		}
		res, err := http.Get(u)
		if err != nil {
			t.Fatal(err)
		}
		b, _ := io.ReadAll(res.Body)
		res.Body.Close()
		if res.StatusCode != 200 || !bytes.Equal(b, data) {
			t.Fatal("full body differs", id)
		}
	}
}
