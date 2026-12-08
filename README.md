# Loom

Android music player for YouTube Music, Spotify, SoundCloud and Deezer. Kotlin/Compose UI, Rust
core over JNI.

## Build

```bash
bash build-core.sh      # cross-compiles Rust -> app/src/main/jniLibs/{arm64-v8a,armeabi-v7a}
./gw assembleDebug      # -> app/build/outputs/apk/debug/app-debug.apk
./gw assembleRelease    # -> app/build/outputs/apk/release/app-release.apk
```

`gw` uses local JDK 21 + Gradle + Android SDK; no wrapper jar needed. Requires `ANDROID_HOME` set to an SDK with platform 35, build-tools 35.0.0 and NDK 27.2.12479018.

Release signing reads `keystore/keystore.properties` (gitignored). Without it the release build falls
back to the debug key, which is fine for sideloading and useless for the Play Store.

## Design system

One fixed identity, "Midnight Loom" — not a palette the user picks.

- **Palette** (`theme/Color.kt`): `#0C0D12` obsidian canvas, `#FF6B4A` coral primary, `#F59E0B`
  amber secondary, Spotify emerald tertiary, with an Ivory counterpart for light mode. AMOLED is the
  same palette on true black. Each source has its own accent (YouTube crimson, Spotify emerald,
  SoundCloud tangerine, Deezer violet).
- **Type** (`theme/Fonts.kt`): Space Grotesk for display, Plus Jakarta Sans for body, JetBrains Mono
  for durations and bitrates. All three are variable fonts, so weights are set on the axis rather
  than by shipping static cuts.
- **Radii** (`theme/Color.kt` → `Radius`): a seven-step ladder — 6 badge, 10 thumbnail, 12 field,
  14 row, 18 card, 24 hero, 28 artwork. Every rounded shape uses one of them.
- **Depth**: `surfaceContainer*` tiers plus a 1dp `outlineVariant` border. The active row is marked
  by a 1dp accent ring, not a shadow. `ambientBrush` is a near-flat 0.07α wash of the accent, so the
  glass chrome has something to refract without a coloured glow behind the whole app.
- **Mode**: the only theme setting is System / Light / Dark / AMOLED.

## Floating island

The island over other apps is a black pill that expands into a black card, the way iOS draws its
Dynamic Island. It is plain views, not Compose, because a `TYPE_APPLICATION_OVERLAY` window has no
Activity to hang a lifecycle owner on.

- **Pill**: 152×40dp, black capsule, artwork thumbnail and a live waveform. No text.
- **Card**: 320×202dp, black, thumbnail + title + artist, scrubber, current lyric, both timestamps,
  and five controls (shuffle, repeat, previous, play/pause, next).
- **Ink is fixed**: white on black, checked against WCAG AA. The artwork's accent only tints the
  waveform, lifted onto black so a dark cover cannot make it vanish.
- Tap to expand, swipe up to collapse, 5s of no interaction collapses it. Landscape parks it in the
  status-bar strip and it leaves when the strip is hidden.
- The window is rebuilt on rotation, because gravity, flags and `y` are not recomputed by the system.

## How the sources work

All four are unofficial APIs; none of the services offers a public audio API.

- **YouTube Music** — search via `WEB_REMIX` InnerTube. Audio via the `VISIONOS` client, which returns direct `googlevideo` URLs. It only does so when the request carries a `visitorData` id fetched from `youtubei/v1/visitor_id`; without it every track answers `LOGIN_REQUIRED: Sign in to confirm you're not a bot`. Other clients (ANDROID_VR, WEB_REMIX, IOS, ANDROID_MUSIC, TVHTML5, MWEB) were tested and fail on label tracks. Home shelves, playlists and autoplay come from `youtubei/v1/browse` and `youtubei/v1/next`; the radio queue id is `RDAMVM<videoId>`.
- **Spotify** — search uses the anonymous token from `open.spotify.com/embed/api/token` plus the internal Pathfinder `searchDesktop` query. Playback is Spotify's 30-second preview MP3 only; full tracks need OAuth with a Premium account. The persisted-query hash in `SP_SEARCH_HASH` rotates, so search breaks when Spotify updates it.
- **SoundCloud** — `client_id` is scraped from the site at runtime rather than baked in, since it rotates. SoundCloud blocks datacenter IPs, so this path is untested from a server and may still 403 from some networks.
- **Deezer** — public `api.deezer.com` search, and playback of the 30-second preview the API hands out. No key, no login, no full tracks.

## Tests

```bash
./gw testDebugUnitTest
```

Robolectric runs offline against a local `android-all` jar: `app/build.gradle.kts` points
`robolectric.dependency.dir` at `robolectric-deps/`, which is gitignored. Fetch it once with:

```bash
mkdir -p robolectric-deps && cd robolectric-deps
curl -fLO https://repo1.maven.org/maven2/org/robolectric/android-all-instrumented/14-robolectric-10818077-i7/android-all-instrumented-14-robolectric-10818077-i7.jar
```

The island tests render it to a bitmap at 320/360/411/480dp and assert the layout, the black card,
the rounded corners, the five controls and the auto-collapse. `IslandRenderTest` writes PNGs to
`build/screenshots/` so the result can be looked at, not just asserted.

## Versioning

`0.<feature>.<fix>`. Bug fixes bump the last number; features bump the middle one; when the middle reaches 9, bump the first and reset the middle to 0.

## Limits

- Spotify and Deezer are preview-only (30s) without a paid sign-in.
- YouTube can rotate the VISIONOS client or start requiring `po_token`; when that happens `yt_stream` returns an error and needs a new client. This is not fixable once and for all.
- SoundCloud is best-effort. If scraping breaks, its search goes dark until patched.

## License

MIT for this code. The unofficial endpoints are used without permission from either service.
