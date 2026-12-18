# Metadata and Streaming Providers

Metadata catalogues and streaming/playback providers are separate registries. Users manage them in **Settings → Manage sources**, which has anime catalogue sources, production playback sources, a separate **Experimental playback sources** section, and additional information sources. The older Manage libraries screen remains available.

Metadata catalogues and streaming/playback providers are separate registries:

- `AnimeMetadataProviderRegistry` — metadata only.
- `AuthorizedPlaybackProviderRegistry` — authorised playback only.

## Metadata: Tenrai (enabled by default)

- Documentation: https://api.tenrai.org/documentation · Base: `https://api.tenrai.org/v1`
- Public access without a key. The documentation marks the service as beta. TeAmoRoll embeds no Server Key.
- Verified endpoints: `GET /anime`, `/anime/{id}/full`, `/top/anime`, `/seasons/now`, `/genres/anime`.
- Published public limits: 4 requests/second and 120 requests/minute. `RateLimitInterceptor` spaces Tenrai calls by at least 500 ms and honours `Retry-After` on 429/503, with bounded retries.
- Mapping: Jikan v4-compatible schema; `mal_id` is the provider entry ID. Score is converted from 10-point to 100-point. Synopsis HTML is converted to plain text. `relations` entries whose type is not `anime` are skipped. `streaming` links become external links (opened only in the browser).
- Attribution is shown on the Details screen and in the source list.

## Metadata: Kitsu (enabled by default, can be disabled)

- Documentation: https://hummingbird-me.github.io/api-docs · Base: `https://kitsu.io/api/edge`
- Public read-only GET endpoints only: `GET /anime`, `/anime/{id}`, `/genres`. No account, OAuth, user library, or Algolia key is used.
- JSON:API: `include=categories` supplies genre names; `links.next` drives pagination; page size is at most 20; offset = (page − 1) × limit.
- Rate limiting: Kitsu publishes no public numeric limit; TeAmoRoll spaces Kitsu calls by at least 1000 ms and honours 429/503 `Retry-After` with bounded retries.
- Terms caveat: Kitsu permits personal non-commercial use and says API use is subject to separate terms available on request. The Manage libraries screen shows this note; users can disable Kitsu and use Tenrai alone. Do not add write calls, account features, or commercial use without permission.
- Format and year filters are applied locally after the Kitsu page is fetched because Kitsu's search endpoint does not accept all of those filters.

## Metadata: GitHub Anime Database (experimental, off by default)

- Repository: https://github.com/cedya77/anime-offline-database, continuing the archived https://github.com/manami-project/anime-offline-database.
- Licence: ODbL v1.0 + DbCL v1.0. Attribution must name both projects. Share-alike applies to any redistributed or modified database. See [OPEN_SOURCE_LICENSES.md](OPEN_SOURCE_LICENSES.md).
- Documented API: GitHub REST API `GET https://api.github.com/repos/cedya77/anime-offline-database/releases/latest` (public, unauthenticated, 60 requests/hour). No GitHub token is embedded.
- Asset: `anime-offline-database.jsonl` from the latest release (verified release `2026-50`, 2026-12-13, 61,585,415 bytes; the repository also publishes a zstd variant, which is not used because the project has no verified Android zstd decoder).
- Implementation: native metadata adapter in `data:catalog/GitHubAnimeDatabaseProvider.kt` behind `AnimeMetadataProvider` (not an APK extension). It is **metadata only**: no streaming or playback links.
- Storage: the JSONL asset is streamed line by line into a disk-backed Room index (`github_anime_entries`, `github_anime_meta`, schema version 2). Search, filters and pagination run as SQL `LIMIT/OFFSET` queries on disk. The full dataset is never loaded into RAM. A new download writes a new generation; the old generation stays active until commit. Failed or cancelled downloads discard staging rows and keep the old cache. Entries without a MyAnimeList, AniList or Kitsu source ID are skipped because TeAmoRoll needs a stable provider ID (the `2026-50` asset parsed to 34,294 usable entries out of 38,744 anime lines in a JVM smoke check).
- Rate limits: the provider persists `X-RateLimit-Remaining`, `X-RateLimit-Reset` and `Retry-After` state. An exhausted quota or active backoff blocks requests before any network call. Release checks send `If-None-Match` with the saved ETag and accept HTTP 304. A new check runs at most once every 6 hours; a release tag equal to the local tag reuses the local index without downloading. No fixed one-request-per-second delay is treated as a quota.
- Offline: when a local generation exists, a failed or rate-limited refresh returns the local data and backs off for another refresh interval. Without a local copy, the provider returns a clear connection or rate-limit error.
- OFF by default (`defaultEnabled = false`). Disabled means zero requests; late results from a provider disabled mid-request are dropped by the catalogue repository.
- Attribution, licence link and share-alike terms are shown in **Manage sources** and **Settings → About → Open source licences**.
- Source: [docs/GITHUB_PROVIDER_RESEARCH.md](GITHUB_PROVIDER_RESEARCH.md).

