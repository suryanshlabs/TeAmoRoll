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
- Wi-Fi-only (default ON): starting or resuming a download on metered network is refused with a clear message.
- Pause stops an active export job and keeps the partial `.part`/`.meta.json` in app-private cache. Resume reuses the partial data when the server identity is unchanged. Type B uses `DownloadManager.pauseDownloads()/resumeDownloads()` with stop reasons.
- Cancel removes the job, deletes the partial file and meta sidecar, and removes the row. Retry resets a failed/paused/canceled row to `QUEUED`.

## File naming

- Sanitised segments: `/ \\ : * ? " < > |` replaced, control chars removed, leading/trailing dots and spaces trimmed, `..` eliminated, blank names become `Untitled`, max 80 chars.
- Existing files are never overwritten: `SafDocumentStore.createUniqueFile` appends ` (2)`, ` (3)`, … before the extension.
