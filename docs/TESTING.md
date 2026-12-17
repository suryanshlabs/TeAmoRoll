# Testing

## What is covered by JVM unit tests (`./gradlew test`)

| Module | Test | Covers |
|---|---|---|
| `core:model` | `FileNamesTest` | Branded root folder, folder segments, movie vs series naming, path-traversal and invalid-character sanitisation, length limit, zero-padded episode names, extension choice from MIME/URL/display name, segmented MIME detection |
| `core:model` | `SettingsModelsTest` | SeekInterval options (5/10/15/30/60 seconds) and labels, default seek interval is 10 seconds, `seekIntervalMs` conversion, shared `labelForMillis`/`fromMillis` for buttons + overlay, `doubleTapSeekEnabled` default true, explicit values preserved, experimental playback sources off by default, download defaults and 2/4/8/16/32 + 1/2/3 option lists |
| `core:diagnostics` | `DiagnosticSanitizerTest` | Redaction of URL query values, Authorization/Cookie/password fields, private paths, content URIs, long hex keys; normal hosts preserved; stack traces sanitized and bounded |
| `core:diagnostics` | `DiagnosticLogStoreTest` | Codec round-trip and redaction before disk write, corrupt line tolerance, 300-entry bound keeps newest, byte-capped rotation into `.1` backup, clear removes both files, empty append is a no-op |
| `core:diagnostics` | `DiagnosticLogFormatterTest` | Category filter, error count, latest error timestamp, latest-error copy, recent-log order/limit, report fields (app, version, version code, Android, device), sanitized report, empty states |
| `core:common` | `HtmlTextTest`, `FormattersTest` | HTML → plain text (paragraphs, breaks, entities, tags, blank), friendly network error text, duration and byte formatting |
| `domain:catalog` | `AnimeIdentityResolverTest` | Provider mapping priority, exact title merge, format conflict, remake/year conflict, season suffix handling, alternative title merge, fuzzy merge threshold, fuzzy year conflict, preferred canonical id, unrelated titles, normalisation/similarity |
| `domain:catalog` | `CatalogAggregatorTest` | All-Libraries dedup for Tenrai only, Kitsu only, both, duplicate merge, alternative/English alias merge, format/year/remake separation, one-provider failure with partial results, all-providers failure |
| `domain:playback` | `PlaybackSessionManagerTest`, `TrackMatcherTest`, `ExperimentalPlaybackCatalogTest` | Unavailable plan + message, external link validation/filtering/dedup, priority order (authorised in-app > local > external), DRM exclusion, provider failure isolation and reported errors, disabled experimental provider receives no request, enabled experimental provider is used, error clears after recovery, next/previous episode rules, initial episode from progress, resume position thresholds, audio/subtitle track matching, public test catalog IDs/HTTPS/not-anime labels |
| `domain:downloads` | `DownloadRulesTest` | Free-space margin with known/unknown size, URL classification, allowed status transitions |
| `core:navigation` | `TeAmoDestinationsTest` | Five bottom destinations, details/player/managed/diagnostics routes, genre query encoding, local player encoding |
| `domain:catalog` | `SourceManagementTest` | Disabled sources never eligible, retired sources never eligible, single-source selection, clear rejection messages (disabled/unknown/none enabled), provider health recorded/cleared and previous failures kept, blank error fallback |
| `domain:storage` | `CacheRulesTest` | Export scratch dir never in temporary cache, image cache separate, usage normalisation and stable category order, negative bytes clamped, totals, freed bytes never negative, every category needs confirmation with kept-data note |
| `domain:playback` | `WhereToWatchBuilderTest` | Empty plan unavailable message, authorised in-app listed first, DRM sources excluded, local source becomes on-device option, external links deduplicated with URL and "outside TeAmoRoll" detail |
| `data:catalog` | `ProviderMappingTest` | Tenrai DTO mapping (titles, synonyms, score conversion, duration parsing, images, genres, studios, external links, relations, episodes) and Kitsu JSON:API mapping (titles, categories, images, pagination, format/year local filters), invalid ids |
| `data:downloads` | `MultiConnectionDownloaderTest` | 2/4/8/16/32 connection configurations against a local HTTP server (file integrity, byte offsets, no duplicates/missing bytes), 416/200 range rejection fallback, no-range server fallback, provider/device cap, invalid Content-Range, 429/503 Retry-After, pause/cancel resume, changed ETag restart, cancellation, insufficient space rule |

