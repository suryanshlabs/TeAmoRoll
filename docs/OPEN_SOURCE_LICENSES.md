# Open Source Licences and Attribution

TeAmoRoll is a local-first personal app. This page records third-party data and
licence terms shown in **Settings → About → Open source licences**.

## Anime Offline Database

- Project: [cedya77/anime-offline-database](https://github.com/cedya77/anime-offline-database)
- Original project: [manami-project/anime-offline-database](https://github.com/manami-project/anime-offline-database)
- Full licence text: https://github.com/cedya77/anime-offline-database/blob/main/LICENSE
- Licence: **Open Database License (ODbL) v1.0** for the database, and
  **Database Contents License (DbCL) v1.0** for individual contents.
  - ODbL v1.0: https://opendatacommons.org/licenses/odbl/1-0/
  - DbCL v1.0: https://opendatacommons.org/licenses/dbcl/1-0/

### Required attribution

Attribution must name **both**:

1. `cedya77/anime-offline-database`, the current maintainer and publisher.
2. `manami-project/anime-offline-database`, the original project whose final
   release is the seed for the continuation.

TeAmoRoll shows this attribution in **Settings → Manage sources** (GitHub Anime
Database card), **Settings → About → Open source licences**, provider details
for imported anime, and this documentation. TeAmoRoll is not affiliated with
either project.

### Share-alike and redistribution

The ODbL share-alike term applies to the database and to modified versions of
the database:

- If a redistributed database, or a modified/derived database, is conveyed to
  others, it must be offered under the **ODbL v1.0**.
- Attribution to both projects must be kept.
- The database must stay open: do not apply technical measures (DRM, access
  controls, licence keys) that restrict others from using it.
- Keep notices and the licence text with any redistributed copy.

**TeAmoRoll does not bundle or redistribute the database in the APK.** When the
optional GitHub Anime Database source is enabled, the app downloads the public
release asset directly from GitHub and stores a local copy in its Room database
on the user's device for personal use. No TeAmoRoll server exists. If a build,
backup, fork, export or other distribution shares that stored database or a
modified version of it, the ODbL attribution and share-alike terms above apply.

### Data format and access

- Release metadata: GitHub REST API
  `GET https://api.github.com/repos/cedya77/anime-offline-database/releases/latest`.
- Dataset asset: `anime-offline-database.jsonl`, streamed one JSON object per
  line into a disk-backed Room index. The zstd variant is not used because the
  project has no verified Android zstd decoder dependency.
- The source is **metadata only**. It supplies no streaming or playback links.
  Individual metadata providers keep their own rights in the data they publish.

## Metadata providers

- **Tenrai** — https://api.tenrai.org/v1. Public, keyless metadata API with a
  Jikan v4-compatible schema. TeAmoRoll is not affiliated with Tenrai or
  MyAnimeList. Attribution is shown in the source list, details and home feed.
- **Kitsu** — https://kitsu.io/api/edge. Public read-only metadata API. Kitsu
  permits personal non-commercial use and its API use is subject to separate
  terms available on request. Users can disable Kitsu. TeAmoRoll is not
  affiliated with Kitsu.

Other libraries, AndroidX, Kotlin, Kotlin Coroutines, Hilt, Room, Retrofit,
OkHttp, Gson, Coil, Media3 and Compose keep their own licence texts. This app
does not bundle a licensed anime streaming provider.
