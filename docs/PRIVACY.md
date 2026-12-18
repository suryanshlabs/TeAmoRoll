# Privacy

TeAmoRoll is local-first and collects nothing.

- **No accounts, no analytics, no ads, no crash reporters, no tracking SDKs.**
- **No TeAmoRoll backend.** The only network traffic is:
  - Metadata GETs to Tenrai (`https://api.tenrai.org/v1`) and Kitsu (`https://kitsu.io/api/edge`) when enabled. Disabled libraries make no requests.
  - Optional GitHub Anime Database reads only when the user enables it: `GET https://api.github.com/repos/cedya77/anime-offline-database/releases/latest` (conditional ETag checks at most every 6 hours) and the release asset `anime-offline-database.jsonl` downloaded from GitHub. When off, zero requests are made.
  - Image downloads from URLs returned by metadata providers (posters, banners, thumbnails).
  - Explicit, user-confirmed HTTP downloads from source URLs, using direct byte-range requests for one file at a time.
  - Public HLS/DASH test-stream playback only after the user enables an experimental test source and taps **Test playback in player**.
  - External provider links opened in the user's browser (the browser's own privacy policy applies).
- **Local data** stays on the device: Room database (library, progress, history, downloads, cached metadata, and the optional GitHub anime index with its ETag/rate-limit state), DataStore preferences (settings, export folder URI), Media3 offline files, Coil image cache, and the bounded diagnostics log files (`files/diagnostics/diagnostics.log` and `.1`). Android cloud backup is disabled (`android:allowBackup="false"`).
- **Diagnostics logs** are local and are never uploaded automatically. Secrets, tokens, authorization/cookie headers, API keys, private file paths, content URIs and URL query values are redacted before storage and when copied. Clipboard copy happens only after the user taps a copy action. The log is capped at 300 entries and 256 KB per file (main + one backup). Clearing logs removes both files.
- **Storage**: only the folder the user explicitly grants via the Storage Access Framework is written to. No broad storage permissions are requested. Clearing app data or uninstalling removes app-private data; exported files in the user's folder remain until the user deletes them.
- **Network security**: cleartext HTTP is blocked; external links must be HTTPS.
- **Notifications**: only used for foreground download progress, and only while a user-confirmed download runs.
- **Permissions used**: INTERNET, ACCESS_NETWORK_STATE (Wi-Fi-only checks), FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, POST_NOTIFICATIONS (download progress on Android 13+). No location, contacts, camera, microphone, or storage permissions.

Third-party services contacted directly by the app: Tenrai and Kitsu for metadata reads, GitHub (`api.github.com` and GitHub release asset URLs) only when the optional GitHub Anime Database source is enabled, plus the image hosts returned in metadata. Their own privacy policies and terms govern those requests. The GitHub database is ODbL v1.0 + DbCL v1.0; see [OPEN_SOURCE_LICENSES.md](OPEN_SOURCE_LICENSES.md).
