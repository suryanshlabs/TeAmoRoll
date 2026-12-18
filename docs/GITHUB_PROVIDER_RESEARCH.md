# GitHub Provider Research

Research date: 2026-12-16 (stance updated 2026-12-18)

> **Current stance (v1.4.0-ext):** TeAmoRoll is a shell that hosts zero content. Anime playback runs through runtime sources in three separate stacks: WebView sites, scraper sources (HLS to Media3) and API sources. Reading runs through the Mihon-compatible extension runtime. Extension repositories are user-editable URLs; categories are separate and install happens on user tap. No source site name is hardcoded in app code. Widevine is never decrypted; playback uses WebView EME. Cloudflare bypass, content hosting and CDN proxying are not allowed. The sections below are the historical research record; older lines about the pre-extension policy describe the earlier state.

This document records research on public GitHub repositories that were considered as sources for anime catalogue data or playback/streaming APIs for TeAmoRoll.

Method: GitHub public REST API (unauthenticated) and public repository contents (README, license, topics, stars, forks, last commit, releases).

Rules applied:

- Public GitHub code is research only. Availability of a repository does not grant rights to upstream anime content.
- No stream URL is treated as authorized. Only providers with a documented integration agreement may be integrated.
- TeAmoRoll's metadata providers are Tenrai and Kitsu only.
- AniList is not registered (terms prohibit use in competing anime list/tracker apps).
- The public Jikan API is discontinued and stays disabled.

## Candidate repositories

