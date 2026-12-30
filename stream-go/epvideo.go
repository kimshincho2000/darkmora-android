package main

import (
	"errors"
	"log"
	"sync"
	"time"
)

// Tokens are accepted for about 12 hours. A confirmed pair is kept that long, so viewers
// are not cut off when the episode is moved to a new message while they are watching.
const epVideoTTL = 12 * time.Hour

var (
	epVideoMu    sync.Mutex
	epVideoCache = make(map[[3]int]time.Time)

	// lookupEpisodeVideo is replaced in tests.
	lookupEpisodeVideo = func(animeID, qism, msgID int) (bool, error) {
		if dbPool == nil {
			return false, errors.New("no database")
		}
		var n int
		// An episode can have several rows, so look for this exact video.
		err := dbPool.QueryRow("SELECT COUNT(*) FROM anime_datas WHERE id = ? AND qism = ? AND storage_msg_id = ?", animeID, qism, msgID).Scan(&n)
		return n > 0, err
	}
)

// episodeOwnsVideo reports whether msgID is a video of the given episode.
func episodeOwnsVideo(animeID, qism, msgID int, now time.Time) bool {
	key := [3]int{animeID, qism, msgID}
	epVideoMu.Lock()
	exp, ok := epVideoCache[key]
	epVideoMu.Unlock()
	if ok && now.Before(exp) {
		return true
	}
	owns, err := lookupEpisodeVideo(animeID, qism, msgID)
	if err != nil {
		log.Printf("[error] episode video lookup: %v", err)
		return false
	}
	if !owns {
		return false
	}
	epVideoMu.Lock()
	defer epVideoMu.Unlock()
	if len(epVideoCache) >= 20000 {
		for k, e := range epVideoCache {
			if !now.Before(e) {
				delete(epVideoCache, k)
			}
		}
		if len(epVideoCache) >= 20000 {
			epVideoCache = make(map[[3]int]time.Time)
		}
	}
	epVideoCache[key] = now.Add(epVideoTTL)
	return true
}
