package main

import (
	"context"
	"crypto/hmac"
	"encoding/json"
	"errors"
	"fmt"
	"log"
	"net/http"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/gotd/td/tgerr"
)

type extTenantConfig struct {
	Secret    string   `json:"secret"`
	ChannelID int64    `json:"channel_id"`
	BotTokens []string `json:"bot_tokens"`
}

var (
	extAnitoobCfg  *extTenantConfig
	extAnitoobPool = &BotPool{}
	extMetaMu      sync.RWMutex
	extMetaCache   = make(map[int]struct {
		size int64
		mime string
		ts   time.Time
	})
	extInflightMu     sync.Mutex
	extInflightChunks = make(map[[2]int64]*inflightCall)
)

func initExtAnitoob(ctx context.Context) {
	cfgPath := filepath.Join(baseDir, "stream_go", "ext_anitoob.json")
	raw, err := os.ReadFile(cfgPath)
	if err != nil {
		log.Printf("[ext:anitoob] config not found (%s), disabled", cfgPath)
		return
	}
	var cfg extTenantConfig
	if err := json.Unmarshal(raw, &cfg); err != nil || cfg.Secret == "" || cfg.ChannelID == 0 || len(cfg.BotTokens) == 0 {
		log.Printf("[ext:anitoob] invalid config, disabled")
		return
	}
	extAnitoobCfg = &cfg
	log.Printf("[ext:anitoob] initializing isolated pool with %d bots for channel %d", len(cfg.BotTokens), cfg.ChannelID)
	extAnitoobPool.init(ctx, cfg.BotTokens)
}

func verifyExtAnitoobSig(msgID int, expStr, sig string) bool {
	if extAnitoobCfg == nil || msgID <= 0 || expStr == "" || sig == "" {
		return false
	}
	exp, err := strconv.ParseInt(expStr, 10, 64)
	if err != nil || time.Now().Unix() > exp {
		return false
	}
	expected := hmacHex(extAnitoobCfg.Secret, fmt.Sprintf("anitoob:%d:%d", msgID, exp))
	return hmac.Equal([]byte(expected), []byte(sig))
}

func getExtAnitoobMeta(ctx context.Context, msgID int) (int64, string, error) {
	extMetaMu.RLock()
	if m, ok := extMetaCache[msgID]; ok && time.Since(m.ts) < 30*time.Minute {
		extMetaMu.RUnlock()
		return m.size, m.mime, nil
	}
	extMetaMu.RUnlock()

	excluded := make(map[*BotWorker]bool)
	maxAttempts := max(3, len(extAnitoobPool.workers))
	for attempt := 0; attempt < maxAttempts; attempt++ {
		w := extAnitoobPool.getBestWorker(excluded, msgID)
		if w == nil {
			break
		}
		cctx, cancel := context.WithTimeout(ctx, 5*time.Second)
		doc, err := w.getDoc(cctx, extAnitoobCfg.ChannelID, msgID, false)
		cancel()
		if err != nil || doc == nil {
			w.setCooldown(15 * time.Second)
			excluded[w] = true
			continue
		}
		mime := doc.MimeType
		if !strings.HasPrefix(mime, "video/") {
			mime = "video/mp4"
		}
		extMetaMu.Lock()
		if len(extMetaCache) > 1000 {
			extMetaCache = make(map[int]struct {
				size int64
				mime string
				ts   time.Time
			})
		}
		extMetaCache[msgID] = struct {
			size int64
			mime string
			ts   time.Time
		}{size: doc.Size, mime: mime, ts: time.Now()}
		extMetaMu.Unlock()
		return doc.Size, mime, nil
	}
	return 0, "", errors.New("ext media not found")
}

