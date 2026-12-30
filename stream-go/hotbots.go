package main

import (
	"context"
	"log"
	"sort"
	"time"
)

const (
	botRescanEvery = 10 * time.Second
	botRetryAfter  = 10 * time.Minute
)

// syncTokens starts workers for bots that are not running yet and returns how many
// were started. Bots are never removed here: a failed database read must not empty the pool.
func (p *BotPool) syncTokens(tokens []string, now time.Time, start func(w *BotWorker)) int {
	p.mu.Lock()
	if p.known == nil {
		p.known = make(map[string]*BotWorker)
		p.lastTry = make(map[string]time.Time)
	}
	var fresh []*BotWorker
	for _, tok := range tokens {
		w := newBotWorker(tok, p.nextIdx)
		if old := p.known[w.botID]; old != nil {
			// Same bot: only try again if its session ended, and not too often with the
			// same token, because Telegram limits bot logins.
			if last, tried := p.lastTry[tok]; !old.stopped.Load() || (tried && now.Sub(last) < botRetryAfter) {
				continue
			}
			w.idx = old.idx
		} else {
			p.nextIdx++
		}
		p.lastTry[tok] = now
		p.known[w.botID] = w
		fresh = append(fresh, w)
	}
	p.mu.Unlock()
	for _, w := range fresh {
		start(w)
	}
	return len(fresh)
}

// admitReady puts workers that have finished connecting into rotation. A worker that
// replaces a stopped one of the same bot takes its place.
func (p *BotPool) admitReady() {
	p.mu.Lock()
	defer p.mu.Unlock()
	for id, w := range p.known {
		if !w.ready.Load() {
			continue
		}
		next := make([]*BotWorker, 0, len(p.workers)+1)
		present := false
		for _, cur := range p.workers {
			if cur == w {
				present = true
				break
			}
			if cur.botID != id {
				next = append(next, cur)
			}
		}
		if !present {
			next = append(next, w)
			sort.Slice(next, func(i, j int) bool { return next[i].idx < next[j].idx })
			p.workers = next
			log.Printf("Go BotPool: @%s (ID: %s) joined, %d bots", w.username, w.botID, len(p.workers))
		}
	}
}

// watchTokens picks up bots added while the engine is running, so adding one
// does not interrupt viewers with a restart.
func (p *BotPool) watchTokens(ctx context.Context) {
	tk := time.NewTicker(botRescanEvery)
	defer tk.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-tk.C:
			p.syncTokens(loadBotTokens(), time.Now(), func(w *BotWorker) {
				go w.run(ctx, make(chan bool, 1))
			})
			p.admitReady()
		}
	}
}
