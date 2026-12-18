TeAmoRoll 1.3.1 — Mihon Integration Preview (stability update)

This is a preview build of the `feature/mihon-integration` branch.

### APK files

- `TeAmoRoll-1.3.1-mihon-preview-debug.apk` — debug-signed APK for testing.
- `TeAmoRoll-1.3.1-mihon-preview-release.apk` — release build (minified). If no signing secrets are configured, the file is named `TeAmoRoll-1.3.1-mihon-preview-release-unsigned.apk` and is not production-signed.
- `TeAmoRoll-checksums.txt` — SHA-256 hashes of both APKs.

### Changes

- Low-memory GitHub anime dataset: the provider now streams `anime-offline-database.jsonl` into a disk-backed Room index (database schema version 2). Search, filters and pagination use SQL `LIMIT/OFFSET`; the full dataset is not held in RAM. A new release is written to a new generation and the old local copy stays active until commit. Failed or cancelled downloads discard staging rows.
- GitHub rate limits: persisted `X-RateLimit-*` / `Retry-After` state, conditional `If-None-Match` / ETag release checks, 6-hour refresh interval, HTTP 304 reuse and offline cache fallback. No fixed one-request-per-second delay is treated as the quota.
- ODbL v1.0 + DbCL v1.0 attribution for both `cedya77/anime-offline-database` and `manami-project`: new Settings → About → Open source licences screen, Manage Sources attribution, and `docs/OPEN_SOURCE_LICENSES.md` with share-alike guidance.
- Manage Sources: the extension section now states clearly that the real Mihon extension loader is not connected. Install actions are disabled, and no Mihon source is claimed to be installed or working.
- Tests added for streaming parsing, large-dataset memory behaviour, cache recovery, rate-limit responses, ETag/304 reuse, cancellation, offline fallback and batched inserts.

### Still not complete

- No Android device or emulator was available. UI layout and real-device performance were not tested. The JVM memory test is not a device memory measurement.
- A real Mihon extension has not been loaded by a real runtime. Extension discovery, installation, source registration and browsing remain blocked until the extension loader is integrated.
- Release APK is unsigned when no `TEAMO_*` signing secrets are configured. The debug APK is signed with the Android debug key for testing only.
