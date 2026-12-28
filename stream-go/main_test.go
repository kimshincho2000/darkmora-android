package main

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"testing"
	"time"

	"github.com/gotd/td/tgerr"
)

func TestRange(t *testing.T) {
	for h, want := range map[string]bool{"bytes=0-": false, "bytes=99-": false, "bytes=100-": true, "bytes=-0": true, "bytes=-5": false, "junk": false, "": false} {
		if got := rangeUnsatisfiable(h, 100); got != want {
			t.Errorf("%q: got %v", h, got)
		}
	}
}

func TestErrorClasses(t *testing.T) {
	flood := tgerr.New(420, "FLOOD_WAIT_7")
	if isTransportError(flood) || isTransportError(context.Canceled) || !isTransportError(errors.New("eof")) {
		t.Fatal("transport classification")
	}
	if d := errorCooldown(flood); d != 8*time.Second {
		t.Fatal(d)
	}
	if d := errorCooldown(tgerr.New(420, "FLOOD_WAIT_394")); d != 395*time.Second {
		t.Fatal(d)
	}
	if d := errorCooldown(tgerr.New(420, "FLOOD_PREMIUM_WAIT_3")); d != 4*time.Second {
		t.Fatal(d)
	}
}

func TestSHMNeverExceedsLimit(t *testing.T) {
	shmDir = t.TempDir()
	data := make([]byte, chunkSize)
	for i := 0; i < 400; i++ {
		writeFileAtomic(filepath.Join(shmDir, fmt.Sprintf("blk_1_%d.bin", i)), data)
		if i%20 == 0 {
			var sum int64
			es, _ := os.ReadDir(shmDir)
			for _, e := range es {
				fi, _ := e.Info()
				sum += fi.Size()
			}
			if sum > maxShmBytes {
				t.Fatalf("cache grew to %d", sum)
			}
		}
	}
	if _, err := os.Stat(filepath.Join(shmDir, "blk_1_399.bin")); err != nil {
		t.Fatal("newest block evicted")
	}
}

func TestPrepareSSDCache(t *testing.T) {
	transcodedDir, streamSecret = t.TempDir(), "test"
	big := make([]byte, 1_000_001)
	os.WriteFile(filepath.Join(transcodedDir, "hot_5.mp4"), big, 0644)
	os.WriteFile(filepath.Join(transcodedDir, "hot_6_tmp.mp4"), big, 0644)
	prepareSSDCache()
	if filepath.Base(findSSDCached(5)) != ssdFileName(5) || findSSDCached(6) != "" {
		t.Fatal("rename/cleanup failed")
	}
	if es, _ := os.ReadDir(transcodedDir); len(es) != 1 {
		t.Fatal("partial file not removed")
	}
}

func TestBrokenBotRests(t *testing.T) {
	bad, good := newBotWorker("1:a", 0), newBotWorker("2:b", 1)
	bad.ready.Store(true)
	good.ready.Store(true)
	good.activeReqs.Store(3)
	p := &BotPool{workers: []*BotWorker{bad, good}}
	for i := 0; i < 3; i++ {
		bad.noteDocError(errDocNotFound)
	}
	if p.getBestWorker(nil, 1) != good {
		t.Fatal("broken idle bot still selected")
	}
}
