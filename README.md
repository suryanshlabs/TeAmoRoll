# TeAmoRoll

TeAmoRoll is a native Android app (Kotlin, Jetpack Compose, Material 3, Media3, Room, Hilt) for browsing anime metadata, keeping a personal library and watch progress, playing your own video files, and managing manual offline downloads. It is local-first: no accounts, no ads, no analytics, no backend.

Package: `dev.teamoroll.android` · minSdk 26 · target/compile SDK 35 · version 1.3.1 (5)

## Features

- **Metadata libraries**: Tenrai (public REST API, Jikan v4-compatible) and Kitsu (public read-only JSON:API) are enabled by default. An optional GitHub Anime Database source (off by default) streams the ODbL-licensed `cedya77/anime-offline-database` JSONL release into a local disk index. AniList is removed from the release because its terms prohibit competing tracker apps. Jikan is shown only as retired because its public API was discontinued. Manage every source in **Settings → Manage sources** (catalogue sources, playback sources and additional information sources in three separate sections), or in the older Manage libraries screen.
- **Open source licences**: **Settings → About → Open source licences** shows attribution for `cedya77/anime-offline-database` and `manami-project` and the ODbL v1.0 + DbCL v1.0 share-alike terms. The database is not bundled in the APK. See [docs/OPEN_SOURCE_LICENSES.md](docs/OPEN_SOURCE_LICENSES.md).
- **Home**: featured, trending, popular, and this-season rows from the first enabled library, plus continue-watching and genre shortcuts.
- **Search**: **All Libraries** is the default. It queries every enabled library at the same time with separate rate limits and timeouts, cancels stale searches, merges duplicate anime into one card ("Found in N catalogues"), keeps provider attribution, and shows partial results if one library fails. A source selector filters to one library. Genre, format, year, sort and paging work as before.
- **Details**: combined metadata from all libraries that know the anime, a "Where to Watch" section that lists only verified options (authorised in-app sources, files on this device, validated official provider links opened in the browser), a "Metadata sources" section with provider IDs and attribution, episodes, and relations. Playback availability is separate.
- **Player**: custom Media3/ExoPlayer controls with seek (±10 s and slider), speed 0.5x–2x, audio/subtitle track pickers, quality menu, episode drawer with watch states, autoplay next, fullscreen/landscape, resume position, progress saving every few seconds and on exit, explicit download sheet, error overlay with retry.
- **Downloads**: manual only after confirmation. Wi-Fi-only default ON. Type A exports files to `TeAmoRoll/<Anime>/Season NN/Episode NN.ext` in a user-chosen SAF folder; Type B uses Media3 managed offline downloads for segmented streams. Two separate download controls: **Connections per download** (2/4/8/16/32, default 2, parallel byte ranges for one file) and **Simultaneous episode downloads** (1/2/3, default 1, separate jobs). Download cards show requested/effective/active connections and speed.
- **Library**: watchlist, continue watching, watch history, and local file playback.
- **Settings**: theme (dark/light/system), Data Saver (default OFF) with max height, Wi-Fi-only downloads, connections per download, simultaneous episode downloads, autoplay next, preferred audio/subtitle language, seek interval (5/10/15/30/60 seconds, default 10) for player skip buttons and double-tap seeking, double-tap seeking enable/disable (default on), download folder picker, Manage sources, storage info, per-category cache usage (MB) with confirmed clearing for image cache, temporary files and metadata cache (downloads and library data are kept), and **Error & Logs**.
- **Error & Logs**: structured local diagnostics from app crashes, metadata/search failures, network/HTTP errors, playback and HLS/DASH errors, provider failures, downloads, cache/storage and database/DataStore errors. Filter by category, expand a sanitized stack trace, copy the latest error, recent logs or a full diagnostic report, and clear logs after confirmation. Secrets, tokens, private paths and URL query values are redacted. See [docs/DIAGNOSTICS.md](docs/DIAGNOSTICS.md).
- **Experimental playback test streams**: Settings → Manage sources has a separate **Experimental playback sources** section, off by default. It lists legal public HLS/DASH test streams (not anime) for testing Media3 playback, seeking, buffering and error handling. Each source can be enabled/disabled separately. No anime scraper or unlicensed stream source is added.

## Important limitations (read before installing)

