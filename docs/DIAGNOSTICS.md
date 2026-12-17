# Diagnostics and Error & Logs

Settings → **Error & Logs** (route `settings/logs`) shows recent diagnostic events recorded by the app.

## Log model

Every entry is a `DiagnosticEntry` (`core:diagnostics`) with:

- timestamp (epoch milliseconds),
- severity: `DEBUG`, `INFO`, `WARN`, `ERROR`,
- category: `APPLICATION`, `PLAYBACK`, `NETWORK`, `SOURCES`, `DOWNLOADS`, `STORAGE`,
- component (module or class name),
- short error code,
- short human-readable message,
- exception type, when available,
- sanitized stack trace, when available.

Successful network requests and routine debug steps are not logged. The log records failures and warnings only.

## What is captured

| Area | Examples | Category |
|---|---|---|
| App crash | uncaught exception handler (`APP_CRASH`) | Application |
| Metadata API | Tenrai/Kitsu HTTP errors, timeouts, malformed responses | Network / Sources |
| Catalogue search | all enabled sources failed, home feed failed, details failed | Sources |
| Playback / Media3 | ExoPlayer player errors (including HLS/DASH load, parse and network errors), source prepare failures | Playback |
| Sources | playback provider failures, including experimental providers | Sources |
| Downloads | enqueue rejection, Type A export failure, managed offline failure | Downloads |
| Cache / storage | cache usage/clear failure, download folder setup failure | Storage |
| Network | HTTP status, timeout, connection errors | Network |
| Database / DataStore | history write failure, progress save failure, DataStore read errors | Storage |

## Safety and redaction

Redaction is applied before an entry is written and again when a readable report is made. `DiagnosticSanitizer`:

- redacts every URL query parameter value (`?token=...`, signed stream parameters, keys),
- redacts `Authorization`, `Cookie`, `Set-Cookie`, password, token, session, secret and API-key fields,
- redacts `Bearer` and `Basic` credentials,
- hides `file://` private paths (`/data/...`, `/storage/...`, `/home/...`),
- replaces `content://` URIs with `content://<redacted>`,
- redacts 32+ character hex strings that can be API keys or signatures,
- bounds stack traces to 80 lines / 12,000 characters.

Passwords, tokens, cookies, authorization headers, API keys and private paths are never written to the log file or copied report.

## Storage, rotation and threading

- File: app-private `filesDir/diagnostics/diagnostics.log`.
- Main file plus one backup (`diagnostics.log.1`) for rotation.
- Limits: 300 entries total; each file is capped at 256 KB. Old entries are dropped when limits are reached.
- Entries survive app restarts. `Diagnostics.install()` loads the file on a dedicated background thread.
- Normal logging only enqueues work to one single-thread executor. The main thread does not wait for file I/O.
- A crash writes with a short bounded wait (400 ms) before the previous crash handler runs.
- All logging calls are wrapped so a logging failure never crashes the app.

The log files are removed when the user clears app data or uninstalls the app. They are not included in cloud backup (`allowBackup=false`).

## Copy actions

- **Copy latest error** — latest `ERROR` entry, or a clear "No error is recorded" message.
- **Copy diagnostic report** — app name, version name and version code (read from the installed package), Android release/API level, device manufacturer and model, stored entry count, error count, latest error time, and up to 50 recent entries newest first.
- **Copy recent logs** — up to 50 recent entries, newest first.
- **Clear logs** — asks for confirmation and deletes both log files. Downloads, Library and settings are not touched.

Clipboard copy uses the Android `ClipboardManager` with plain text under the label `TeAmoRoll diagnostics`.

## Limitations

- No device or emulator was available in the build environment. The Logs screen, clipboard copy, crash capture, file rotation on a real device and runtime playback errors are covered by JVM logic tests but were **not** run on a device.
- Diagnostic logs are local only. Nothing is uploaded automatically.
