# Database

Room database: `dev.teamoroll.android.core.database.TeAmoDatabase`, schema version **2**, file `teamoroll.db`, schema exported to `core/database/schemas/`. No destructive migration. Version 1.3.1 adds `MIGRATION_1_2` (new tables only; existing library, progress, history, downloads and preferences are untouched). Version 1.2.0 and 1.3.0 add no schema change; `AnimeDao.deleteUnreferencedAnime()` (used by metadata cache cleanup) deletes `anime` rows that are not referenced by `watchlist`, `watch_progress`, `playback_history` or `downloads` (child rows cascade).

## Tables

| Table | Entity | Key | Purpose |
|---|---|---|---|
| `anime` | `AnimeEntity` | `id` (canonical Long) | Cached metadata: provider ids, titles, synopsis, poster/banner URL, genres, score, episode count, duration, status, season/year, format, studios, external links (JSON) |
| `episodes` | `EpisodeEntity` | composite `animeId + number` | Episode list from metadata (title, thumbnail, air date, synopsis) |
| `relations` | `RelationEntity` | composite `animeId + relatedAnimeId + relationType` | Sequel/prequel/side-story links for the details page |
| `provider_mappings` | `ProviderMappingEntity` | composite `providerId + providerEntryId` | Maps provider entries to canonical anime ids so identity stays stable |
| `watchlist` | `WatchlistEntity` | `animeId` | User's saved titles + status |
| `watch_progress` | `WatchProgressEntity` | `animeId` | Last episode, position ms, duration ms, updated time |
| `watch_history` | `PlaybackHistoryEntity` | auto id | Recent playback events (anime, episode, mode, timestamp) |
| `local_sources` | `LocalSourceEntity` | `id` (String) | User-linked local video URIs or completed exported files per anime/episode |
| `downloads` | `DownloadEntity` | `id` (String) | Download queue and history: source URL, provider, episode, storage type (exported vs managed offline), status, bytes, output URI, telemetry, error |
| `github_anime_entries` | `GitHubAnimeEntryEntity` | composite `generation + id` | Optional GitHub Anime Database rows on disk: title/search text, type, episodes, status, season/year, image URL, duration, score, tags and tag search string, studios. Indexed by generation with score/year/title. Rows are written in a staging generation and old generations are removed only after commit. |
| `github_anime_meta` | `GitHubAnimeMetaEntity` | `key` (`default`) | Release tag, publish date, ETag, last check time, active generation, entry count, genres, persisted GitHub `X-RateLimit-*` / Retry-After quota state, and last error |

## Converters

`Converters` serialises `List<String>` (genres, studios, alternative titles) and external link lists as JSON strings using Gson.

## Preferences (DataStore)

File `teamoroll_settings.preferences_pb`:

| Key | Default | Meaning |
|---|---|---|
| `data_saver_enabled` | `false` | Caps automatic playback quality |
| `data_saver_max_height` | `720` | Max height when Data Saver is on |
| `wifi_only_downloads` | `true` | Block mobile-data downloads |
| `autoplay_next` | `true` | Play next episode when one ends |
| `preferred_audio_language` | none | Language tag matched by `TrackMatcher` |
| `preferred_subtitle_language` | none | Language tag, or none for off |
| `export_directory_uri` / `export_directory_label` | none | Persisted SAF tree URI for `TeAmoRoll/` |
| `theme_mode` | `DARK` | `DARK`, `LIGHT`, or `SYSTEM` |
| `connections_per_download` | `2` | Allowed values 2, 4, 8, 16, 32 |
| `simultaneous_downloads` | `1` | Allowed values 1, 2, 3 |
| `enabled_metadata_providers` | `tenrai`, `kitsu` | Metadata library IDs enabled by the user |
| `seek_interval` | `TEN` (10 seconds) | `FIVE`, `TEN`, `FIFTEEN`, `THIRTY`, `SIXTY`; unknown values fall back to `TEN` |
| `double_tap_seek_enabled` | `true` | Double-tap seeking on the player surface |
| `enabled_experimental_playback_providers` | empty set | Explicitly enabled experimental playback sources (public test streams or experimental adapters). Off by default. |

## Diagnostics files

Diagnostics are not stored in Room. `core:diagnostics` writes structured lines to app-private `files/diagnostics/diagnostics.log` with one rotated backup `diagnostics.log.1`. Limits: 300 entries, 256 KB per file. See [DIAGNOSTICS.md](DIAGNOSTICS.md).

## Offline Media3 database

Type B downloads use Media3's own `StandaloneDatabaseProvider` (`media3_downloads.db` inside app storage), independent of Room. `downloads` mirrors state for the Downloads screen.
