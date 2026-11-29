# Loom Onboarding & Personalize — Design

**Intent:** Give first-time users a concise welcome, collect music preferences once, and use them alongside listening history in For You. Keep the design lightweight and preserve the existing music player and navigation.

**Flow:** On first launch show the Loom icon, a “Let’s start” button, and “Developed by Rizqy” linking to `https://rizqymaulanahakim.my.id`. The form requires at least one genre and one artist; gender and an age range are optional. Artist selection is searchable and multi-select. Users can edit the same profile in a separate “Personalize” section in Settings. Store everything locally using the existing SharedPreferences `Store`; no account, network profile, or new dependency.

**Personalization:** For You combines profile-selected genres and artists with played-track history. Genre and artist influence recommendations. Gender and age range may influence personalization as selected by the user; no external profile disclosure. Do not duplicate tracks in the combined feed. Existing behavior remains usable when history is empty, once onboarding preferences exist.

**Approaches considered:** (1) Add a profile backend/account — rejected because Loom has no account system and this adds network/privacy scope. (2) Store a small profile in existing `Store` and use it to seed existing YouTube Music search/radio calls — selected, lowest overhead and fits current architecture. (3) Use profile choices only as labels, not in recommendations — rejected because it does not meet the requested combination.

**Constraints:** Android Compose + existing Rust/JNI YouTube Music provider; no added dependencies. Respect existing `Store` defaults and malformed-data fallbacks. Make gender and age optional; make genre and artist selection required for completing onboarding. Preserve existing theme, tabs, lyrics, and playback. The developer link opens the provided portfolio URL in a browser.

**Out of scope:** account sync, server storage, tracking/analytics, exact birth date, new music provider, or changing Home/For You visual design beyond the onboarding/profile surfaces.

**Builder calls:** Gender is an optional profile field that affects For You only when selected. Age is an optional range rather than a birth date and affects recommendations only when selected. Profile data remains on-device and is editable/resettable under Settings → Personalize. If a selected artist cannot be resolved by the provider, retain the choice and fall back to genre/history rather than inventing results.
