# Provider Compatibility Report

Checked on 2026-12-16. This is a review of anime metadata catalogues, not streaming sources. Only services with public, documented access that fits a local, account-free app are integrated.

| Provider | Official docs | Availability | Terms / restrictions | Auth | Rate limits | Fields | Pagination | Decision |
|---|---|---|---|---|---|---|---|---|
| **Tenrai** | https://api.tenrai.org/documentation | Public REST API v1, documented as beta; endpoints verified live | Public docs permit app use; no key needed; no Server Key embedded | None for public endpoints | 4 req/s, 120 req/min; 429 with `Retry-After` | Jikan v4 schema: titles, synonyms, images, synopsis, score, genres, studios, episodes, aired, relations, streaming links | Page + limit + `has_next_page` | **Integrated and enabled by default** (`data:catalog/TenraiProvider.kt`) |
| **Kitsu** | https://hummingbird-me.github.io/api-docs | Public JSON:API; endpoints verified live | Personal non-commercial use; API use subject to separate terms on request; no OAuth used | None for public reads | No published number; app spaces 1 req/s | Canonical titles, titles map, abbreviated titles, synopsis, average rating, subtype, status, episode count/length, start date, poster/cover, categories, media relations | Offset + limit (max 20), `links.next` | **Integrated, enabled by default, user-disableable**, with visible terms note |
| **AniList** | https://docs.anilist.co/ | GraphQL API reachable but not used | Current terms prohibit use in competing non-complementary anime list/tracker apps | OAuth for user data; public GraphQL otherwise | ~90 req/min documented historically | Rich GraphQL schema | Page/perPage | **Removed** from release; tracking feature conflicts with terms |
| **Jikan** | https://docs.api.jikan.moe/ | Public API discontinued 1 Oct 2026 | Not usable | None | n/a | n/a | n/a | **Disabled / retired**, shown as informational row only; no calls |
| **MyAnimeList official API v2** | https://myanimelist.net/apiconfig/references/api/v2 | Active, official | Requires registered app (client ID) and OAuth2 user authorisation; terms and API review apply | OAuth2 + client ID | Published limits | Official MAL data, lists, user updates | Offset/limit | **Not integrated**: needs accounts/OAuth and app registration; TeAmoRoll is account-free. Tenrai gives compatible MAL IDs without credentials. Revisit only with user accounts and approval. |
| **Shikimori** | https://shikimori.one/api/doc | Active public API | Terms require a descriptive User-Agent; user-rate features need OAuth; API is oriented to the Russian community | None for public reads; OAuth for user data | Documented per-endpoint limits | Titles, descriptions, scores, genres, studios, screenshots, similar titles | Page/limit | **Not integrated**: needs a separate terms review and mapping effort. It is a possible future candidate because public reads need no key. |
| **AniDB** | https://wiki.anidb.net/HTTP_API_Definition | Active UDP/HTTP API | Requires a registered client and API key; strict 1 request/2 s style throttling; data licence restricts redistribution | Client registration + API key | Strict, low | Titles, synonyms, genres, relations, ratings, episodes | Request/response packets | **Not integrated**: needs client registration and a key, which this app does not embed. |
| **TheTVDB** | https://thetvdb.com/api-information | Active | Requires API key and subscriber/personal terms; metadata licence restrictions; not anime-specific | API key | Published limits | Series, seasons, episodes, artwork | Page | **Not integrated**: key and licence requirements. |
| **TMDB** | https://developer.themoviedb.org/docs | Active | Requires API key; commercial use needs agreement; anime coverage is partial and image/attribution rules apply | API key | Published limits | Movies/TV, images, external IDs | Page | **Not integrated**: key requirement and weak anime-specific data. |
| **Anime News Network Encyclopedia** | https://www.animenewsnetwork.com/encyclopedia/ | No official public API | No documented public API; scraping is not allowed | n/a | n/a | n/a | n/a | **Rejected**: no official API. |

## Rules for future providers

1. Use only documented, official endpoints. Do not use unofficial mirrors or random GitHub JSON APIs.
2. Check terms for personal use, competing-app clauses, commercial restrictions, attribution, and caching rules before writing code.
3. Put metadata adapters only in `data:catalog` behind `AnimeMetadataProvider`, and register them in `CatalogModule`. Add a row to the compatibility table.
4. No private Server Keys or credentials in the APK. Prefer public reads; if OAuth is ever added, it needs a separate design and user consent.
5. Give each provider a `ProviderInfo` with attribution, note, terms URL, website URL, `available`, and `defaultEnabled`.
6. Respect its throttle and retries. Disabled providers must receive no requests.
7. Keep playback providers out of this registry.
