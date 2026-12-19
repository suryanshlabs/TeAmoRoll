# TeAmoRoll

TeAmoRoll is a native Android app (Kotlin, Jetpack Compose, Material 3, Media3, Room, Hilt) for anime, manga, manhwa and light novel discovery and playback. The app is a shell: it ships no content, runs no backend, and hosts nothing. Sources arrive at runtime through extensions — anime through WebView, HLS extraction or a direct API, and reading through Mihon/Tachiyomi-compatible extension stores split into Manga, Manhwa, Manhwa 18+ and Light Novel categories. Local-first: no accounts, no ads, no analytics.

Package: `dev.teamoroll.android` · minSdk 26 · target/compile SDK 35 · version 2.1.0

## Features

- **Metadata libraries**: Tenrai (public REST API, Jikan v4-compatible) and Kitsu (public read-only JSON:API) enabled by default. Optional GitHub Anime Database source (off by default) streams the ODbL-licensed `cedya77/anime-offline-database` JSONL release into a local disk index. AniList is not shipped because its terms prohibit competing tracker apps. Manage every source in **Settings → Manage sources**, split into catalogue, playback and additional information sources.
- **Home**: featured, trending, popular and this-season rows from the first enabled library, plus continue-watching and genre shortcuts.
- **Search**: **All Libraries** is the default. Queries every enabled library in parallel with separate rate limits and timeouts, cancels stale searches, merges duplicates into one card ("Found in N catalogues"), keeps attribution, and shows partial results when a library fails.
- **Details**: combined metadata, episode/chapter lists, relations and a "Where to Watch" section listing only verified options.
- **Player**: Media3/ExoPlayer with seek (±10 s and slider), speed 0.5x–2x, audio/subtitle pickers, quality menu, episode drawer, autoplay next, fullscreen, resume position, progress saving, and copy-stream-URL.
- **Downloads**: manual only, Wi-Fi-only default ON. Type A exports files to `TeAmoRoll/<Title>/Season NN/Episode NN.ext` in a user-chosen SAF folder; Type B uses Media3 managed offline downloads. Separate controls for connections per download and simultaneous episode downloads.
- **Library**: watchlist, continue watching, history and local file playback.
- **Settings**: theme, Data Saver, download preferences, playback preferences, storage info with per-category cache usage (confirmed clearing), and Error & Logs.
- **Error & Logs**: structured local diagnostics for crashes, search failures, network errors, playback and HLS/DASH errors, downloads and storage. Filter by category, expand sanitized traces, copy reports. Secrets, tokens, private paths and URL query values are redacted.
- **Pages**: Home, Discover, Library, Downloads and More, with reading categories kept separate from anime.

## Sources and extensions

The app is a reader and player shell. It hosts no content and runs no server.

- **Reading extensions** (Manga, Manhwa, Manhwa 18+, Light Novel) use a Mihon/Tachiyomi-compatible source runtime. Stores are added through editable repo URLs, and the Extension Browser lists them per category so a user picks the category they want instead of scrolling a mixed wall.
- **Anime** has three separate paths: **Web** (pure WebView, zero scraping), **Scraper** (HLS/m3u8 extraction into Media3) and **API** (stream URLs read from a GitHub dataset or API). Crunchyroll-style DRM playback runs through WebView with Widevine EME intact — nothing is decrypted.
- **One-tap install**: the store is seeded from a bundled `repo.json`. Install happens on tap — nothing downloads or installs on its own. The app never carries a source site name in its code.

## Modules

- **Modules**: overview of metadata providers, extension runtime, playback engines, downloader and trackers, each with status and enable/disable.
- **Source repositories**: add, remove, reorder and refresh extension stores; trust signing keys; add a custom `repo.json`.
- **DNS & privacy**: DNS-over-HTTPS provider selection, ad-block toggle, filter-list subscriptions and cosmetic filtering status.
- **Browser**: in-app WebView browser with address bar, tabs, bookmarks, history, desktop mode, downloads hook, ad-block toggle and "open stream in player".
- **Permissions**: live permission status with real system prompts — storage (SAF), notifications, battery optimisation, unknown sources and network.
- **Data & storage**: cache and storage breakdown with confirmed clearing.

