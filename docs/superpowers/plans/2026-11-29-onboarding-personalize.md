# Onboarding & Personalize Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a first-run profile flow and use the saved local preferences with listening history to personalize For You.

**Architecture:** Persist one optional profile object through existing `Store` SharedPreferences. Root selects onboarding or the app from the completion state; Settings exposes the same editor. For You combines the profile inputs with history via the existing Music search/radio entry points, deduplicating tracks.

**Tech Stack:** Kotlin, Jetpack Compose, Android SharedPreferences, existing YouTube Music Rust/JNI bridge, JUnit/Robolectric.

**Spec:** `docs/superpowers/specs/2026-11-29-onboarding-personalize-design.md`

## Global Constraints

- No new dependencies, account system, or server storage.
- Gender and age range are optional; at least one genre and one artist are required to finish onboarding.
- Artist search returns provider results only; do not fabricate artists or songs.
- Preserve existing tabs, settings, playback and user data.
- Store profile on device and allow editing/reset from Settings → Personalize.

## Review Focus

- Existing install and malformed profile JSON must not strand users in onboarding; test defaults and completion.
- Profile validation must reject empty genre/artist selection and accept optional demographics.
- Rapid artist query updates must cancel/ignore stale search results.
- For You must not repeat profile/history tracks or leak to other tabs.
- Empty history/provider errors must still show usable preference-based For You and report failures without data loss.

---

### Task 1: Persist profile and gate first run

**Files:** Modify `app/src/main/java/dev/loom/core/Store.kt`, `app/src/main/java/dev/loom/ui/LoomViewModel.kt`; test `app/src/test/java/dev/loom/core/StoreTest.kt` and ViewModel test coverage.

**Interfaces:** `data class MusicProfile(gender: String?, ageRange: String?, genres: List<String>, artists: List<String>)`; `Store.profile`, `Store.profileComplete`, `LoomViewModel.saveProfile(profile)`.

- [ ] Test empty store defaults, JSON round-trip, optional fields, completion rule, malformed JSON fallback.
- [ ] Implement the profile schema in existing SharedPreferences; no new store.
- [ ] Expose profile and completion state in `UiState`; save with `apply()` and update state.
- [ ] Run `./gw --no-daemon testDebugUnitTest --tests '*StoreTest'` and relevant ViewModel tests.

### Task 2: First-run welcome and preference form

**Files:** Modify `app/src/main/java/dev/loom/ui/Root.kt`; use existing search function in `app/src/main/java/dev/loom/core/Music.kt`; test focused Compose/ViewModel behavior.

**Interfaces:** `OnboardingScreen(profile, onSearchArtists, onSave, onPortfolio)`; artist suggestions remain `Track`/provider results, selected artists are stored as names.

- [ ] Test form validation: no save without at least one genre and artist; optional gender/age accepted.
- [ ] Build welcome screen with Loom mark, “Let’s start”, portfolio attribution/link, then profile form.
- [ ] Use searchable provider artist results with cancellable/debounced search and multi-select chips; genre selections use a fixed list of real genre labels already present in app query sources.
- [ ] Route first launch to onboarding and completed installs to the existing app without changing existing user storage.
- [ ] Run debug unit tests and render onboarding at phone width in Robolectric where supported.

### Task 3: Settings → Personalize

**Files:** Modify `app/src/main/java/dev/loom/ui/Root.kt`, `app/src/main/java/dev/loom/ui/LoomViewModel.kt`; test editing/validation.

**Interfaces:** Reuse the onboarding form in edit mode; save updates the same profile key.

- [ ] Test saved selections load into edit form and edits persist across new Store instances.
- [ ] Add a separate Settings section/tab titled “Personalize”; include a clear local-storage note and reset profile action with confirmation.
- [ ] Verify reset returns to onboarding only if user explicitly chooses restart; never silently wipe history, playlists, liked songs, or profile during ordinary edit.
- [ ] Run unit tests.

### Task 4: For You combines profile and listening history

**Files:** Modify `app/src/main/java/dev/loom/ui/LoomViewModel.kt` and minimally `app/src/main/java/dev/loom/ui/Root.kt`; test recommendation input composition and dedupe.

**Interfaces:** profile values seed existing `Music.search` and `Music.radio`; state remains `forYouTracks` plus existing shelves.

- [ ] Test seeds include selected artists/genres and actual recent listening, with duplicate IDs removed and stable ordering.
- [ ] Build For You query seeds from history artists, profile-selected artists, and selected genre queries; cap parallel requests to keep network and image loading light.
- [ ] Use the existing provider search/radio, filter duplicate IDs and do not borrow Home data.
- [ ] Refresh For You after a profile save; preserve currently open tab and player.
- [ ] Run full `./gw --no-daemon testDebugUnitTest assembleRelease`; inspect APK version, commit, and publish only after verified.

## Execution Handoff

Review this plan and choose **Native** (fastest, tightly coupled state/UI changes) or **Subagent-driven** (independent review after each task). Do not implement until the user approves the spec and selects an execution method.
