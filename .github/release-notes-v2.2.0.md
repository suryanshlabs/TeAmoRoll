# TeAmoRoll v2.2.0

TeAmoRoll is a zero-content-host shell: anime and reading sources arrive at runtime through extension APKs.

## What changed

- **Reader rewrite:** the chapter reader now supports Paged LTR, Paged RTL, and Vertical continuous (webtoon) modes. Tap left/right to turn pages, tap center to zoom. Pinch-to-zoom with pan. Keep-screen-on toggle. Background colour options: black, white, grey.
- **Version bump:** app 2.1.0 → 2.2.0 (versionCode 8 → 9), core extension lib-1.0.0 → lib-2.2.0 (versionCode 1 → 2).
- **Extension APK filename:** fixed to match the release workflow expectation (`teamo-core-extension-2.2.0-release.apk`).

## Install (2 files)

1. Download `TeAmoRoll-2.2.0.apk` (installable, always signed) and `teamo-core-extension.apk`.
2. Install and open `TeAmoRoll-2.2.0.apk` (Android 8.0+). The seeded `repo.json` already carries the extension SHA-256, size and signing key.
3. Go to **Settings → Extensions**. "TeAmo Core" is listed from the store. Tap **Install** once. The app downloads and installs the extension APK.
4. Open **Discover** → tap any category (Manga, Manhwa, Light Novel, Anime Scraper, Anime Web, Anime API) to see the installed sources.

## Sources in TeAmo Core

- **MangaDex** — manga, manhwa, manhua, manhwa 18+ (reading)
- **Standard Ebooks** — public domain light novels (reading)
- **TioAnime** — scraper (HLS extraction) and web (WebView) anime
- **Public HLS Dataset** — API stack playback proof

## Signing

`TeAmoRoll-2.2.0.apk` is signed with the debug key because release signing secrets are not set. The APK is installable.
