# Repository Rules for Contributors and Automation

These rules are binding for every change in the TeAmoRoll repository.

**BRAND**: The product name is **TeAmoRoll** everywhere (code, UI, docs, APK label, package `dev.teamoroll.android`).

**NO PII**: Never store or transmit personally identifiable information. No analytics, crash reporting beyond sanitized stacks, or login flows.

**NO BACKEND**: The app is local-first. No TeAmoRoll server, no account system, no sync, no telemetry.

---

## PHASE 1 — CRASH (sabse pehle, feature se pehle)

1. **APP_CRASH**: Reproduce `java.lang.IllegalArgumentException` on a real device from the logs at 14:38:34.742 and 14:38:48.873. Root cause was: the `discover/category/{category}` route was not registered in the NavHost. Fix: register every category route (`watch`, `read`, `manga`, `manhwa`, `manhua`, `webtoon`, `comics`, `light-novel`, `web`, `live-tv`) as a composable destination under the DISCOVER NavHost.

2. **Navigation guard**: Every tile in DiscoverScreen must have a matching route in the navigation graph. Routes must come from one source of truth (`TeAmoDestinations` constants) and the graph must be built from those same constants. No hardcoded route strings in UI code. Add a test that asserts every Discover tile route exists in the graph.

3. **Chips layout**: Error & Logs screen chips must use `FlowRow` (wrapping) or `LazyRow` (scrolling) — never a non-scrollable `Row`. All 7 chips (All + 6 categories) reachable, nothing clipped.

4. **Global crash handler**: Validate at every entry point: null/empty id, bad Intent extra, bad class name. Sanitized stack trace for every `IllegalArgumentException`.

5. **Debug APK verification**: `./gradlew :app:assembleDebug` must be green. Install on device. Tap the Discover tiles 5 times — no new crash in Error & Logs.

6. **Phase 1 complete only when**: cold start passes, 10 launches crash-free, every tile route exists in the graph, chips layout verified, crash handler validated.

---

## PHASE 2 — EXTENSION ENGINE (asli runtime, POJO nahi)

7. **Mihon-compatible runtime**: Implement the reading-side API surface — `SourceFactory`, `HttpSource`, `ParsedHttpSource`, `CatalogueSource`, `PagedSource`. Load APKs through `ChildFirstPathClassLoader`. Check the `versionName` `"lib-"` prefix and compare `libVersion`. Shared (`shared/exts`) and private (`exts/`) extension dirs. Dedupe by package, higher `versionCode` wins. An untrusted extension still loads, shows status `UNTRUSTED` + badge, and never crashes the app.

8. **ExtensionStore data class + repository**: `indexUrl`, `name`, `badgeLabel`, `signingKey`, `isLegacy`. The store keeps fetch, upsert and remove operations. Changing a store's URL means delete-then-insert in one transaction.

9. **Format detection**: Gunzip first, then sniff. First byte `[` = legacy JSON array, `{` = JSON object, otherwise protobuf (`index.pb`). Gzip is detected by the magic bytes `0x1F 0x8B`, never by the first byte of the compressed stream. If `repo.json` has `indexV2`, fetch that. Failures log to Diagnostics — never silently return an empty list.

10. **Core extension seeding**: a `repo.json` whose `extensionList` entries each carry `pkg`, `apk`, `version`, `category`. Seeded on startup into Settings → Extensions.

11. **Store browser defaults to a list — no auto-install**: install happens on tap. Auto-update-on-peak OFF.

---

## PHASE 3 — CATEGORY SEPARATION (naya UI)

12. **Bottom nav / library tabs**: Anime (Web), Anime (Scraper), Anime (API), Manga, Manhwa, Manhwa 18+, Light Novel. Each section has its own source list and grid.

13. **Extension Browser categories separate**: tapping LN shows only LN extensions. Section-to-store mapping comes from store metadata — not a hardcoded list in app code.

14. **Settings structure**: Appearance → Library & Backup → Extensions → Sources → Playback → Ad blocking → Diagnostics.

---

## PHASE 4 — ANIME PLAYBACK (three separate stacks)

15. **Web**: pure WebView, zero scraping. Load from an `https://` origin (required for Widevine EME and fullscreen). Handle `onShowCustomView` / `onHideCustomView`. Survive rotation.

16. **Scraper**: extract m3u8 / HLS → Media3 ExoPlayer. If one extractor fails, the playback session must not die.

17. **API**: fetch the stream URL from GitHub / the database, hand it straight to the player.

18. **Player**: quality select, subtitle track, copy stream URL.

---

## PHASE 5 — WEBVIEW ADBLOCK

19. **Network-level block**: via `shouldInterceptRequest` plus a cosmetic filter list.

20. **"Using an ad blocker" notice dismisser**: injected JS, re-injected on `onPageFinished` (including SPA navigation). Graceful fallback on a white page; never break the site.

---

## PHASE 6 — DATA LAYER

21. **Mihon/Tachiyomi backup import and export** (`.tachibk` compatible), plus the Aniyomi format. Round-trip test.

22. **AniList + MAL OAuth2 PKCE** (besides Tenrai/Kitsu), read-only scrobble.

23. **Library GitHub mirror sync** (backup-style) so sources and metadata stay portable for the user.

---

## PHASE 7 — QUALITY GATE

24. **Report on every merge**: cold start pass, 10 launches crash-free, category tabs separate, extension install → browse → read → uninstall, backup round-trip, no source site name in app code, every Discover tile's route exists in the graph.

25. **Git tag after every phase** (v2.0-p1, p2 …) — only on green. Dispatch the release workflow only when the build is green.

26. **Every claim comes with evidence**: "which command → what output". No "done" without the output.

---

**Hard NOs**: No backend, no CDN proxy, no content hosting. No compile-time source list. No file-type hacks into another app's APK. No DRM decryption (Widevine stays as-is; playback runs through WebView EME).

---

**Design guarantee** (fundamental): The app does not scrape by itself — sources arrive at runtime through extensions. The app hosts zero content. Widevine is not decrypted; playback runs through WebView EME from an `https://` origin. All sources arrive at runtime from user-editable repo URLs. No CDN proxy, no Cloudflare bypass.
