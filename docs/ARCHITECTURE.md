# Architecture

TeAmoRoll is a single-module-per-layer Android app using Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, Media3/ExoPlayer, Retrofit/OkHttp, and Coil. It follows Clean Architecture with 28 Gradle modules.

## Module graph

```
app
 ├─ feature:home, feature:search, feature:details, feature:player,
 │  feature:downloads, feature:library, feature:settings
 │     ├─ domain:catalog, domain:library, domain:playback,
 │     │  domain:downloads, domain:storage        (pure JVM contracts)
 │     ├─ core:model, core:common, core:designsystem, core:navigation
 │     └─ core:media (feature:player only)
 ├─ data:catalog, data:library, data:playback, data:downloads, data:storage
 │     ├─ domain:* (implements contracts)
 │     └─ core:model, core:common, core:network, core:database, core:datastore,
 │        core:storage, core:downloads, core:media
 └─ core:designsystem, core:navigation
```

| Layer | Modules | Responsibility |
|---|---|---|
| core | `model`, `common`, `designsystem`, `navigation`, `network`, `database`, `datastore`, `media`, `downloads`, `storage` | Pure models, shared helpers, theme/components, routes, Tenrai/Kitsu APIs with separate throttles, Room DB, preferences DataStore, ExoPlayer wrapper, Media3 DownloadService, SAF helper |
| domain | `catalog`, `library`, `playback`, `downloads`, `storage` | Repository interfaces, provider registries, identity resolution and catalogue merge, playback planning and track matching, download rules |
| data | `catalog`, `library`, `playback`, `downloads`, `storage` | Repository implementations, Tenrai/Kitsu adapters, multi-connection downloader, Hilt bindings |
| feature | `home`, `search`, `details`, `player`, `downloads`, `library`, `settings` | Compose screens + `@HiltViewModel` ViewModels |
| app | `app` | `TeAmoRollApp` (`@HiltAndroidApp`, Coil `ImageLoaderFactory`), `MainActivity`, NavHost, bottom bar, manifest |

Build logic lives in `build-logic/convention` with the plugins `teamo.android.library`, `teamo.android.library.compose`, `teamo.android.feature`, `teamo.application`, and `teamo.jvm.library`.

## Provider separation

- `AnimeMetadataProviderRegistry` (domain:catalog) holds metadata catalogues: Tenrai and Kitsu. It is the only registry `CatalogRepositoryImpl` uses.
- `AuthorizedPlaybackProviderRegistry` (domain:playback) holds authorised playback providers. It is empty in this build. It never supplies metadata, and the metadata registry never supplies playable URLs.
- The only bridge is `externalLinks` metadata (validated HTTPS links opened in the external browser).

## Data flow

- **Catalogue**: `CatalogRepositoryImpl` reads enabled library IDs from DataStore, calls each enabled provider concurrently with a 15-second timeout per provider, and merges results with `CatalogAggregator` (dedup, metadata fill, attribution). `AnimeIdentityResolver` resolves canonical rows against local Room data. Canonical rows, mappings, aliases, episodes and relations go into Room.
- **Home**: uses the first enabled library; in-memory TTL 10 minutes, then saved metadata offline. Disabled libraries make no requests.
- **Library / history**: watchlist, watch progress, and watch history are Room tables, exposed as `Flow`s.
- **Playback**: `PlayerViewModel` asks `PlaybackSessionManager` for a `PlaybackPlan` (authorised in-app source > local linked file > external official link > unavailable). `PlaybackEngine` configures ExoPlayer with the Data Saver constraint and applies preferred audio/subtitle tracks through `TrackMatcher`.
- **Downloads**: `DownloadRepositoryImpl` handles Type A (parallel byte-range HTTP download or local copy, then SAF export) and Type B (Media3 managed offline via `TeAmoDownloadService`). A gate limits simultaneous export jobs separately from per-file connections.
- **Settings**: DataStore preferences, observed by `MainActivity` for theme and Data Saver.

## Error handling

Network and provider failures are converted to user-readable messages (`toUserMessage`, `MetadataException`). All-Libraries search returns partial results plus per-provider error messages. Cancellation is rethrown so stale searches do not update UI. Every screen has loading, empty, and error states with retry where it makes sense.
