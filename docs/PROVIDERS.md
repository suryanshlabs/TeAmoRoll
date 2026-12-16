# Metadata and Streaming Providers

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

## AniList (disabled and removed)

AniList GraphQL is not registered. Its current terms prohibit use in competing non-complementary anime list/tracker applications, and TeAmoRoll includes watchlist and tracking features. The DTOs, Retrofit/GraphQL API, provider, tests, and dependency wiring were removed. Do not re-add it unless written permission for this app is obtained.

## Jikan (disabled, retired)

The public Jikan API was discontinued on **1 October 2026** (Jikan issue #613). TeAmoRoll makes no calls to Jikan. `CatalogRepositoryImpl.providers()` lists Jikan only as an unavailable informational row in Manage libraries; it cannot be enabled. The generic `AnimeMetadataProvider` interface is kept for future documented services.

## Future candidates

See [PROVIDER_COMPATIBILITY.md](PROVIDER_COMPATIBILITY.md) for the candidate review (availability, terms, authentication, rate limits, fields, attribution, decision).

## Streaming providers: none bundled

`PlaybackModule` provides an empty `AuthorizedPlaybackProviderRegistry`. TeAmoRoll ships **no** in-app streaming provider. The empty registry is not an online streaming integration. The `PlaybackProvider` model records name, official website, developer documentation, integration method, playback methods, region restrictions, offline download permission, and audio/subtitle support. Adding a provider requires:

1. A documented, authorised source whose terms permit the intended in-app playback (and offline downloads if Type B is used).
2. An implementation registered in `AuthorizedPlaybackProviderRegistry` only.
3. HTTPS URLs, accurate MIME/quality metadata, and no DRM circumvention (DRM-protected sources are filtered out).
4. No scraping, no arbitrary stream aggregation, no restricted download extraction.

## Links shown in the app

Metadata `externalLinks` (Tenrai streaming links) are validated by `ExternalLinkValidator`: HTTPS only, dotted host, no whitespace, de-duplicated by URL. They appear as "Official providers" buttons on Details and the unavailable-player screen and open with `ACTION_VIEW` in the browser, never in an embedded WebView.