## AniList (disabled and removed)

AniList GraphQL is not registered. Its current terms prohibit use in competing non-complementary anime list/tracker applications, and TeAmoRoll includes watchlist and tracking features. The DTOs, Retrofit/GraphQL API, provider, tests, and dependency wiring were removed. Do not re-add it unless written permission for this app is obtained.

## Jikan (disabled, retired)

The public Jikan API was discontinued on **1 October 2026** (Jikan issue #613). TeAmoRoll makes no calls to Jikan. `CatalogRepositoryImpl.providers()` lists Jikan only as an unavailable informational row in Manage libraries; it cannot be enabled. The generic `AnimeMetadataProvider` interface is kept for future documented services.

## Future candidates

See [PROVIDER_COMPATIBILITY.md](PROVIDER_COMPATIBILITY.md) for the candidate review (availability, terms, authentication, rate limits, fields, attribution, decision).

## Streaming providers: runtime extension sources

TeAmoRoll is a shell that hosts zero content. Anime playback comes from runtime sources the user adds, in three separate stacks:

1. **WebView sites** — pure WebView with an `https://` origin (for Widevine EME and fullscreen). The app itself fetches no page content; the WebView loads the user's site.
2. **Scraper sources** — `m3u8`/HLS extraction into Media3 ExoPlayer.
3. **API sources** — fetch a stream URL from a remote endpoint and hand it to the player.

Reading sources come from the Mihon-compatible extension runtime (loaded from extension repositories). Widevine is never decrypted; DRM playback uses WebView EME only. The `PlaybackProvider` model records name, official website, developer documentation, integration method, playback methods, region restrictions, offline download permission, audio/subtitle support and `isExperimental`. Experimental providers are off by default, receive no requests while disabled, and their errors are shown in Manage sources. Adding a runtime source requires:

1. A source the user adds at runtime (extension repository or a user-entered site/API). No source site name is hardcoded in app code.
2. HTTPS URLs where the stack requires it, accurate MIME/quality metadata, and no DRM circumvention (Widevine as-is only).
3. No content hosting, no CDN proxy, and no Cloudflare bypass.

## Experimental playback test streams (not anime)

Settings → Manage sources → **Experimental playback sources** lists legal public HLS/DASH test streams for testing the Media3 pipeline:

- Mux public test stream: `https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8` (HLS).
- Shaka Player demo asset: `https://storage.googleapis.com/shaka-demo-assets/angel-one/dash.mpd` (DASH).

Both URLs returned HTTP 200 on 2026-12-17 during the research pass. They are not anime content, are not metadata sources, and are never attached to anime search, Library entries or production provider lists. They are off by default and each can be enabled/disabled separately. The catalog lives in one file (`domain/playback/ExperimentalPlaybackCatalog.kt`) so it can be removed without changing the player.

Anime playback is delivered through runtime extension sources (WebView, scraper and API stacks), not through a compile-time source list. The app hosts no content and fetches no source pages on its own. Widevine is not decrypted; playback uses WebView EME. A repository license still does not grant rights to streams a project aggregates. See [GITHUB_PROVIDER_RESEARCH.md](GITHUB_PROVIDER_RESEARCH.md).

## Links shown in the app

Metadata `externalLinks` (Tenrai streaming links) are validated by `ExternalLinkValidator`: HTTPS only, dotted host, no whitespace, de-duplicated by URL. They appear as "Official providers" buttons on Details and the unavailable-player screen and open with `ACTION_VIEW` in the browser, never in an embedded WebView.
