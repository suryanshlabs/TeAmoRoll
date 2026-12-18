# TeAmoRoll

TeAmoRoll is a native Android app (Kotlin, Jetpack Compose, Material 3, Media3, Room, Hilt) for browsing anime metadata, keeping a personal library and watch progress, playing your own video files, and managing manual offline downloads. Sources are added at runtime through extensions — anime streaming through WebView, HLS extraction or a direct API, and reading through Manga, Manhwa and Light Novel extension categories. It is local-first: no accounts, no ads, no analytics, no backend.

Package: `dev.teamoroll.android` · minSdk 26 · target/compile SDK 35 · version 2.0.0 (7)

## Install (v2.0.0)

Download two files from the [v2.0.0 release](https://github.com/suryanshlabs/TeAmoRoll/releases/tag/v2.0.0):

1. `TeAmoRoll-v2.0.0-debug.apk` — the installable app (signed with the debug key).
2. `teamo-core-extension-1.0.0.apk` — the TeAmo Core extension (valid APK, signed with the debug key).

Install order and first run:

1. Install `TeAmoRoll-v2.0.0-debug.apk` on the Android device (Android 8.0+). Allow install from this source when Android asks.
2. Open TeAmoRoll → **Settings → Extensions**. "TeAmo Core" is already listed from the seeded `repo.json` store.
3. Tap **Install** once. The app downloads the extension from the release, checks its checksum, loads it, and registers its sources.
4. Open **Discover** and tap a category: Anime (Web), Anime (Scraper), Anime (API), Manga, Manhwa, Manhwa 18+, or Light Novel. The sources of that category appear.
5. Tap a source to browse, open a title, and pick a chapter or episode.

No second APK install is needed. `teamo-core-extension-1.0.0.apk` is also in **Settings → Extensions → Install from file (APK)** for offline use. `TeAmoRoll-v2.0.0-release-unsigned.apk` is provided for signing with your own key; `repo.json` and `SHA256SUMS.txt` are release assets too.

## Features

- **Metadata libraries**: Tenrai (public REST API, Jikan v4-compatible) and Kitsu (public read-only JSON:API) are enabled by default. An optional GitHub Anime Database source (off by default) streams the ODbL-licensed `cedya77/anime-offline-database` JSONL release into a local disk index. AniList is removed from the release because its terms prohibit competing tracker apps. Jikan is shown only as retired because its public API was discontinued. Manage every source in **Settings → Manage sources** (catalogue sources, playback sources and additional information sources in three separate sections), or in the older Manage libraries screen.
- **Open source licences**: **Settings → About → Open source licences** shows attribution for `cedya77/anime-offline-database` and `manami-project` and the ODbL v1.0 + DbCL v1.0 share-alike terms. The database is not bundled in the APK. See [docs/OPEN_SOURCE_LICENSES.md](docs/OPEN_SOURCE_LICENSES.md).
- **Home**: featured, trending, popular, and this-season rows from the first enabled library, plus continue-watching and genre shortcuts.
- **Search**: **All Libraries** is the default. It queries every enabled library at the same time with separate rate limits and timeouts, cancels stale searches, merges duplicate anime into one card ("Found in N catalogues"), keeps provider attribution, and shows partial results if one library fails. A source selector filters to one library. Genre, format, year, sort and paging work as before.
- **Details**: combined metadata from all libraries that know the anime, a "Where to Watch" section that lists only verified options (authorised in-app sources, files on this device, validated official provider links opened in the browser), a "Metadata sources" section with provider IDs and attribution, episodes, and relations. Playback availability is separate.
- **Player**: custom Media3/ExoPlayer controls with seek (±10 s and slider), speed 0.5x–2x, audio/subtitle track pickers, quality menu, episode drawer with watch states, autoplay next, fullscreen/landscape, resume position, progress saving every few seconds and on exit, explicit download sheet, error overlay with retry.
- **Downloads**: manual only after confirmation. Wi-Fi-only default ON. Type A exports files to `TeAmoRoll/<Title>/Season NN/Episode NN.ext` in a user-chosen SAF folder; Type B uses Media3 managed offline downloads for segmented streams. Two separate download controls: **Connections per download** (2/4/8/16/32, default 2, parallel byte ranges for one file) and **Simultaneous episode downloads** (1/2/3, default 1, separate jobs). Download cards show requested/effective/active connections and speed.
- **Library**: watchlist, continue watching, watch history, and local file playback.
- **Settings**: theme (dark/light/system), Data Saver (default OFF) with max height, Wi-Fi-only downloads, connections per download, simultaneous episode downloads, autoplay next, preferred audio/subtitle language, seek interval (5/10/15/30/60 seconds, default 10) for player skip buttons and double-tap seeking, double-tap seeking enable/disable (default on), download folder picker, Manage sources, storage info, per-category cache usage (MB) with confirmed clearing for image cache, temporary files and metadata cache (downloads and library data are kept), and **Error & Logs**.
- **Error & Logs**: structured local diagnostics from app crashes, metadata/search failures, network/HTTP errors, playback and HLS/DASH errors, provider failures, downloads, cache/storage and database/DataStore errors. Filter by category, expand a sanitized stack trace, copy the latest error, recent logs or a full diagnostic report, and clear logs after confirmation. Secrets, tokens, private paths and URL query values are redacted. See [docs/DIAGNOSTICS.md](docs/DIAGNOSTICS.md).
- **Extensions**: **Settings → Extensions** shows the seeded store (`repo.json` with `extensionList` entries), install-on-tap for `TeAmo Core`, install from a local APK file (SAF), uninstall, and an extension browser split by category (Manga, Manhwa, Manhwa 18+, Light Novel, Anime Web, Anime Scraper, Anime API). An installed APK loads through a child-first class loader using the `teamoroll.extension.CLASS` meta-data entry point. `versionName` must start with `lib-`. An untrusted or broken APK is marked `UNTRUSTED` and never crashes the app. Category pages list only the sources declared by installed extensions. Source names and parsers live inside the extension APK, never in the app shell.
- **Ad blocking in the WebView stack**: network requests to known ad hosts are blocked in `shouldInterceptRequest`, cosmetic filters hide ad containers, and a JS notice dismisser removes "using an ad blocker" overlays. It re-runs on every page finish (including SPA navigation) and falls back gracefully if a page would go blank.
- **Experimental playback test streams**: Settings → Manage sources has a separate **Experimental playback sources** section, off by default. It lists legal public HLS/DASH test streams (not anime) for testing Media3 playback, seeking, buffering and error handling. Each source can be enabled/disabled separately. No streaming source ships in the APK; sources are added at runtime through extensions.

## Sources and extensions

The app is a reader and player shell. It hosts no content and runs no server. The TeAmo Core extension lives in `extensions/core/` and is published as a separate APK; the store index is `extensions/repo.json`.

- **Reading extensions** (Manga, Manhwa, Manhwa 18+, Light Novel) use a Mihon/Tachiyomi-compatible source runtime. Extension stores are added through editable repo URLs, and the Extension Browser lists them per category so a user picks the category they want instead of scrolling a mixed wall.
- **Anime** has three separate paths: **Web** (pure WebView, zero scraping), **Scraper** (HLS/m3u8 extraction into Media3) and **API** (stream URLs read from a GitHub dataset or API). Crunchyroll-style DRM playback runs through WebView with Widevine EME intact — nothing is decrypted.
- Nothing is installed until the user taps install. Store indexes are fetched at runtime; the app code never carries a source site name.

## Design

- **No in-app anime streaming source is bundled.** The app does not scrape by itself — sources arrive at runtime through extensions. Widevine is not decrypted; playback runs through WebView EME. No CDN proxy, no Cloudflare bypass, no content hosting. All sources arrive at runtime from user-editable repo URLs. The metadata registry and the playback registry are completely separate.
- **Kitsu terms caveat.** Kitsu allows personal non-commercial use and states that API use is subject to separate terms available on request. TeAmoRoll uses public read-only GETs without an account and lets you turn Kitsu off in Manage libraries. Read [docs/PROVIDERS.md](docs/PROVIDERS.md).
- **Release signing requires your own key.** No key or password is in the repository. Without the `TEAMO_*` signing secrets, the release APK is unsigned.
- **Branding**: the launcher icon, adaptive icon, Android 12+ splash screen and in-app logo use the approved TeAmoRoll logo mark (deep purple tile, cream profile silhouette, coral film strip). App name TeAmoRoll, application ID and package remain `dev.teamoroll.android`.

## Build

See [docs/BUILD.md](docs/BUILD.md). Short version (JDK 17, Android SDK 35, Gradle 8.9):

```bash
./gradlew :app:assembleDebug # debug APK
./gradlew :app:assembleRelease # release APK (signed only if signing secrets exist)
./gradlew :extensions:core:assembleRelease # TeAmo Core extension APK
./gradlew test # JVM unit tests
```

Release output: `app/build/outputs/apk/release/` (`app-release.apk` when signed, otherwise `app-release-unsigned.apk`); debug output: `app/build/outputs/apk/debug/app-debug.apk`. Copies are in `artifacts/`. The release workflow builds both a debug APK and the release APK.

## Project layout

```text
app/ Application, MainActivity, NavHost, manifest, resources
extensions/core/ TeAmo Core extension APK (sources live here, not in the app)
extensions/repo.json seeded extension store index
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
