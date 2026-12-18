# TeAmoRoll v2.0.0

TeAmoRoll is a zero-content-host shell: anime and reading sources arrive at runtime through extension APKs.

## Install (2 files, one tap)

1. Download `TeAmoRoll-v2.0.0-debug.apk` (installable, signed with the debug key) and `teamo-core-extension-1.0.0.apk`.
2. Install and open `TeAmoRoll-v2.0.0-debug.apk` (Android 8.0+).
3. Go to **Settings → Extensions**. "TeAmo Core" is already listed from the seeded `repo.json` store.
4. Tap **Install** once.
5. Open **Discover** and pick a category: Anime (Web), Anime (Scraper), Anime (API), Manga, Manhwa, Manhwa 18+, or Light Novel. Its sources are there.

`teamo-core-extension-1.0.0.apk` can also be installed offline with **Settings → Extensions → Install from file (APK)**. `repo.json` is the store index. `SHA256SUMS.txt` lists real SHA-256 hashes for every asset.

## What is in this release

- **Extension runtime**: child-first class loader, `teamoroll.extension.CLASS` meta-data entry point, `lib-` version check, real install/uninstall/update state, UNTRUSTED badge without crashes.
- **Seeded store**: `repo.json` `extensionList` entries seed Settings → Extensions on startup. Install happens only on tap. Store refresh pulls `repo.json` from the release assets.
- **TeAmo Core extension**: separate APK (`dev.teamoroll.extension.core`, versionName `lib-1.0.0`) with sources for Manga, Manhwa, Manhwa 18+, Light Novel, Anime Web, Anime Scraper and Anime API.
- **Category pages**: each Discover category shows the sources of installed extensions for that category; source browse, details, chapter/episode list, image reader, HLS/MP4 player and WebView playback are wired.
- **WebView stack**: https origin, EME left intact (no DRM decryption), fullscreen custom view handling, rotation survival, ad-host network block, cosmetic filters, "using an ad blocker" notice dismisser.
- **Player**: quality select, subtitle track select, audio select, copy stream URL.

## Notes

- The app shell contains no source site name and no content host. All source names and parsers are inside the extension APK.
- `TeAmoRoll-v2.0.0-release-unsigned.apk` is unsigned because no signing secrets are stored in the repository.
- Device testing is still required for the on-device flows; see the build report for what was verified by commands.
