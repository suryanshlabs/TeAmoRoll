# Playback

## Selection order

`PlaybackSessionManager.plan(anime, episode)` builds a `PlaybackPlan`:

1. **Authorised in-app streaming** — sources returned by registered `AuthorizedPlaybackProviderRegistry` providers. Sources flagged `drmProtected` are ignored because TeAmoRoll does not support DRM playback. Provider exceptions are contained so they never break other options.
2. **Local file** — `LocalSource` linked by the user for this anime/episode, or a completed exported download (`content://` URI).
3. **External official provider** — validated HTTPS links from metadata (`externalLinks` where `type = STREAMING`). Links must be `https://`, have a dotted host, and contain no whitespace (`ExternalLinkValidator`). They open in the user's browser, never in an embedded WebView.
4. **Unavailable** — a clear message with official provider buttons, a Back action, and "Check again".

**Current provider registry is intentionally empty.** No licensed streaming integration is configured in this build, so in-app streaming of online sources is not offered. Playback inside TeAmoRoll works with local files the user links and with exported downloads (Type A) / managed offline downloads (Type B when a provider supplies an eligible source). This is a deliberate compliance decision, not a missing feature flag; see `docs/PROVIDERS.md`.

## Player

- `PlaybackEngine` is a Hilt singleton around one ExoPlayer instance (`core:media`), with `setSource`, play/pause/seek, speed, `videoQualities()`, `audioTracks()`, `textTracks()`, and `selected*Option()`.
- `PlayerViewModel` holds the UI state: title, episode, source, playing/buffering/ended, position/duration, speed, qualities, audio/text options, episodes with watch states, downloadable sources, external links, message banners.
- Data Saver: when enabled, `applyDataSaver` constrains automatic track selection to `dataSaverMaxHeight`; a manual quality choice overrides until playback restarts.
- Tracks: preferred audio/subtitle language from settings is applied with `TrackMatcher` (exact tag > prefix match > label contains). Users can pick tracks manually from the player menus.
- Positions: progress is saved every few seconds while playing, on pause, on lifecycle `ON_STOP`, on leaving the player, and when switching episodes. Return to an episode resumes when the stored position is at least 10 seconds and not near the end; otherwise playback starts at 0 or at the next episode after a finished one (`PlaybackSessionManager`).
- Episodes: the episode drawer lists metadata episodes with Watched / In progress pills, Previous / Next actions, and the current title highlight. Next/Previous follow the known list, or `episodeCount` when no list exists. Autoplay next honours the `autoplay_next` setting.
- Tracks and quality dialogs: Speed (0.5x–2x), Audio, Subtitles (including Off), Quality (Auto + distinct heights). Options with duplicate heights are de-duplicated in the UI.
- Fullscreen: hides system bars, requests sensor landscape, restores bars and orientation on exit/dispose. Back saves progress, pauses, then navigates back.
- Local player route: `player/local?uri=...&title=...` plays a user-picked local video without catalogue metadata (used from the Library screen's "Play local file" entry when available).

## Error handling

- Buffering shows a spinner; errors show an overlay with **Retry**, which re-prepares the current source.
- Unusable sources (empty URL, cleartext, malformed) are skipped during plan creation.
- `PlayerScreen` never auto-downloads; the Download sheet lists candidate sources and requires a confirmation dialog.