No device or emulator was available in the build environment (no KVM), so the following are **not** runtime-tested and must be checked on a device:

- Compose layouts, navigation, bottom bar, player controls, fullscreen orientation, edge-to-edge insets.
- ExoPlayer playback (local file, exported download, track/quality switching, Data Saver constraint, resume behaviour).
- SAF folder picking, persisted permission, export writing and file naming on real document providers.
- Foreground download service, notifications, Wi-Fi-only blocking, pause/resume/cancel/retry/delete.
- Type B Media3 managed downloads (no bundled provider produces an eligible source in this build).
- Live network calls from the app process (Tenrai and Kitsu were verified from the build environment with curl; the mappers are tested with a fake API and a local HTTP server).
- Error & Logs UI, clipboard copy, uncaught-exception capture, log file rotation on real app storage, and file permissions.
- Experimental public test-stream playback (HLS/DASH), seeking, buffering, retry, source failure and player cleanup. The manifest URLs returned HTTP 200 in the build environment, but HTTP reachability does not prove playback.

## Suggested manual test checklist

1. First launch: home loads (or shows retry offline); bottom bar has 5 tabs; Data Saver OFF and Wi-Fi-only ON in Settings.
2. Search "Attack on Titan": All Libraries is default. Results are de-duplicated; "Found in N catalogues" appears where providers agree. A source selector restricts to Tenrai or Kitsu. Turning a library off removes its requests; if one library fails, other results still show.
3. Open details: combined metadata, metadata source list with provider IDs and attribution, episodes and relations.
4. Save to Library; check Library tab; progress appears after playing.
5. Pick a local video in Library/Details; playback starts; speed/seek/pause/next work; leave and return to confirm resume.
6. Set Connections per download to 32; download a local video (Type A); the detail shows requested 32 and effective <=32; set Simultaneous episode downloads to 2; two different downloads may run at once.
7. Pause an HTTP Type A download after a few chunks; resume; the partial file continues without redownloading completed chunks.
8. Choose download folder; download a local video (Type A); confirm `TeAmoRoll/<Anime>/Season 01/Episode 01.<ext>` exists and plays offline.
9. Toggle Wi-Fi-only and try a download on mobile data: blocked with message.
10. Rotate/fullscreen in the player; back saves progress and stops playback.
11. Enable Data Saver and open a multi-quality source (if any) to confirm the cap; check no auto-download occurs from streaming.
12. Settings → Playback: set **Seek interval** to 15 seconds and confirm the player Back/Forward skip buttons move by 15 seconds. Double-tap the left video area to seek back 15 seconds and the right area to seek forward 15 seconds; a temporary `-15 seconds` or `+15 seconds` overlay appears. Turn **Double-tap seeking** off and confirm the gestures no longer seek.
13. Player single tap: tap once on the video surface and confirm controls toggle immediately (no double-tap delay). Double-tap must seek and leave the controls in their previous state.
14. Settings → Manage sources: three sections are visible (A catalogue, B playback, C information). Toggle Tenrai or Kitsu off, kill and reopen the app, confirm the switch stays off and search no longer queries that source. Re-enable it. Turn both off and search: a clear "No metadata library is enabled" message with retry appears.
15. Simulate a source failure (airplane mode) and run a search; open Manage sources and confirm the enabled source shows "Last request failed" with the error. Restore network, search again and confirm the error clears.
16. Details → Where to Watch: for a title with no local file and no official link, the unavailable message appears; link a local file and confirm "On this device" appears; open a title whose metadata has an official link and confirm the link row opens the browser. No provider name or link is invented.
17. Settings → Storage: each cache category shows usage in MB. Tap Clear, confirm the dialog appears, cancel once (nothing changes), then confirm: usage refreshes, free space refreshes and a message appears. Downloaded files and library entries must still exist afterwards.
18. Launcher icon (round and normal), Android 12+ splash and the Home/Settings logo show the new TeAmoRoll mark. Check the adaptive icon is not cropped.
19. Set Connections per download to 2/4/8/16/32 and download a range-capable file; confirm requested/effective connections and that the file is intact. Start the same download again and confirm no duplicate task is created. Let free space run low and confirm the clear insufficient-space message.
20. Settings → Error & Logs: open with no errors and confirm the empty state. Trigger a source failure (airplane mode search), open Error & Logs and confirm the entry has timestamp, severity, category, component, code, message and expandable stack trace. Check **Copy latest error**, **Copy diagnostic report** and **Copy recent logs** paste readable plain text. Confirm no token, password, private path or URL query value is present.
21. Filter Error & Logs by Playback, Network, Sources, Downloads, Storage and Application; confirm only matching entries show. Tap Clear logs, cancel once, then confirm; all entries disappear.
22. Settings → Manage sources: confirm production Playback sources still shows no licensed anime provider, and Experimental playback sources is a separate section with both public test streams off by default. Enable one, kill and reopen the app, confirm it stays enabled. Tap **Test playback in player**; confirm the title says "not anime" and playback controls work. Check playback errors appear in Error & Logs. Disable the source and confirm the test button disappears.
23. Trigger an uncaught exception in a debug build (or simulate by failing a provider) and reopen the app: prior diagnostic entries are still present. Confirm the app does not crash when the diagnostics file cannot be written.
24. Confirm clear cache (image, temporary, metadata) never deletes exported downloads, managed offline downloads, Library rows or watch progress.

