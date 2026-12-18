# Release and Update Compatibility

This document records the rules that keep future TeAmoRoll updates installable over older versions. No in-app updater is implemented.

## Stable identity

| Item | Value | Rule |
|---|---|---|
| Application ID | `dev.teamoroll.android` | Never change. Changing it creates a different app and loses access to existing data. |
| Kotlin namespace / package | `dev.teamoroll.android` | Never rename. |
| App label | `TeAmoRoll` | Never rename. |
| Download root folder | `TeAmoRoll` | Never change (`TeAmoRoll/<Anime>/Season NN/Episode NN.ext`). |
| Version code / name | `5` / `1.3.1` | Increment `versionCode` by 1 for every release. `versionName` is informational. |

## Signing key

- Release signing reads only `TEAMO_KEYSTORE_FILE`, `TEAMO_KEYSTORE_PASSWORD`, `TEAMO_KEY_ALIAS` and `TEAMO_KEY_PASSWORD` from the environment.
- **Requirement that cannot be completed in this pass:** no release keystore is present in this environment or in the repository, so the release APK is **unsigned** (`app-release-unsigned.apk`).
- The project owner must create one permanent release keystore, store it outside the repository with a secure backup, and use the same key for every future release. Android only installs an update over an existing app when the signing certificate is identical. Losing the key means existing users must uninstall (and lose local data) before installing a new build.
- Debug builds use the local debug keystore and are not update-compatible with signed release builds.

## Room database migrations

- Database `teamoroll.db` is Room schema version **2**. The schema is exported to `core/database/schemas/`.
- Destructive migration is disabled. Every schema change needs a new database version, a `Migration` object added to `TeAmoDatabase.ALL_MIGRATIONS`, and a migration test.
- Version 1.3.1 adds schema version 2 via `MIGRATION_1_2`: it only creates `github_anime_entries` and `github_anime_meta` (plus indices). Existing `anime`, `watchlist`, `watch_progress`, `playback_history`, `downloads`, `playback_sources` and preferences are untouched. The new tables hold only the optional GitHub anime dataset index and its ETag/rate-limit metadata. Version 1.2.0 and 1.3.0 add no tables or columns. The 1.2.0 database change was a new DAO query (`AnimeDao.deleteUnreferencedAnime`) used by metadata cache cleanup; it is a data operation, not a schema change. Diagnostics use separate files, not Room.
- No app update may drop or recreate `watchlist`, `watch_progress`, `playback_history`, `downloads` or `playback_sources`.

## DataStore key stability

The preferences file is `teamoroll_settings.preferences_pb`. Existing keys keep their names and types:

`data_saver_enabled`, `data_saver_max_height`, `wifi_only_downloads`, `autoplay_next`, `preferred_audio_language`, `preferred_subtitle_language`, `export_directory_uri`, `export_directory_label`, `theme_mode`, `connections_per_download`, `simultaneous_downloads`, `enabled_metadata_providers`, `seek_interval`, `double_tap_seek_enabled`, `enabled_experimental_playback_providers`.

- Never rename or change the type of an existing key.
- Unknown enum values fall back to safe defaults (`seek_interval` → `TEN`, `theme_mode` → `DARK`).
- New keys must have a documented default. Remove a key only after several releases of migration code.
- The enabled-provider set stores provider IDs (`tenrai`, `kitsu`). Removing a provider ID from the registry is safe: it is ignored. Adding a new provider must not enable it for existing users unless it is added to `DEFAULT_METADATA_PROVIDERS`; otherwise it appears disabled until the user enables it in Manage Sources.

## Provider adapter compatibility

- Metadata adapters live only in `data:catalog` behind `AnimeMetadataProvider` and are registered in `CatalogModule`. The registry is keyed by stable provider ID.
- Playback providers live only in `AuthorizedPlaybackProviderRegistry` (`domain:playback`). Never mix metadata and playback registries.
- `ProviderInfo` fields are additive only: `id`, `displayName`, `attribution`, `enabled`, `note`, `available`, `defaultEnabled`, `termsUrl`, `websiteUrl`. New fields must have defaults.
- `CatalogRepository` interface changes must keep existing callers compiling or update all implementations together. `observeProviderHealth()` was added in 1.2.0.
- Cache categories are persisted nowhere; they are derived at runtime from app cache and the database, so no migration is needed when categories change.

## Version 1.2.0 changes affecting upgrades

- New settings keys: `seek_interval`, `double_tap_seek_enabled` (both have defaults: 10 seconds, ON).
- No database version change and no destructive operations on library or download data.
- Cache cleanup preserves downloads, library rows, watch progress and history by design; metadata cleanup only deletes cached anime rows that are not referenced by watchlist, progress, history or downloads.

## Version 1.3.1 changes affecting upgrades

- Room schema version 1 → 2 through `MIGRATION_1_2` (new tables only; no destructive migration).
- The optional GitHub Anime Database provider is still OFF by default and is not added to `DEFAULT_METADATA_PROVIDERS`, so existing users see it disabled until they enable it in Manage sources.
- The extension loader is still not connected. Manage Sources disables install actions and does not claim any Mihon source is installed.
- New **Settings → About → Open source licences** screen adds ODbL v1.0 + DbCL v1.0 attribution for `cedya77/anime-offline-database` and `manami-project`.

## Version 1.3.0 changes affecting upgrades

- New settings key: `enabled_experimental_playback_providers`, default empty set (all experimental playback sources off).
- New `SettingsRepository.setExperimentalPlaybackProviderEnabled(providerId, enabled)` method; callers must update implementations when replacing the repository.
- New `PlaybackProvider.isExperimental` property with default `false`; existing authorised providers are treated as production providers.
- `PlaybackPlan` has a new additive `providerErrors: Map<String, String>` field with default empty map.
- No Room schema change. New diagnostics files live under app-private `files/diagnostics/` and do not affect Library or downloads.
- Diagnostics rotation uses two files; clearing logs never touches downloads, Library rows, watch progress or settings.
