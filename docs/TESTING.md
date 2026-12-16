# Testing

## What is covered by JVM unit tests (`./gradlew test`)

| Module | Test | Covers |
|---|---|---|
| `core:model` | `FileNamesTest` | Branded root folder, folder segments, movie vs series naming, path-traversal and invalid-character sanitisation, length limit, zero-padded episode names, extension choice from MIME/URL/display name, segmented MIME detection |
| `core:common` | `HtmlTextTest`, `FormattersTest` | HTML → plain text (paragraphs, breaks, entities, tags, blank), friendly network error text, duration and byte formatting |
| `domain:catalog` | `AnimeIdentityResolverTest` | Provider mapping priority, exact title merge, format conflict, remake/year conflict, season suffix handling, alternative title merge, fuzzy merge threshold, fuzzy year conflict, preferred canonical id, unrelated titles, normalisation/similarity |
| `domain:catalog` | `CatalogAggregatorTest` | All-Libraries dedup for Tenrai only, Kitsu only, both, duplicate merge, alternative/English alias merge, format/year/remake separation, one-provider failure with partial results, all-providers failure |
| `domain:playback` | `PlaybackSessionManagerTest`, `TrackMatcherTest` | Unavailable plan + message, external link validation/filtering/dedup, priority order (authorised in-app > local > external), DRM exclusion, provider failure isolation, next/previous episode rules, initial episode from progress, resume position thresholds, audio/subtitle track matching |
| `domain:downloads` | `DownloadRulesTest` | Free-space margin with known/unknown size, URL classification, allowed status transitions |
| `core:navigation` | `TeAmoDestinationsTest` | Five bottom destinations, details/player route builders, genre query encoding, local player encoding |
| `data:catalog` | `ProviderMappingTest` | Tenrai DTO mapping (titles, synonyms, score conversion, duration parsing, images, genres, studios, external links, relations, episodes) and Kitsu JSON:API mapping (titles, categories, images, pagination, format/year local filters), invalid ids |
| `data:downloads` | `MultiConnectionDownloaderTest` | 2/4/8/16/32 connection configurations against a local HTTP server (file integrity, byte offsets, no duplicates/missing bytes), 416/200 range rejection fallback, no-range server fallback, provider/device cap, invalid Content-Range, 429/503 Retry-After, pause/cancel resume, changed ETag restart, cancellation, insufficient space rule |

No device or emulator was available in the build environment (no KVM), so the following are **not** runtime-tested and must be checked on a device:

- Compose layouts, navigation, bottom bar, player controls, fullscreen orientation, edge-to-edge insets.
- ExoPlayer playback (local file, exported download, track/quality switching, Data Saver constraint, resume behaviour).
- SAF folder picking, persisted permission, export writing and file naming on real document providers.
- Foreground download service, notifications, Wi-Fi-only blocking, pause/resume/cancel/retry/delete.
- Type B Media3 managed downloads (no bundled provider produces an eligible source in this build).
- Live network calls from the app process (Tenrai and Kitsu were verified from the build environment with curl; the mappers are tested with a fake API and a local HTTP server).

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