## Extension and GitHub provider tests added

| Module | Test | Covers |
|---|---|---|
| `domain:extension` | `PackageDeduplicatorTest` | Package name + repository + signing identity deduplication, conflicting repository/signing rejection, untrusted signer rejection, integrity conflict, invalid package |
| `domain:extension` | `InstallPlannerTest` | Category selection, installed skip, shared package once across categories, preview unique package count, failure release/retry, cancellation, conflict exclusion |
| `domain:extension` | `SourceCategoryResolverTest` | Declared categories, verified overrides, unknown/unclassified IDs never guessed from names, blank IDs |
| `data:extension` | `ExtensionDataCodecTest` | Explicit JSON round trips, missing fields, unknown enum fallback, malformed top-level corruption error, blank values |
| `data:catalog` | `GitHubAnimeDatabaseProviderTest` | GitHub release JSON parsing, streaming database parsing/stable IDs, OFF-by-default no requests, enabled load/search/filter/pagination/details, missing asset error |

## Latest local verification (2026-12-17, version 1.3.0 / versionCode 4)

- `gradle --no-daemon test :app:assembleDebug`: **BUILD SUCCESSFUL**. 240 test executions in 34 XML files across 25 test classes; 0 failures, 0 errors, 0 skipped. Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (26,552,209 bytes, SHA-256 `3ea18306f6e3d66ce83598db0f64d79d4d7fe510e1e2172d5988d59a14087470`), copy in `artifacts/TeAmoRoll-1.3.0-stability-debug.apk`.
- `gradle --no-daemon :app:assembleRelease`: **BUILD SUCCESSFUL** with an unsigned release APK (`app-release-unsigned.apk`, 4,493,265 bytes) because no `TEAMO_*` secrets are set. An earlier release package attempt after an out-of-memory daemon kill left a partial APK; deleting the partial output and re-running fixed it.
- Package identity remains `dev.teamoroll.android` (existing value; not renamed), versionName `1.3.0`, versionCode `4`.
- `gradle --no-daemon :app:lintDebug`: **BUILD SUCCESSFUL** on retry (2m 15s); HTML report at `app/build/reports/lint-results-debug.html` with no lint errors. The first attempt hit the 200-second command limit.
- Real-device testing was not possible (no device/emulator/KVM). Compose layout, Manage Sources extension section, provider toggle and GitHub download were not device-tested.
- GitHub endpoint checks only (build environment): release `2026-50` metadata and asset URL reachable; no live in-app download test was run on a device. Expansion of the 61 MB asset in the app was not measured on a 3 GB device.
- Mihon upstream `:source-api:assembleDebug` succeeded when run alone with JDK 21 and Gradle 9.8.2 (`-Xmx3g`, 1m 40s). The first attempt failed from memory pressure while running at the same time as the TeAmoRoll build. No real extension APK was loaded or run on a device; see `docs/MIHON_UPSTREAM.md`.
- Endpoint checks (not playback tests): both public experimental test stream URLs returned HTTP 200. Real-device playback and UI checks remain outstanding.
