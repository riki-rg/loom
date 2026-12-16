# Loom music features: prioritized implementation tasks

Product: Android music player for YouTube Music, Spotify previews, SoundCloud and Deezer. Keep tasks scoped to the existing source/API limits; do not promise full Spotify or Deezer tracks without authorized sign-in/licensing.

## Evidence and constraints

The `last30days` run (2026-11-14 through 2026-12-14) found only 2 usable source families, with Reddit blocked, Polymarket unreachable and YouTube unavailable. Its HN/GitHub items were mostly unrelated, so recent community findings are inconclusive. Feature priorities below are a mix of observed current Loom capabilities, user-facing music-app guidance, and recurring product conventions, not a claim that the 30-day community data proved demand.

## Task sequence

### P0 - Core listening reliability
- [x] Keep playback controls reachable from the home/library and now-playing surfaces; cover loading, buffering, failure, ended, and empty-queue states. Existing surfaces and guards are present in the current app.
- [x] Persist and restore queue/current track safely across process death and recover gracefully after a provider playback error. Queue/index persistence and error handling are present.
- [x] Validate seek, previous/next, repeat, shuffle, background playback, audio focus, headset/media buttons, and notification controls. Existing Media3 playback integration covers these flows; maintain regression tests.
- [ ] Preserve source attribution and show preview/full-track limits before users expect unavailable playback. *Source and provider-limit disclosure implemented in the action sheet and current player preview state; further playback-source verification remains.*

### P0.1 - Sleep timer
- [ ] Add a timer control to the player with clear preset durations, remaining-time display, cancel/reset, and accessible labels.
- [ ] Stop playback at expiry without advancing the queue; ensure timer cancellation/replacement is race-safe and lifecycle behavior is explicit.
- [ ] Test expiry, cancel, replacing the timer, playback stopped before expiry, and app/service lifecycle. Do not claim persistence across service destruction unless implemented and tested.

### P1 - Find and manage music
- [ ] Search songs, artists, albums and playlists across available providers with clear provider/source labels.
- [ ] Maintain a library of liked tracks, followed artists, saved albums and playlists; make add/remove and undo behavior explicit.
- [ ] Create, edit, reorder and delete playlists; support adding tracks from search and the current queue.
- [ ] Keep recently played and useful empty/loading/error states; retain fast access to the user's chosen tabs.

### P2 - Playback quality and context
- [ ] Make lyrics discoverable from now playing, with synced/plain/unavailable states and graceful provider failures.
- [ ] Verify equalizer presets/custom settings and ensure state applies only when supported by the active audio path.
- [ ] Add/verify gapless playback and crossfade only where the player backend supports them; expose honest capability state.
- [ ] Keep waveform seeking, audio quality/source information, sleep timer and playback speed where supported.

### P3 - Offline and device continuity
- [ ] Expose downloads with progress, cancellation, storage controls, retry, and offline availability indicators.
- [ ] Persist metadata/art/lyrics needed for downloaded tracks and test airplane-mode playback.
- [ ] Add optional queue/library backup or sync only with explicit consent, conflict handling and privacy controls.
- [ ] Verify Android Auto, Bluetooth/media controls, widgets and floating island lifecycle across rotation and app backgrounding.

### P4 - Discovery and polish
- [ ] Improve home shelves and recommendations using transparent inputs (recent plays, likes, selected genres); provide hide/undo and clear-history controls.
- [ ] Add artist/album pages and related tracks without disrupting the queue.
- [ ] Check accessibility labels, keyboard/focus behavior, touch target sizes, contrast, localization and small-screen layouts.
- [ ] Measure cold start, search latency, first-audio time, playback errors and crash-free sessions before adding heavier social features.

## Definition of done

- Every task has a focused unit/UI test or a documented platform limitation.
- `./gw testDebugUnitTest` passes; run `./gw assembleDebug` after feature batches.
- No feature claims exceed provider permissions or the capabilities described in `README.md`.