// Isolated Singleflight + /dev/shm 1MB block cache (ext_anitoob_ prefix, never collides with DarkMora)
func fetchExtAnitoobBlock(ctx context.Context, msgID int, alignedOffset int64, limit int) ([]byte, error) {
	blkPath := filepath.Join(shmDir, fmt.Sprintf("ext_anitoob_blk_%d_%d.bin", msgID, alignedOffset))
	if limit == chunkSize && alignedOffset%chunkAlign == 0 {
		if b, err := os.ReadFile(blkPath); err == nil && len(b) > 0 {
			return b, nil
		}
	}

	key := [2]int64{int64(msgID), alignedOffset*10 + int64(limit/seekFirstChunk)}
	extInflightMu.Lock()
	if call, ok := extInflightChunks[key]; ok {
		extInflightMu.Unlock()
		select {
		case <-call.done:
			return call.data, call.err
		case <-ctx.Done():
			return nil, ctx.Err()
		}
	}
	call := &inflightCall{done: make(chan struct{})}
	extInflightChunks[key] = call
	extInflightMu.Unlock()

	defer func() {
		close(call.done)
		extInflightMu.Lock()
		delete(extInflightChunks, key)
		extInflightMu.Unlock()
	}()

	// The block is shared: finish it even if the viewer who started it leaves.
	ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), blockFetchTimeout)
	defer cancel()

	select {
	case globalFetchSem <- struct{}{}:
		defer func() { <-globalFetchSem }()
	case <-ctx.Done():
		call.err = ctx.Err()
		return nil, ctx.Err()
	}

	excluded := make(map[*BotWorker]bool)
	var lastErr error
	maxAttempts := max(4, len(extAnitoobPool.workers))
	for attempt := 0; attempt < maxAttempts; attempt++ {
		w := extAnitoobPool.getBestWorker(excluded, msgID)
		if w == nil {
			break
		}
		// Fast 5s per-attempt failover so stale DC sockets never stall playback for 50s
		actx, acancel := context.WithTimeout(ctx, 5*time.Second)
		doc, err := w.getDoc(actx, extAnitoobCfg.ChannelID, msgID, false)
		if err != nil || doc == nil {
			acancel()
			w.setCooldown(15 * time.Second)
			excluded[w] = true
			lastErr = err
			continue
		}
		w.activeReqs.Add(1)
		w.totalReqs.Add(1)
		data, err := w.fetchChunk(actx, doc, alignedOffset, limit)
		acancel()
		w.activeReqs.Add(-1)
		if err == nil && len(data) > 0 {
			w.totalBytes.Add(int64(len(data)))
			if limit == chunkSize && len(data) == chunkSize && alignedOffset%chunkAlign == 0 {
				enqueueSHMWrite(blkPath, data)
			}
			call.data = data
			return data, nil
		}
		w.errorCount.Add(1)
		noteError("ext_chunk", err)
		if tgerr.Is(err, "FILE_REFERENCE_EXPIRED", "FILE_REFERENCE_INVALID", "FILE_REFERENCE_EMPTY") {
			w.docMu.Lock()
			delete(w.docCache, msgID)
			w.docMu.Unlock()
		}
		w.setCooldown(errorCooldown(err))
		excluded[w] = true
		lastErr = err
	}
	if lastErr == nil {
		lastErr = errors.New("all ext workers failed")
	}
	call.err = lastErr
	return nil, lastErr
}

