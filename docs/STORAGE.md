# Storage

TeAmoRoll requests **no storage permissions**. It uses the Storage Access Framework and app-private directories only.

## SAF folder

- The user picks a destination with `ACTION_OPEN_DOCUMENT_TREE` (Settings → Download folder, Downloads screen, or at download time). The tree URI is persisted with `takePersistableUriPermission(READ | WRITE)` and saved in DataStore together with a display label.
- `SafDocumentStore` wraps `DocumentFile` and `ContentResolver`:
  - `ensureExportDirectory(treeUri, animeTitle, seasonNumber, isMovie)` finds or creates `TeAmoRoll/`, then the sanitised anime folder, then `Season NN/` for series.
  - `createUniqueFile(directory, fileName, mimeType)` creates the document or a numbered variant if the name exists.
  - `openInputStream`, `openOutputStream`, `delete`, `hasPersistedWritePermission`, `querySize`.
- The default folder shown to the user is `Movies/TeAmoRoll`; the app never creates files outside the tree the user granted.

## Output layout

```text
<user-selected tree>/
└── TeAmoRoll/
    ├── Demon Slayer Kimetsu no Yaiba/
    │   ├── Season 01/
    │   │   ├── Episode 01.mp4
    │   │   └── Episode 02.mp4
    │   └── Season 02/
    │       └── Episode 01.mkv
    └── A Silent Voice/
        └── Movie.mp4
```

Season folders use the anime's `seasonNumber` (default 1; a "Season N" suffix in the title is recognised by metadata). Movies use no season folder.

## Three storage categories

1. **Exported media** — Type A exported video files in the user-selected SAF folder.
2. **Managed Media3 offline downloads** — Type B offline packages in app-private storage.
3. **Temporary cache** — `.part` files and `.meta.json` sidecars for direct HTTP Type A downloads, plus the Coil image cache.

Normal streaming never triggers a full permanent download. Temporary files are bounded or removed by the repository cleanup paths.

## App-private storage

| Path | Use |
|---|---|
| `filesDir/` (Room DB `teamoroll.db`, DataStore `teamoroll_settings.preferences_pb`, Media3 `media3_downloads.db`) | Persistent app data; Type B offline media lives here |
| `cacheDir/export_tmp/` | Temporary `.part` files and `.meta.json` sidecars for Type A HTTP downloads |
| `cacheDir/image_cache/` | Coil image cache (80 MB max) |

Settings → Clear temporary files clears the export temp files and stale entries. Clearing never touches exported files in the user's folder.

## Local file linking

Users can link a video file for an anime/episode with `ACTION_OPEN_DOCUMENT` (`video/*`). The URI is stored in `local_sources` with `takePersistableUriPermission` where supported. The player plays it directly and the Download sheet can copy it into the TeAmoRoll folder.

## Cache categories (Settings > Storage)

- **Image cache** — Coil disk/memory cache (`cache/image_cache`) for posters and banners. Clearing keeps downloads and metadata.
- **Temporary files** — other files in the app cache directory. `export_tmp` (in-progress export scratch files) is always kept.
- **Metadata cache** — cached anime catalogue rows in Room (`anime`, plus child aliases/mappings/episodes/relations). Clearing deletes only rows not referenced by `watchlist`, `watch_progress`, `playback_history` or `downloads`, then runs `VACUUM` to reclaim space.
- Exported downloads live in the user-selected SAF folder (`TeAmoRoll/...`), and managed offline downloads live in Media3 storage; neither is inside these cache buckets, so cache cleanup never deletes downloaded anime.
