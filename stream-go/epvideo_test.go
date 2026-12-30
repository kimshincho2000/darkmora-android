package main

import (
	"errors"
	"fmt"
	"testing"
	"time"
)

func TestTokenIsBoundToItsVideo(t *testing.T) {
	oldSecret, oldLookup := streamSecret, lookupEpisodeVideo
	defer func() { streamSecret, lookupEpisodeVideo = oldSecret, oldLookup }()
	streamSecret = "test-secret"
	epVideoCache = make(map[[3]int]time.Time)
	tokenCache = make(map[string]time.Time)

	db := map[[3]int]bool{{1, 1, 223}: true, {1, 1, 900}: true, {2, 1, 275}: true}
	var dbErr error
	lookupEpisodeVideo = func(a, q, m int) (bool, error) { return db[[3]int{a, q, m}], dbErr }

	slot := time.Now().UTC().Add(5 * time.Hour).Format("2006010215")
	ep := hmacHex(streamSecret, "stream:1:1:"+slot)
	const ip = "203.0.113.9"
	check := func(name, token string, anime, qism, msg int, want bool) {
		t.Helper()
		if got := verifyStreamToken(token, anime, qism, msg, ip); got != want {
			t.Errorf("%s: got %v, want %v", name, got, want)
		}
	}

	check("own video", ep, 1, 1, 223, true)
	check("second row of the same episode", ep, 1, 1, 900, true)
	check("no video number", ep, 1, 1, 0, true)
	check("video of another anime", ep, 1, 1, 275, false)
	check("unknown video", ep, 1, 1, 276, false)
	check("repeated attempt", ep, 1, 1, 275, false)
	check("token of another episode", ep, 2, 1, 275, false)
	check("empty token", "", 1, 1, 223, false)

	subnet := hmacHex(streamSecret, "stream:1:1:203.0.113:"+slot)
	check("subnet token, own video", subnet, 1, 1, 223, true)
	check("subnet token, other video", subnet, 1, 1, 275, false)

	msg := hmacHex(streamSecret, fmt.Sprintf("stream:msg:%d:%s", 555, slot))
	check("video token", msg, 0, 0, 555, true)
	check("video token, other video", msg, 0, 0, 556, false)

	// The episode moves to another message, then the database goes away.
	delete(db, [3]int{1, 1, 223})
	tokenCache = make(map[string]time.Time)
	check("viewer keeps watching after a move", ep, 1, 1, 223, true)
	dbErr = errors.New("down")
	tokenCache = make(map[string]time.Time)
	check("viewer keeps watching without database", ep, 1, 1, 223, true)
	check("new video without database", ep, 1, 1, 777, false)
	if episodeOwnsVideo(1, 1, 223, time.Now().Add(13*time.Hour)) {
		t.Error("confirmation must expire")
	}
}