- **No in-app anime streaming source is bundled.** TeAmoRoll does not scrape sites, add unlicensed stream aggregators, or bypass DRM. The experimental section contains only legal public test streams for player testing, clearly marked as not anime. Anime playback inside the app works with video files you link from your device and with your exported/managed downloads. Official provider links from metadata open in your browser. The metadata registry and the authorised playback registry are separate.
- **Kitsu terms caveat.** Kitsu allows personal non-commercial use and states that API use is subject to separate terms available on request. TeAmoRoll uses public read-only GETs without an account and lets you turn Kitsu off in Manage libraries. Read [docs/PROVIDERS.md](docs/PROVIDERS.md).
- **Release signing requires your own key.** No key or password is in the repository. Without the `TEAMO_*` signing secrets, the release APK is unsigned.
- **Branding**: the launcher icon, adaptive icon, Android 12+ splash screen and in-app logo use the approved TeAmoRoll logo mark (deep purple tile, cream profile silhouette, coral film strip). App name TeAmoRoll, application ID and package remain `dev.teamoroll.android`.
- **Not runtime-tested on a device/emulator** in this environment (no KVM). Logic is covered by JVM unit tests, including a local HTTP server for the download engine. See [docs/TESTING.md](docs/TESTING.md) for the manual checklist. Gesture latency, cache clearing on real storage, and icon/splash rendering must be checked on a device.
- Type B managed offline downloads are implemented but no bundled provider produces an eligible source, so that path is untested with real content.

## Build

See [docs/BUILD.md](docs/BUILD.md). Short version (JDK 17, Android SDK 35, Gradle 8.9):

```bash
./gradlew :app:assembleDebug     # debug APK
./gradlew test                   # JVM unit tests
./gradlew :app:assembleRelease   # release APK (signed only if signing secrets exist)
```

Release output: `app/build/outputs/apk/release/` (`app-release.apk` when signed, otherwise `app-release-unsigned.apk`); debug output: `app/build/outputs/apk/debug/app-debug.apk`. Copies are in `artifacts/`. The release workflow builds both a debug APK and the release APK.

## Project layout

```
app/                 Application, MainActivity, NavHost, manifest, resources
build-logic/         Convention plugins
core/                11 modules: model, common, diagnostics, designsystem, navigation,
                     network, database, datastore, media, downloads, storage
domain/              5 pure-JVM contract modules: catalog, library, playback, downloads, storage
data/                5 implementation modules matching domain
feature/             7 Compose feature modules: home, search, details, player, downloads, library, settings
docs/                Architecture, database, playback, downloads, storage, providers, compatibility, build, testing, privacy
```

## Documentation

- [AGENTS.md](AGENTS.md) — repository rules
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — module graph and data flow
- [docs/DATABASE.md](docs/DATABASE.md) — Room tables and DataStore keys
- [docs/PLAYBACK.md](docs/PLAYBACK.md) — source selection, player, tracks, resume
- [docs/DOWNLOADS.md](docs/DOWNLOADS.md) — Type A and Type B pipelines, connections
- [docs/STORAGE.md](docs/STORAGE.md) — SAF folder layout and app-private storage
- [docs/PROVIDERS.md](docs/PROVIDERS.md) — Tenrai, Kitsu, optional GitHub anime database, disabled AniList/Jikan, streaming policy
- [docs/OPEN_SOURCE_LICENSES.md](docs/OPEN_SOURCE_LICENSES.md) — ODbL v1.0 + DbCL v1.0 attribution, cedya77/anime-offline-database, manami-project and share-alike terms
- [docs/PROVIDER_COMPATIBILITY.md](docs/PROVIDER_COMPATIBILITY.md) — candidate provider review
- [docs/BUILD.md](docs/BUILD.md) — toolchain, commands, signing, R8
- [docs/TESTING.md](docs/TESTING.md) — unit test coverage and manual checklist
- [docs/PRIVACY.md](docs/PRIVACY.md) — data handling and permissions
- [docs/GITHUB_PROVIDER_RESEARCH.md](docs/GITHUB_PROVIDER_RESEARCH.md) — GitHub source research and excluded candidates
- [docs/DIAGNOSTICS.md](docs/DIAGNOSTICS.md) — Error & Logs, redaction, storage limits and diagnostic report
- [docs/RELEASE_COMPATIBILITY.md](docs/RELEASE_COMPATIBILITY.md) — update, signing, migration and key stability rules

## Permissions

INTERNET, ACCESS_NETWORK_STATE, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS. No storage permissions: exported files use the Storage Access Framework.
