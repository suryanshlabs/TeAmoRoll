# Architecture

TeAmoRoll is a single-module-per-layer Android app using Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, Media3/ExoPlayer, Retrofit/OkHttp, and Coil. It follows Clean Architecture with 29 Gradle modules.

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
| core | `model`, `common`, `diagnostics`, `designsystem`, `navigation`, `network`, `database`, `datastore`, `media`, `downloads`, `storage` | Pure models, shared helpers, structured diagnostics and redaction, theme/components, routes, Tenrai/Kitsu APIs with separate throttles, Room DB, preferences DataStore, ExoPlayer wrapper, Media3 DownloadService, SAF helper |
| domain | `catalog`, `library`, `playback`, `downloads`, `storage` | Repository interfaces, provider registries, identity resolution and catalogue merge, playback planning and track matching, download rules |
| data | `catalog`, `library`, `playback`, `downloads`, `storage` | Repository implementations, Tenrai/Kitsu adapters, multi-connection downloader, Hilt bindings |
| feature | `home`, `search`, `details`, `player`, `downloads`, `library`, `settings` | Compose screens + `@HiltViewModel` ViewModels |
| app | `app` | `TeAmoRollApp` (`@HiltAndroidApp`, Coil `ImageLoaderFactory`), `MainActivity`, NavHost, bottom bar, manifest |

Build logic lives in `build-logic/convention` with the plugins `teamo.android.library`, `teamo.android.library.compose`, `teamo.android.feature`, `teamo.application`, and `teamo.jvm.library`.

## Provider separation

- `AnimeMetadataProviderRegistry` (domain:catalog) holds metadata catalogues: Tenrai and Kitsu. It is the only registry `CatalogRepositoryImpl` uses.
- `AuthorizedPlaybackProviderRegistry` (domain:playback) holds authorised playback providers. No licensed anime streaming adapter is bundled, so its production list is empty. It never supplies metadata, and the metadata registry never supplies playable URLs. Providers can be marked `isExperimental`; experimental providers are off by default, receive no requests while disabled, and report failures in an in-memory health map that clears after the next success. `PlaybackPlan.providerErrors` carries per-provider failures so callers can log them.
- Experimental playback test streams are in `ExperimentalPlaybackCatalog` (domain:playback), a separate list of legal public HLS/DASH test assets (not anime). They open in the local player route and are never attached to anime entries or Library rows. The file can be removed without changing the player.
- The only bridge is `externalLinks` metadata (validated HTTPS links opened in the external browser).
- `CatalogSourceSelection` and `ProviderHealth` (domain:catalog) are pure rules used by the repository and Manage Sources: disabled or unavailable sources get no requests, and the last failure per source is kept until it succeeds again. `CatalogRepository.observeProviderHealth()` exposes that map.
- Settings → **Manage sources** (`feature:settings/ManageSourcesScreen.kt`) has separate sections: A. Anime catalogue sources (enable/disable, status, last error), B. Playback sources (authorised production adapters from `AuthorizedPlaybackProviderRegistry`, or an explicit "none installed" state), B2. Experimental playback sources (off by default, legally usable public test streams and any experimental adapters, clearly labelled), C. Additional information sources (retired rows such as Jikan, informational only).
- **Diagnostics** (`core:diagnostics`, `feature:settings/DiagnosticsScreen.kt`): `Diagnostics` is a process-wide logger that writes bounded rotated files on a background thread. `DiagnosticSanitizer`, `DiagnosticLogCodec`, `DiagnosticLogStore`, `DiagnosticLogFilter` and `DiagnosticLogFormatter` are pure Kotlin and covered by JVM tests. Settings → Error & Logs shows entries, filters, stack traces and clipboard copy actions.
- Details → **Where to Watch** is built by `WhereToWatchBuilder` (domain:playback) from a `PlaybackPlan`: authorised in-app sources, local/downloaded files and validated official links only. It never invents a provider or URL.

## Data flow

- **Catalogue**: `CatalogRepositoryImpl` reads enabled library IDs from DataStore, calls each enabled provider concurrently with a 15-second timeout per provider, and merges results with `CatalogAggregator` (dedup, metadata fill, attribution). `AnimeIdentityResolver` resolves canonical rows against local Room data. Canonical rows, mappings, aliases, episodes and relations go into Room.
- **Home**: uses the first enabled library; in-memory TTL 10 minutes, then saved metadata offline. Disabled libraries make no requests.
- **Library / history**: watchlist, watch progress, and watch history are Room tables, exposed as `Flow`s.
- **Playback**: `PlayerViewModel` asks `PlaybackSessionManager` for a `PlaybackPlan` (authorised in-app source > local linked file > external official link > unavailable). `PlaybackEngine` configures ExoPlayer with the Data Saver constraint and applies preferred audio/subtitle tracks through `TrackMatcher`.
- **Downloads**: `DownloadRepositoryImpl` handles Type A (parallel byte-range HTTP download or local copy, then SAF export) and Type B (Media3 managed offline via `TeAmoDownloadService`). A gate limits simultaneous export jobs separately from per-file connections.
- **Settings**: DataStore preferences, observed by `MainActivity` for theme and Data Saver. Storage section uses `CacheRepository` (`domain:storage` contract, `data:storage/CacheRepositoryImpl`): image cache, temporary files and metadata cache usage/clear, with downloads and library rows preserved. Metadata clear removes cached anime rows not referenced by watchlist, progress, history or downloads.
- **Branding**: launcher icon (adaptive, monochrome), Android 12+ splash and in-app `BrandLogo` use the approved TeAmoRoll mark. `BrandLogo` lives in `core:designsystem` (`ic_teamo_logo.xml`); the app module owns `ic_launcher_foreground.xml`, `mipmap-anydpi-v26/ic_launcher*.xml`, colours and `values-v31/themes.xml`.
- **Player gestures**: single tap toggles controls immediately; when double-tap seeking is on, the next tap inside the double-tap timeout is treated as a double tap (seek left/right by the configured interval, control state restored). `SeekInterval.labelForMillis` is the single label source for the skip buttons and the overlay.

## Error handling

Network and provider failures are converted to user-readable messages (`toUserMessage`, `MetadataException`) and recorded in Error & Logs. All-Libraries search returns partial results plus per-provider error messages. Cancellation is rethrown so stale searches do not update UI. Every screen has loading, empty, and error states with retry where it makes sense. Uncaught exceptions are logged by the `Application` crash handler before the previous handler runs.