| # | Repository | Description | Language | License | Stars | Forks | Last commit | Classification |
|---|------------|-------------|----------|---------|-------|-------|-------------|----------------|
| 1 | [walterwhite-69/Anivexa-API](https://github.com/walterwhite-69/Anivexa-API) | Anime streaming aggregator API - episodes & stream links from multiple providers via a single AniList ID. | TypeScript (README indicates web stack) | None | 147 | 203 | 2026-12-12 | D - unofficial website scraper / aggregator |
| 2 | [RyanWTF7/hianime-api](https://github.com/RyanWTF7/hianime-api) | Unofficial REST API for zanix.tr - anime details, episodes, and streaming links by scraping. | TypeScript | MIT | 49 | 92 | 2026-12-15 | D - unofficial website scraper |
| 3 | [wajik45/wajik-anime-api](https://github.com/wajik45/wajik-anime-api) | REST API for anime streaming and download, anime subtitles (Indonesia). | Node.js / Express | MIT | 107 | 114 | 2026-07-21 | D - unofficial website scraper |
| 4 | [hexxt-git/anime-sdk](https://github.com/hexxt-git/anime-sdk) | TypeScript SDK for building anime streaming apps; normalizes catalogue sources and resolves direct playable streams or page URLs. | TypeScript | None | 52 | 20 | 2026-06-25 | G - architecture-only reference |
| 5 | [miukyo/aniyoi-api](https://github.com/miukyo/aniyoi-api) | REST API for anime subtitles and streaming (Indonesia). | Node.js / Express | MIT | 58 | 18 | 2024-02-15 | D - unofficial website scraper |

## Additional search

A GitHub repository search for "anime api" was performed. The top results were not authorised anime catalogue or playback APIs (for example danmaku APIs, seedance prompt collections, and an unofficial Jikan mirror). They are recorded here only as search noise and are not candidates.

## Per-repository findings

### 1. walterwhite-69/Anivexa-API

- URL: https://github.com/walterwhite-69/Anivexa-API
- Status: not archived, but no license.
- Activity: last commit 2026-12-12; no releases.
- Findings: aggregates episode lists and stream links from multiple providers behind one endpoint keyed by an AniList ID.
- Limitations: unofficial; relies on third-party websites; no license; AniList ID dependency conflicts with this project's rules.
- Integration decision: not integrated (D).

### 2. RyanWTF7/hianime-api

- URL: https://github.com/RyanWTF7/hianime-api
- Status: not archived; MIT license; last release v0.0.8 (2026-12-15).
- Activity: last commit 2026-12-15; 0 open issues.
- Findings: REST API over Zanix; version badge 2.3.0 in README; homepage https://zanix.tr.
- Limitations: unofficial; scraped content; no authorization.
- Integration decision: not integrated (D).

### 3. wajik45/wajik-anime-api

- URL: https://github.com/wajik45/wajik-anime-api
- Status: not archived; MIT license; 9 open issues.
- Activity: last commit 2026-07-21; no releases.
- Findings: streams and downloads anime subtitles from multiple Indonesian sources (otakudesu, kuramanime, oploverz).
- Limitations: unofficial; source domains change frequently; no authorization.
- Integration decision: not integrated (D).

### 4. hexxt-git/anime-sdk

- URL: https://github.com/hexxt-git/anime-sdk
- Status: not archived; last release v1.1.0 (2026-06-17).
- Activity: last commit 2026-06-25; 4 open issues.
- Findings: TypeScript SDK; normalizes catalogue sources and content providers; resolves direct playable streams or page URLs (with subtitle tracks). README mentions metadata providers AniList, MAL (Jikan), Kitsu.
- Limitations: no license; references AniList and Jikan, which are excluded for this project; usage restrictions unknown.
- Integration decision: not integrated (G - architecture-only reference).

### 5. miukyo/aniyoi-api

- URL: https://github.com/miukyo/aniyoi-api
- Status: not archived; MIT license; 1 open issue.
- Activity: last commit 2024-02-15 (stale); no releases.
- Limitations: unofficial; stale project; no authorization.
- Integration decision: not integrated (D).

## Current authorised metadata providers

- Tenrai: https://api.tenrai.org/v1 (enabled)
- Kitsu: https://kitsu.io/api/edge (enabled)

## Excluded sources

- AniList GraphQL: not registered. Terms prohibit use in competing anime list/tracker apps.
- Jikan: public API discontinued (issue #613, 1 October 2026). Stays disabled.

## Integration policy outcome

No GitHub repository above was integrated as a metadata or playback provider.

## Second research pass (2026-12-17)

A second pass searched GitHub for anime catalogue APIs, metadata providers and playback-provider projects. Each candidate was checked for activity, documentation, license, terms/attribution, and whether it provides metadata, catalogue data or authorized playback.

| # | Repository / service | What it is | License | Maintenance | Classification | Decision |
|---|---|---|---|---|---|---|
| 6 | [cedya77/anime-offline-database](https://github.com/cedya77/anime-offline-database) | Weekly JSON/JSONL dataset of anime entries with cross-referenced provider IDs (MAL, AniList, Kitsu, AniDB and more). Follows the archived manami-project dataset. | ODbL v1.0 + Database Contents License v1.0 (attribution to this project and manami-project; share-alike for redistributed database) | Active; weekly releases (week 36 2026); 24 commits since Aug 2026 | B - compatible catalogue dataset, not a live API | **Not integrated in this pass.** License is compatible with attribution, but it is a bulk static file, not a search/details API. Adding it would need a separate local import design, ODbL attribution UI and redistribution review. Documented as a future mapping option only. |
| 7 | [beorgsh/anime-metadata-api](https://github.com/beorgsh/anime-metadata-api) | Self-hosted Python service; AniList ID in, episode titles/images from AniList + Fribb + TMDB. | No license file | New (Aug 2026), 1 commit | E - unlicensed service built on excluded AniList plus TMDB key | **Excluded.** No license, depends on AniList (excluded for this app) and a TMDB API key, and needs self-hosting. |
| 8 | [enrell/animedb](https://github.com/enrell/animedb) | Rust metadata project for local media servers (local SQLite or remote-first GraphQL API). | MIT | Active (created Apr 2026, 105 commits) | G - architecture reference / self-hosted | **Excluded.** No public hosted endpoint; it is a self-hosted server that pulls from upstream sources with their own terms. Its provider abstraction is a useful reference only. |
| 9 | [daffineq/kuroji-api](https://github.com/daffineq/kuroji-api) | TypeScript anime API that indexes data from AniList, Kitsu, Shikimori, TMDB, TVDB, MAL and Zerochan, exposes GraphQL. | MIT | Active (2025-2026, 764 commits) | G - self-hosted aggregator of third-party data | **Excluded.** Requires running your own instance and indexing; upstream terms (AniList, MAL, TMDB, etc.) still apply to the data. |
| 10 | [Shineii86/MiruroAPI](https://github.com/Shineii86/MiruroAPI) | Serverless REST API returning M3U8 streams from Miruro providers. | Not checked / no license shown in search | Active | D - unofficial streaming scraper | **Excluded.** Scrapes/aggregates stream URLs; violates the no-piracy rule. |
| 11 | [animap.id](https://animap.id/) | Read-only public mapping/metadata API (no auth) over snapshots from AniDB, MAL, AniList, ANN, Kitsu, Anime-Planet, aniSearch. | No license or terms published; API "under active development", routes may change | Early | F - possible future source, terms unclear | **Not integrated.** No published license/terms or attribution requirements, and the service warns that routes and formats may change. Revisit only after written terms are published. |

### Outcome of the second pass

- The metadata registry stays at **Tenrai** and **Kitsu**. Both are documented public APIs, enabled by default, and integrated behind the modular `AnimeMetadataProvider` adapter in `data:catalog`.
- No new GitHub repository was added as a metadata source. Every streaming-oriented repository (`Anivexa-API`, `hianime-api`, `wajik-anime-api`, `aniyoi-api`, `MiruroAPI`) is excluded because it scrapes unofficial websites.
- No authorized playback provider was found. The `AuthorizedPlaybackProviderRegistry` stays empty; playback uses local files, exported/managed downloads and validated external official links.
- `anime-offline-database` is the only licence-compatible catalogue dataset found. It is recorded as a future ID-mapping option, not shipped now.

## Third pass (2026-12-17)

This pass rechecked streaming and stream-extraction candidates and looked for a legally usable provider for experimental playback. Repository fields were checked again with the GitHub REST API on 2026-12-17.

### Rechecked candidates

| Repository | Archived | Last push | License reported | Result |
|---|---|---|---|---|
| `walterwhite-69/Anivexa-API` | No | 2026-12-12 | None | Rejected: scrapes third-party streaming sites; no authorization. |
| `RyanWTF7/hianime-api` | No | 2026-12-15 | MIT | Rejected: unofficial scraper/wrapper for an external streaming site. The MIT license covers the wrapper code, not the anime streams. |
| `wajik45/wajik-anime-api` | No | 2026-07-21 | MIT | Rejected: scrapes multiple unofficial Indonesian streaming sites. |
| `hexxt-git/anime-sdk` | No | 2026-06-25 | None | Rejected: no license; resolves streams from third-party sites; depends on AniList/Jikan. |
| `miukyo/aniyoi-api` | No | 2024-02-15 | MIT | Rejected: stale unofficial scraper. |
| `Shineii86/MiruroAPI` | — | — | — | GitHub API returned 404 during this pass; not available. |
| `cedya77/anime-offline-database` | No | 2026-12-13 | ODbL/NOASSERTION | Not an API or playback source; metadata mapping only. Not integrated. |

### Why no GitHub streaming repository was added

The request for this pass asked to ignore license checks and add any working GitHub API source. Under the current extension-runtime model, anime playback is provided by runtime sources the user adds: WebView sites, scraper sources (HLS extraction into Media3) and API sources. TeAmoRoll itself hosts zero content and fetches no source pages on its own. An MIT or other repository license covers only the repository's own code; it does not grant rights to the anime streams that the code points to. Widevine is never decrypted; DRM playback uses WebView EME only. Cloudflare bypass is not allowed.

No streaming repository is hardcoded into app code. Runtime extension repositories and user-entered sources supply the sources at runtime.

### Legal public test streams integrated for experimental playback testing

To test the Media3 pipeline without unlicensed anime content, two public test assets were added to `domain/playback/ExperimentalPlaybackCatalog.kt`. They are clearly marked **not anime**, are off by default, are listed in a separate Manage Sources section, and open in the local player route without attaching to anime catalogue entries or Library rows.

| ID | Asset / repository | URL | Format | Endpoint check 2026-12-17 | Limits / test result |
|---|---|---|---|---|---|
| `public_hls_mux` | Mux public test streams (test-streams.mux.dev), Big Buck Bunny | `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` | HLS (`application/x-mpegURL`) | HTTP 200, content type `audio/mpegurl` | Reachable only. Not anime. No device playback, seeking, buffering, or retry test was possible (no emulator/device). |
| `public_dash_shaka` | Shaka Player demo assets, Angel One | `https://storage.googleapis.com/shaka-demo-assets/angel-one/dash.mpd` | DASH (`application/dash+xml`) | HTTP 200, content type `application/dash+xml` | Reachable only. Not anime. No device playback, seeking, buffering, or retry test was possible (no emulator/device). |

These test streams are for player-pipeline testing only. They are not metadata providers and are not evidence that any anime provider works. Their code is isolated so the whole experimental catalog can be removed easily.

## Fourth pass (2026-12-17): selected GitHub API experiment

### Selection

`cedya77/anime-offline-database` is the only GitHub-hosted candidate with a
real documented API path and a licence that allows use with attribution:

- Repository: https://github.com/cedya77/anime-offline-database
- Licence: ODbL v1.0 + Database Contents License v1.0 (attribution to the
  project and manami-project; share-alike for redistributed databases).
- API: GitHub REST API `GET https://api.github.com/repos/cedya77/anime-offline-database/releases/latest`
  (documented at https://docs.github.com/en/rest/releases/releases).
- Asset (current implementation, corrected 2026-12-18): `anime-offline-database.jsonl`
  from the latest release. Checked on 2026-12-18: release `2026-50`,
  published 2026-12-13, 61,585,415 bytes. The repository also publishes
  `anime-offline-database.jsonl.zst` (5,993,779 bytes) and a minified JSON
  asset; zstd is not used because the project has no verified Android zstd
  decoder dependency, and the 61.5 MB minified JSON is not downloaded.
- Data shape: one metadata line (`license`, `lastUpdate`, `$schema`) followed
  by one anime JSON object per line (title, synonyms, type, episodes, status,
  animeSeason, picture/thumbnail, duration, score, studios, tags, sources).
- Limits: unauthenticated GitHub REST is 60 requests/hour. The provider
  persists `X-RateLimit-*` / `Retry-After` state, sends `If-None-Match` with
  the saved ETag, accepts HTTP 304, checks at most every 6 hours, and embeds
  no token.
- Classification: **metadata provider only** (catalogue metadata). It has no
  streaming or playback links, so it is not labelled as an anime streaming
  source and is not placed in the playback registry.

### Architecture of the integrated experiment

- Native metadata adapter in `data:catalog/GitHubAnimeDatabaseProvider.kt`
  behind the existing `AnimeMetadataProvider` interface. It is not an extension
  APK and not wrapped as a fake extension.
- OFF by default; enabled per user in Settings → Manage sources. When off, the
  registry excludes it and no request is made. If turned off during a search,
  the late result is dropped.
- Streams `anime-offline-database.jsonl` line by line into a disk-backed Room
  index in schema version 2 (`github_anime_entries`, `github_anime_meta`).
  Search, filters, home, details and pagination use SQL queries with
  `LIMIT/OFFSET`; the full dataset is never kept in RAM. The earlier in-memory
  minified-JSON snapshot from the first experiment was removed.
- New releases are inserted into a new generation. The current generation remains
  active until parsing and insertion commit; failed or cancelled downloads
  discard staging rows. The previous local dataset is kept when an offline or
  rate-limited refresh fails.
- Attribution for both `cedya77/anime-offline-database` and `manami-project`,
  the ODbL v1.0 + DbCL v1.0 licence links and share-alike terms are shown in
  Manage sources and Settings → About → Open source licences. See
  [OPEN_SOURCE_LICENSES.md](OPEN_SOURCE_LICENSES.md).
- No scraper, HTML parser, WebView extraction, CAPTCHA bypass or DRM logic.

### Outcome of the third pass

- Metadata registry unchanged: **Tenrai** and **Kitsu** only.
- Anime playback is delivered through runtime extension sources (WebView, scraper and API stacks), not a compile-time source list.
- Experimental playback sources: two legal public test streams, off by default, separate from anime and production sources.
- Runtime playback of the public test streams still needs verification on a real device or emulator.