func handleExtAnitoobStream(w http.ResponseWriter, r *http.Request) {
	if r.Method == http.MethodOptions {
		w.Header().Set("Access-Control-Allow-Origin", "*")
		w.Header().Set("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS")
		w.Header().Set("Access-Control-Allow-Headers", "Range, Content-Type")
		w.Header().Set("Access-Control-Max-Age", "86400")
		w.WriteHeader(http.StatusNoContent)
		return
	}
	if extAnitoobCfg == nil {
		http.Error(w, "External stream disabled", http.StatusServiceUnavailable)
		return
	}

	seg := strings.TrimPrefix(r.URL.Path, "/stream/ext/anitoob/")
	msgID, err := strconv.Atoi(strings.Trim(seg, "/"))
	if err != nil || msgID <= 0 {
		http.Error(w, "Invalid msg_id", http.StatusBadRequest)
		return
	}
	q := r.URL.Query()
	if !verifyExtAnitoobSig(msgID, q.Get("exp"), q.Get("sig")) {
		http.Error(w, "403 Forbidden: Invalid or expired signature", http.StatusForbidden)
		return
	}

	totalSize, mimeType, err := getExtAnitoobMeta(r.Context(), msgID)
	if err != nil || totalSize <= 0 {
		http.Error(w, "Video topilmadi", http.StatusNotFound)
		return
	}

	rangeHdr := r.Header.Get("Range")
	hasRange := rangeHdr != ""
	if hasRange && rangeUnsatisfiable(rangeHdr, totalSize) {
		writeRangeError(w, totalSize)
		return
	}
	start, end := parseRange(rangeHdr, totalSize, false)
	contentLen := end - start + 1

	w.Header().Set("Content-Type", mimeType)
	w.Header().Set("Accept-Ranges", "bytes")
	w.Header().Set("Cache-Control", "public, max-age=86400")
	w.Header().Set("Access-Control-Allow-Origin", "*")
	w.Header().Set("Access-Control-Allow-Headers", "Range")
	w.Header().Set("Access-Control-Expose-Headers", "Content-Range, Content-Length, Accept-Ranges")
	w.Header().Set("X-Accel-Buffering", "no")
	w.Header().Set("X-Stream-Engine", "DarkMora-Ext-API-v2")

	if hasRange {
		w.Header().Set("Content-Range", fmt.Sprintf("bytes %d-%d/%d", start, end, totalSize))
		w.Header().Set("Content-Length", strconv.FormatInt(contentLen, 10))
		w.WriteHeader(http.StatusPartialContent)
	} else {
		w.Header().Set("Content-Length", strconv.FormatInt(totalSize, 10))
		w.WriteHeader(http.StatusOK)
	}
	if r.Method == http.MethodHead {
		return
	}

	flusher, _ := w.(http.Flusher)
	ctx, cancel := context.WithCancel(r.Context())
	defer cancel()

	type extJob struct {
		curPos     int64
		left       int64
		alignedOff int64
		reqLimit   int
		resultCh   chan struct {
			data []byte
			err  error
		}
	}

	var jobs []*extJob
	simPos := start
	simLeft := contentLen
	for simLeft > 0 {
		var alignedOff int64
		var reqLimit int
		if simPos > 0 && (simPos%chunkAlign != 0) {
			alignedOff = (simPos / seekFirstChunk) * seekFirstChunk
			reqLimit = seekFirstChunk
		} else {
			alignedOff = (simPos / chunkAlign) * chunkAlign
			reqLimit = chunkSize
		}
		avail := (alignedOff + int64(reqLimit)) - simPos
		take := min(avail, simLeft)
		jobs = append(jobs, &extJob{
			curPos:     simPos,
			left:       take,
			alignedOff: alignedOff,
			reqLimit:   reqLimit,
			resultCh: make(chan struct {
				data []byte
				err  error
			}, 1),
		})
		simPos += take
		simLeft -= take
	}

	sem := make(chan struct{}, 2)
	go func() {
		for _, job := range jobs {
			select {
			case sem <- struct{}{}:
			case <-ctx.Done():
				return
			}
			j := job
			go func() {
				data, ferr := fetchExtAnitoobBlock(ctx, msgID, j.alignedOff, j.reqLimit)
				j.resultCh <- struct {
					data []byte
					err  error
				}{data: data, err: ferr}
			}()
		}
	}()

	for _, job := range jobs {
		var res struct {
			data []byte
			err  error
		}
		select {
		case res = <-job.resultCh:
		case <-ctx.Done():
			return
		}
		<-sem
		if res.err != nil || len(res.data) == 0 {
			cancel()
			return
		}
		skip := job.curPos - job.alignedOff
		if skip < 0 || skip >= int64(len(res.data)) {
			cancel()
			return
		}
		part := res.data[skip:]
		if int64(len(part)) > job.left {
			part = part[:job.left]
		}
		if _, werr := w.Write(part); werr != nil {
			cancel()
			return
		}
		if flusher != nil {
			flusher.Flush()
		}
	}
}
