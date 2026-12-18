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
| `data:catalog` | `GitHubAnimeDatabaseProviderTest` | GitHub release JSON parsing, OFF-by-default no requests, streamed JSONL insert, search/filter/pagination/details/home/top/genres, 6-hour cache reuse, ETag/If-None-Match, HTTP 304 reuse, new-generation commit, failed/malformed download keeps old generation and discards staging rows, persisted 403 and 429/Retry-After blocking with zero follow-up requests, offline cache fallback and backoff, first-load offline error, cancellation during release and download, missing asset error, bounded 250-row insert batches for 1,200 rows, clearCache |
| `data:catalog` | `GitHubDatabaseStreamParserTest` | JSONL metadata-line skip, BOM/blank lines, compact field mapping and stable IDs, malformed line rejection, generated 60,000-entry stream retained heap under 24 MB (JVM only; not a device memory test) |
| `data:catalog` | `GitHubRateLimitPolicyTest` | Exhausted quota blocks before request until reset, header parsing, 403 remaining zero vs ordinary 403, 429 Retry-After seconds and HTTP date, default 60-second backoff, quota persistence round trip |

## Latest local verification (2026-12-18, version 1.3.1 / versionCode 5)

- `gradle --no-daemon test`: **BUILD SUCCESSFUL** in 56s (incremental; the first full run with `:app:assembleDebug` took 11m 18s). 288 test executions in 38 XML files across 27 test classes; 0 failures, 0 errors, 0 skipped.
- `gradle --no-daemon test :app:assembleDebug`: **BUILD SUCCESSFUL**. Debug APK: `app/build/outputs/apk/debug/app-debug.apk` (26,372,015 bytes, SHA-256 `ba221b58cdd956721868e0af4328ff0a8e3aa2ed0f69c70e7dff76a93181777a`).
- `gradle --no-daemon :app:assembleRelease`: **BUILD SUCCESSFUL** in 4m 7s with R8 minify/resource shrink. Output `app-release-unsigned.apk` (4,526,033 bytes, SHA-256 `6266fc186bb527ff88286e53ea250c9a47fbf570d29a5e1dfdf3e0092ff97b1c`) because no `TEAMO_*` signing secrets are set. The release APK is **unsigned**.
- `gradle --no-daemon :app:lintDebug`: **BUILD SUCCESSFUL** in 4m 16s. Report `app/build/reports/lint-results-debug.html`: 0 errors, 77 warnings (mostly dependency-version notices).
- Package identity remains `dev.teamoroll.android`, versionName `1.3.1`, versionCode `5`. Room schema version 2 with `MIGRATION_1_2`; schema 2 exported to `core/database/schemas/`.
- Large-dataset JVM test: 60,000 generated JSONL entries streamed in about 0.82s with no collection in the parser. Retained heap after GC was +3,936 bytes and -53,184 bytes in the two test variants (JVM noise), far below the 24 MB assertion limit. This is a JVM parser measurement only, not Android/3 GB device memory testing.
- Real release asset smoke test (build environment, JVM parser only): downloaded `anime-offline-database.jsonl` from release `2026-50` (61,585,415 bytes; 38,744 anime lines plus one metadata line). The parser accepted 34,294 entries with a stable MAL/AniList/Kitsu ID in 1,399 ms. The other 4,450 entries have no MAL, AniList or Kitsu source ID and are skipped. This was a temporary test against the real file; Room persistence and UI flows were not run on a device.
- Query SQL was checked against an in-memory SQLite copy of schema 2 (search, genre/year filter, LIMIT/OFFSET ordering). Room itself and `MIGRATION_1_2` were not executed on an Android device or emulator in this environment.
- **Not device-tested (no Android device/emulator/KVM):** Compose layout of the new Open source licences screen, Manage Sources states, provider toggle, real in-app asset download, Room index persistence/query speed and memory use on a low-memory device, and portrait/landscape screens.
- GitHub endpoints checked from the build environment only: release `2026-50` metadata and JSONL asset reachable and parseable. In-app HTTP download, ETag/304 and 403/429 handling were verified with JVM fakes/unit tests, not against a live rate-limited device session.
- Mihon upstream `:source-api:assembleDebug` previously succeeded alone with JDK 21/Gradle 9.8.2. No real extension APK has been loaded or run on a device; Manage Sources disables extension install actions and states that the loader is not connected. See `docs/MIHON_UPSTREAM.md`.
- Real-device playback and UI checks from earlier releases remain outstanding.
