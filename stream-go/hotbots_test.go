package main

import (
	"testing"
	"time"
)

func TestHotAddBots(t *testing.T) {
	p := &BotPool{}
	now := time.Now()
	var started []*BotWorker
	start := func(w *BotWorker) { started = append(started, w) }

	if n := p.syncTokens([]string{"1:a", "2:b"}, now, start); n != 2 {
		t.Fatal("first start", n)
	}
	first := started[0]
	first.ready.Store(true)
	p.admitReady()
	if len(p.workers) != 1 || p.workers[0] != first {
		t.Fatal("only the connected bot must serve")
	}

	// Known bots are left alone, a new one is started with its own index.
	if n := p.syncTokens([]string{"1:a", "2:b", "3:c"}, now, start); n != 1 || started[2].idx != 2 {
		t.Fatal("new bot", n)
	}
	started[2].ready.Store(true)
	p.admitReady()
	p.admitReady()
	if len(p.workers) != 2 {
		t.Fatal("bot added twice or not at all", len(p.workers))
	}

	// An empty list (database down) changes nothing.
	if n := p.syncTokens(nil, now, start); n != 0 || len(p.workers) != 2 {
		t.Fatal("pool must survive an empty list")
	}

	// A stopped bot waits before the next login, then takes its old place.
	first.ready.Store(false)
	first.stopped.Store(true)
	if p.syncTokens([]string{"1:a"}, now.Add(time.Minute), start) != 0 {
		t.Fatal("retried too early")
	}
	if p.syncTokens([]string{"1:a"}, now.Add(11*time.Minute), start) != 1 {
		t.Fatal("not retried")
	}
	again := started[len(started)-1]
	again.ready.Store(true)
	p.admitReady()
	if len(p.workers) != 2 || again.idx != first.idx {
		t.Fatal("replacement", len(p.workers))
	}
	for _, w := range p.workers {
		if w == first {
			t.Fatal("stopped worker still in rotation")
		}
	}

	// A new token for a stopped bot is tried at once.
	again.ready.Store(false)
	again.stopped.Store(true)
	if p.syncTokens([]string{"1:new"}, now.Add(12*time.Minute), start) != 1 {
		t.Fatal("new token must be tried at once")
	}

	// Two dead tokens of one bot must not take turns logging in.
	started[len(started)-1].stopped.Store(true)
	if p.syncTokens([]string{"1:a", "1:new"}, now.Add(13*time.Minute), start) != 0 {
		t.Fatal("dead tokens retried in a loop")
	}
}
