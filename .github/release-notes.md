## TeAmoRoll v1.3.0-beta — testing pre-release

Version: **1.3.0** (versionCode **4**)
Branch: `main`

This is a pre-release/beta build. Real-device validation is still pending.

### APK files

- `TeAMoRoll-debug.apk` — signed with the Android debug key. Use this for testing.
- `TeAMoRoll-release-unsigned.apk` — release build, unsigned because no release keystore is configured.
- `TeAMoRoll-checksums.txt` — SHA-256 hashes of both APKs.
- `TeAmoRoll-*` files are copies with the brand spelling. The APK contents are the same.

A signed `TeAMoRoll-release.apk` is not provided because no release keystore is configured.

### Added

- **Settings → Error & Logs** screen with recent errors, error count, latest error time, category/severity, expandable stack traces, filters (All, Application, Playback, Network, Sources, Downloads, Storage), and Copy latest error / Copy diagnostic report / Copy recent logs / Clear logs actions.
- Local structured diagnostics in `core:diagnostics`: bounded rotated files (300 entries, 256 KB per file, main + `.1` backup), background-thread writes, crash handler, and redaction of secrets, tokens, cookies, auth headers, private paths, content URIs and URL query values.
- Separate **Experimental playback sources** section in Manage sources, off by default. It lists legal public HLS/DASH test streams (Mux test-streams and Shaka Player demo assets), clearly marked **not anime**, for testing playback, seeking, buffering and error handling.
- Experimental `PlaybackProvider` registry support (`isExperimental`, disabled by default, no requests while disabled, per-provider error state that clears after recovery). Production playback registry remains empty.
- Tests for sanitizer, codec/store limits/rotation, formatter/report, filters, experimental provider enable/disable/error recovery, test catalog validation, settings defaults and routes.

### Not added (policy)

- No unofficial anime scrapers or unlicensed stream extractors were integrated. A repository license does not grant rights to anime streams. Repository rule 2 forbids piracy and unofficial streams. Details and inspected repositories are in `docs/GITHUB_PROVIDER_RESEARCH.md`.
- No fake anime data or fabricated playback URLs.

### Verification

- Full JVM tests: 144 distinct test cases across 19 classes (191 executions in 26 XML files including variants), **0 failures, 0 errors**.
- `assembleDebug`: **BUILD SUCCESSFUL**.
- `assembleRelease`: **BUILD SUCCESSFUL** (R8 minify and resource shrink); unsigned because no `TEAMO_*` signing secrets exist.
- `lintDebug`: **BUILD SUCCESSFUL**, 0 errors, 77 warnings.
- `aapt2`: package `dev.teamoroll.android`, versionName `1.3.0`, versionCode `4`, label `TeAmoRoll`, adaptive icon.
- Public test-stream endpoints returned HTTP 200 on 2026-12-17. This is reachability only.

### Not verified / limitations

- No emulator or physical device was available. Compose UI, clipboard, crash capture, log rotation on real storage, ExoPlayer HLS/DASH playback, seeking, buffering, retry and cleanup were **not** runtime-tested.
- No licensed anime streaming provider is bundled. Anime playback inside the app still requires local files or exported/managed downloads.
- Release APK is unsigned. The debug APK is signed with the Android debug key for testing only.

### Build workflow

The APK files on this release are built by the `.github/workflows/release-apk.yml` workflow on push of the workflow dispatch event. The attached checksum files contain the SHA-256 hashes of the attached APKs.
