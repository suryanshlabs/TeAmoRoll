TeAmoRoll 1.3.1 — Mihon Integration Preview (UI / category separation + Settings rewrite)

This is a preview build of the `feature/mihon-integration` branch.

### APK files

- `TeAmoRoll-1.3.1-mihon-preview-debug.apk` — debug-signed APK for testing.
- `TeAmoRoll-1.3.1-mihon-preview-release.apk` — release build (minified). If no signing secrets are configured, the file is named `TeAmoRoll-1.3.1-mihon-preview-release-unsigned.apk` and is not production-signed.
- `TeAmoRoll-checksums.txt` — SHA-256 hashes of both APKs.

### Changes

- Navigation redesign: bottom bar is now Home / Discover / Library / Downloads / More. Search moved into Discover. More menu exposes Modules, Source repositories, Browser, DNS & privacy, Permissions, Data & storage, Error & logs, Settings, About and Open-source licences.
- Discover screen: combined browse surface with category chips (Watch, Read, Manga, Manhwa, Manhua, Webtoon, Comics, Light Novel, Websites, Live TV) and content sections (Featured, Trending, Popular, Recently Added, Genres).
- Web section: website directory with curated and user-added sites, bookmarks persisted in DataStore, in-app WebView browser with back/forward/reload/stop/home, URL bar, loading progress and external-open. No scraping. Pure WebView, zero content hosting.
- Settings rewrite: SettingsRepository extended with website bookmarks and user-added websites. Manage Sources and extension states preserved.
- Lint fixes: Media3 `UnstableApi` opt-in annotations added to PlaybackEngine; `OfflineDownloadManager` `StandaloneDatabaseProvider` annotated.
- Tests: existing tests pass (0 failures). TeAmoDestinationsTest updated for new routes.

### Still not complete

- No Android device or emulator was available. UI layout and real-device performance were not tested.
- A real Mihon extension has not been loaded by a real runtime. Extension discovery, installation, source registration and browsing remain blocked until the extension loader is integrated.
- Release APK is unsigned when no `TEAMO_*` signing secrets are configured. The debug APK is signed with the Android debug key for testing only.
- Lint has pre-existing Media3 `UnstableApi` and `ACCESS_NETWORK_STATE` (library module) warnings that are not related to this sprint.
