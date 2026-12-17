# Playback

## Selection order

`PlaybackSessionManager.plan(anime, episode)` builds a `PlaybackPlan`:

1. **Authorised in-app streaming** — sources returned by registered `AuthorizedPlaybackProviderRegistry` providers. Sources flagged `drmProtected` are ignored because TeAmoRoll does not support DRM playback. Provider exceptions are contained so they never break other options.
2. **Local file** — `LocalSource` linked by the user for this anime/episode, or a completed exported download (`content://` URI).
3. **External official provider** — validated HTTPS links from metadata (`externalLinks` where `type = STREAMING`). Links must be `https://`, have a dotted host, and contain no whitespace (`ExternalLinkValidator`). They open in the user's browser, never in an embedded WebView.
4. **Unavailable** — a clear message with official provider buttons, a Back action, and "Check again".

**Current production provider registry is intentionally empty.** No licensed anime streaming integration is configured in this build, so in-app streaming of online anime is not offered. Playback inside TeAmoRoll works with local files the user links and with exported downloads (Type A) / managed offline downloads (Type B when a provider supplies an eligible source). This is a deliberate compliance decision, not a missing feature flag; see `docs/PROVIDERS.md`.

## Experimental playback test streams

Settings → Manage sources → **Experimental playback sources** lists legal public HLS and DASH test streams (Mux test-streams and Shaka Player demo assets). They are **not anime**, are off by default, and are not metadata or production providers. When enabled, **Test playback in player** opens the local player route with the public test URL and a clearly marked title. The local player has no anime id, does not write Library history, and is not attached to catalogue results.

`ExperimentalPlaybackCatalog` (domain:playback) is isolated in one file. Removing that file and its Manage Sources references removes the whole experimental feature without changing the player or production provider code. Experimental `PlaybackProvider` adapters (none bundled) are filtered by `isExperimental`: they receive no requests unless the user enables them, and their failures are shown in Manage sources and Error & Logs.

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
- Seek interval and double-tap seeking: Settings → Playback → **Seek interval** picks 5/10/15/30/60 seconds (default 10). The player's Back/Forward skip buttons move by exactly that step. Settings → Playback → **Double-tap seeking** (default on) enables double-tap seeking on the video surface: double-tap the left area to seek backward by the step, double-tap the right area to seek forward by the step. A temporary overlay shows `-10 seconds` or `+10 seconds`. The step is persisted in DataStore and follows live setting changes. One shared helper (`SeekInterval.labelForMillis`) labels both the skip buttons and the overlay. The gesture handler uses a custom single/double tap recognizer instead of `detectTapGestures`: a single tap toggles controls immediately with no double-tap timeout delay; a second tap inside the system double-tap timeout is a double tap, restores the control state from before the first tap and seeks; a late second tap counts as a new single tap.
- Where to Watch (Details): built from the same `PlaybackPlan` via `WhereToWatchBuilder`. Lists authorised in-app sources (none bundled), local/downloaded files on this device, and validated HTTPS official links that open in the browser. When no verified option exists it shows a clear unavailable message; it never invents providers or links. The existing Overview, Episodes, Information and Metadata sources sections stay.

## Error handling

- Buffering shows a spinner; errors show an overlay with **Retry**, which re-prepares the current source.
- Unusable sources (empty URL, cleartext, malformed) are skipped during plan creation.
- Player, Media3, HLS/DASH loading, source preparation, provider and progress-save failures are recorded in **Settings → Error & Logs** with a code such as `PLAYER_ERROR_<Media3 code>` and a sanitized stack trace. The message overlay stays short and user-readable.
- `PlayerScreen` never auto-downloads; the Download sheet lists candidate sources and requires a confirmation dialog.
- Runtime playback of the public test streams was not checked on a device in this environment. The test-stream manifest URLs returned HTTP 200 for HLS/DASH/MP4 during the research pass; that only proves reachability, not playback.