## Design

- **No in-app anime streaming source is bundled.** The app does not scrape by itself — sources arrive at runtime through extensions. Widevine is not decrypted; playback runs through WebView EME from an `https://` origin. No CDN proxy, no Cloudflare bypass, no content hosting. All sources arrive at runtime from user-editable repo URLs. The metadata registry and the playback registry are completely separate.
- **Privacy**: no accounts, no analytics, no tracking, no ad SDK. Diagnostics stay on the device.
- **Kitsu terms caveat**: public read-only GETs without an account; can be disabled in Manage libraries. See [docs/PROVIDERS.md](docs/PROVIDERS.md).
- **Signing**: release APKs are always signed. Without configured signing secrets the release variant falls back to the debug key so the APK stays installable.
- **Branding**: launcher icon, adaptive icon, Android 12+ splash and in-app logo use the TeAmoRoll mark. App name, application ID and package remain `dev.teamoroll.android`.

## Install

1. Download **TeAmoRoll.apk** from the latest release and install it (allow installs from your file manager if asked).
2. Download **teamo-core-extension.apk**.
3. Open the app → **More → Modules → Extensions → Install from file** → pick the extension APK.
4. Categories populate. Nothing else to configure.

`repo.json` is the extension store index and `SHA256SUMS.txt` contains checksums.

## Build

See [docs/BUILD.md](docs/BUILD.md). Short version (JDK 17, Android SDK 35, Gradle 8.9):

```bash
./gradlew :app:assembleDebug      # debug APK (signed, installable)
./gradlew test                    # JVM unit tests
./gradlew :app:assembleRelease    # release APK
./gradlew :extensions:core:assembleRelease   # core extension APK
```

Outputs: `app/build/outputs/apk/debug/app-debug.apk`, `app/build/outputs/apk/release/`, `extensions/core/build/outputs/apk/release/`.

## Project layout

```text
app/          Application, MainActivity, NavHost, manifest, resources
build-logic/  Convention plugins
core/         model, common, diagnostics, designsystem, navigation, network,
              database, datastore, media, downloads, storage
domain/       catalogue, library, playback, downloads, storage contracts
data/         implementations matching domain
feature/      home, search, details, player, downloads, library, settings
extensions/   core extension module (separate APK)
docs/         architecture, database, playback, downloads, storage, providers,
              compatibility, build, testing, privacy
```

## Documentation

- [AGENTS.md](AGENTS.md) — repository rules
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — module graph and data flow
- [docs/DATABASE.md](docs/DATABASE.md) — Room tables and DataStore keys
- [docs/PLAYBACK.md](docs/PLAYBACK.md) — source selection, player, tracks, resume
- [docs/DOWNLOADS.md](docs/DOWNLOADS.md) — Type A and Type B pipelines
- [docs/STORAGE.md](docs/STORAGE.md) — SAF folder layout and app-private storage
- [docs/PROVIDERS.md](docs/PROVIDERS.md) — metadata providers and streaming policy
- [docs/BUILD.md](docs/BUILD.md) — toolchain, commands, signing, R8
- [docs/TESTING.md](docs/TESTING.md) — test coverage and manual checklist
- [docs/PRIVACY.md](docs/PRIVACY.md) — data handling and permissions

## License

Third-party data attribution lives in [docs/OPEN_SOURCE_LICENSES.md](docs/OPEN_SOURCE_LICENSES.md). ODbL v1.0 + DbCL v1.0 share-alike terms apply to the anime database assets.dex
build-logic/ Convention plugins
core/ 11 modules: model, common, diagnostics, designsystem, navigation,
 network, database, datastore, media, downloads, storage
domain/ 5 pure-JVM contract modules: catalog, library, playback, downloads, storage
data/ 5 implementation modules matching domain
feature/ 7 Compose feature modules: home, search, details, player, downloads, library, settings
docs/ Architecture, database, playback, downloads, storage, providers, compatibility, build, testing, privacy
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
- [docs/GITHUB_PROVIDER_RESEARCH.md](docs/GITHUB_PROVIDER_RESEARCH.md) — GitHub source research
