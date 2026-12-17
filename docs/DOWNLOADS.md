# Downloads

All downloads are manual: the user opens the Download sheet from the player or details screen, picks a source, and confirms an explicit dialog. Streaming never enqueues a download automatically.

## Two independent controls

- **Connections per download** (2, 4, 8, 16, or 32; default 2) controls the maximum number of parallel byte-range requests for **one** file. The requested value is a maximum: effective connections are capped by the number of chunks, server range support, and the device memory cap. If the server does not support ranges, the engine falls back to 1 connection and reports that in telemetry.
- **Simultaneous episode downloads** (1, 2, or 3; default 1) controls how many independent episode jobs may run at the same time. It does not change the number of HTTP connections inside one file.

Both values persist in DataStore. The Downloads screen shows requested, effective, active connection count and current speed for every HTTP download.

## Type A pipeline (`DownloadRepositoryImpl`)

1. Validate prerequisites: SAF tree permission still granted, destination writable, storage space check via `DownloadRules.hasEnoughSpace`, cache space check.
2. For local-file copies, read the `content://` source through `SafDocumentStore.openInputStream` and stream into the created document.
3. For HTTP(S) sources, download to `cacheDir/export_tmp/<id>.part` with a direct HTTP downloader (`MultiConnectionDownloader`):
   - A `Range: bytes=0-0` probe detects 206 responses, `Content-Range`, `ETag`/`Last-Modified`, and total size.
   - The file is partitioned into byte chunks; ranges are requested with the correct start/end and written at the correct offsets in the temporary file.
   - Only servers that accept valid 206 responses are used for parallel ranges. HTTP 200/416 on a range request falls back to a single full download.
   - Completion is verified by byte count and chunk coverage.
   - HTTP 429/503/408/5xx are retried with `Retry-After` when present; invalid `Content-Range` responses fail fast.
   - Cancellation or pause keeps the `.part` file plus a `.meta.json` sidecar with completed chunks. Resume revalidates URL, total, chunk size and ETag/Last-Modified; a changed identity restarts. The resume note is shown in telemetry.
   - Telemetry reports requested/effective/active connections and speed.
4. On success, copy the temp file into the SAF document and delete the temp file and meta sidecar. On failure, the half-written SAF document is removed; the partial HTTP file is kept only for pause/resume or marked failed for retry as described below.
5. Cancellation is distinguished from failure (`CancellationException` is rethrown). Pausing marks the row `PAUSED` first and keeps the partial HTTP file for resume.

## Queue semantics

- Statuses: `QUEUED`, `DOWNLOADING`, `PAUSED`, `COMPLETED`, `FAILED`, `CANCELED`.
- Allowed transitions are defined and tested in `DownloadRules`.
- Duplicate requests: a second request for the same anime/episode and storage type reuses an existing `QUEUED`, `DOWNLOADING`, `PAUSED` or `COMPLETED` task (`DownloadRules.isDuplicateTask`). `FAILED` and `CANCELED` tasks are not treated as duplicates, so retry works.
- Source URLs: only `https://` and user-picked `content://` URIs are accepted (`DownloadRules.isAllowedDownloadSource`). Cleartext `http://` is rejected early with a clear message.
- Insufficient storage: checked before start and again before writing each export chunk (`DownloadRules.hasEnoughSpace` with a 32 MB safety margin; error message shows the bytes needed). This is verified by unit tests for the rule and by the downloader test; the real device free-space path is not runtime-tested.
- Wi-Fi-only (default ON): starting or resuming a download on metered network is refused with a clear message.
- Pause stops an active export job and keeps the partial `.part`/`.meta.json` in app-private cache. Resume reuses the partial data when the server identity is unchanged. Type B uses `DownloadManager.pauseDownloads()/resumeDownloads()` with stop reasons.
- Cancel removes the job, deletes the partial file and meta sidecar, and removes the row. Retry resets a failed/paused/canceled row to `QUEUED`.

## File naming

- Sanitised segments: `/ \\ : * ? " < > |` replaced, control chars removed, leading/trailing dots and spaces trimmed, `..` eliminated, blank names become `Untitled`, max 80 chars.
- Existing files are never overwritten: `SafDocumentStore.createUniqueFile` appends ` (2)`, ` (3)`, … before the extension.

## Audit summary (version 1.2.0)

- Workflow preserved: manual confirmation sheet, Type A SAF export under `Movies/TeAmoRoll/...` (SAF tree `TeAmoRoll/<Anime>/Season NN/Episode NN.ext`), Type B Media3 managed offline.
- Quality selection: the Download sheet passes the selected source's quality label into the download row. Runtime UI flow is unverified on a device.
- Connection options 2/4/8/16/32: verified in JVM tests against a local HTTP server (file integrity and byte coverage for every option).
- HTTP Range: 206 detection, fallback for 200/416, invalid `Content-Range` rejection, no-range server fallback: verified in JVM tests.
- Interrupted downloads: pause keeps the partial file and sidecar; resume revalidates ETag/Last-Modified; changed ETag restarts; cancellation is distinguished: verified in JVM tests.
- Duplicate tasks and allowed source schemes: pure rules in `DownloadRules`, covered by `DownloadRulesTest`.
- Insufficient storage: rule and pre-download check covered by tests; actual device StatFs behaviour is unverified.
- The download directory name `TeAmoRoll` is unchanged.
