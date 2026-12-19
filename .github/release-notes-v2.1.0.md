# TeAmoRoll v2.1.0

TeAmoRoll is a zero-content-host shell: anime and reading sources arrive at runtime through extension APKs.

## Install (2 files)

1. Download `TeAmoRoll-latest.apk` (installable, always signed) and `teamo-core-extension.apk`.
2. Install and open `TeAmoRoll-latest.apk` (Android 8.0+). The seeded `repo.json` already carries the extension SHA-256, size and signing key.
3. Go to **Settings → Extensions**. "TeAmo Core" is listed from the store. Tap **Install** once. The app downloads the APK, checks SHA-256 and size, then installs.
4. Open **Discover** or the bottom category tabs: Anime (Web), Anime (Scraper), Anime (API), Manga, Manhwa, Manhwa 18+, Light Novel.

`teamo-core-extension.apk` can also be installed offline with **Settings → Extensions → Install from file (APK)**.

## What is in this release

- **Extension install fix**: APK files are written read-only and the extension folder keeps read/execute permission; the class loader uses `codeCacheDir/extensions` for dex output. Store install and install-from-file use the same helper, and updates delete the old file while it is writable.
- **Checksum enforced**: store install rejects a download with a missing or wrong SHA-256 or a wrong size. The release workflow computes the real SHA-256, size and signer hash of the CI-built extension APK and injects them into `repo.json` before the app build, so the seeded store also carries them. Install progress and failures appear in Error & Logs.
- **Signed APK**: the release APK is signed with the release keystore when GitHub Secrets are set, otherwise with the debug key. Unsigned assets are no longer published. Stable asset names: `TeAmoRoll-latest.apk`, `teamo-core-extension.apk`, `repo.json`, `SHA256SUMS.txt`.
- **Modules screens**: Modules, Source repositories, DNS & privacy, Browser, Permissions, Data & storage and About are real screens. No "coming soon" entries remain.
- **Browser**: in-app WebView browser with address/search bar, back/forward/reload, up to 5 tabs, bookmarks and history (Room), desktop mode, downloads, ad-block toggle, element picker, incognito and "Open in player" for HLS URLs.
- **Source repositories**: add, edit, remove, reorder and refresh repos, import a custom `repo.json`, and edit trusted signing key hashes.
- **DNS & privacy**: DoH provider choice (Cloudflare / AdGuard / custom), ad-block and cosmetic filter toggles, filter list subscriptions. These settings are read by the WebView network layer.
- **Permissions**: real status (Granted / Denied / Not asked) with Grant buttons that open the Android system screen.
- **Player**: quality, subtitle/audio tracks, and copy stream URL.
- **Security check**: `scripts/check-secrets.sh` scans tracked files in CI.

## Notes

- The app shell contains no source site name and no content host. All source names and parsers are inside the extension APK.
- Device testing is still required for on-device flows (install, browse, read, playback, WebView EME).
