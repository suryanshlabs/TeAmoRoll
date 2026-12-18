# Repository Rules for Contributors and Automation

These rules are binding for every change in the TeAmoRoll repository.

**BRAND**: The product name is **TeAmoRoll** everywhere (code, UI, docs, APK label, package `dev.teamoroll.android`).

**NO PII**: Never store or transmit personally identifiable information. No analytics, crash reporting beyond sanitized stacks, or login flows.

**NO BACKEND**: The app is local-first. No TeAmoRoll server, no account system, no sync, no telemetry.

---

## PHASE 1 — CRASH (sabse pehle, feature se pehle)

1. **APP_CRASH**: Reproduce `java.lang.IllegalArgumentException` on real device from logs at timestamps 14:38:34.742 and 14:38:48.873. Prime cause must be identified and fixed. Root cause: `discover/category/{category}` route not registered in NavHost. Fix: register all category routes (`watch`, `read`, `manga`, `manhwa`, `manhua`, `webtoon`, `comics`, `light-novel`, `web`, `live-tv`) as composable destinations under the DISCOVER NavHost.

2. **Navigation guard**: Every tile in DiscoverScreen must have a matching route in the navigation graph. String literal routes and route constants (`TeAmoDestinations.DISCOVER_CATEGORY_ROUTE`) must be synchronized — no hardcoded route strings in UI code.

3. **Chips layout**: Error & Logs screen chips must use `Row` with `Arrangement.SpaceBetween` (not `LazyRow`/`FlowRow`). All 7 chips (All + 6 categories) must fit in one horizontal row without truncation or wrap cutoff.

4. **Global crash handler**: Add validation at every entry point: null/empty id, bad Intent extra, bad class name. Sanitized stack trace for every `IllegalArgumentException` in the crash logger.

5. **Debug APK verification**: Build with `./gradlew :app:assembleDebug`. Install on device. Tap Discover tiles 5 times — Error & Logs must not show a new crash. Copy report must contain sanitized stack trace.

6. **Phase 1 complete**: Cold start passes, 10 launch crash-free, every tile's route exists in the navigation graph, chips layout verified, crash handler validated.

---

## PHASE 2 — EXTENSION ENGINE (asli runtime, POJO nahi)

5. **Mihon-compatible runtime**: SourceFactory, HttpSource, ParsedHttpSource, CatalogueSource, PagedSource base classes. ChildFirstPathClassLoader se load, versionName `"lib-"` check, signature trust. Shared (`shared/exts`) + private (`exts/`) dirs. Dedupe by pkg, higher versionCode wins. Untrusted extension loads as UNTRUSTED + badge, never crashes the app.

6. **ExtensionStore data class + repository**: `indexUrl`, `name`, `badgeLabel`, `signingKey`, `isLegacy`. Fetcher decides from first byte: `"["` = legacy JSON array, `"{"` = JSON object, protobuf. repo.json me `indexV2` mile to wo fetch karo. Store URL badle to delete-then-insert ek hi transaction me.

7. **Format detection**: Pehle gunzip, PHIR sniff — pehla byte `[` = legacy JSON array, `{` = JSON object, warna protobuf (`index.pb`). repo.json me `indexV2` ho to wo fetch. indexUrl badle to purani row delete + nayi insert ek hi transaction me.

8. **Core extension seeding**: repo.json jisme `extensionList` ke har entry me `pkg`, `apk`, `version`, `category`. Ye Settings → Extensions me startup pe seed ho.

9. **Store browser default sirf list — auto-install nahi**: Install tap pe. Auto-update-on-peak OFF.

---

## PHASE 3 — CATEGORY SEPARATION (naya UI)

10. **Bottom nav / library tabs**: Anime (Web), Anime (Scraper), Anime (API), Manga, Manhwa, Manhwa 18+, Light Novel. Har section ka apna source list aur grid.

11. **Extension Browser me categories alag**: User LN pe click kare to sirf LN extensions dikhein. Section-to-store mapping store metadata se aaye, app code me hardcoded list nahi.

12. **Settings structure**: Appearance → Library & Backup → Extensions → Sources → Playback → Ad blocking → Diagnostics.

---

## PHASE 4 — ANIME PLAYBACK (teen alag stack)

13. **Web**: pure WebView, zero scraping. `https://` origin (Widevine EME + fullscreen ke liye must). `onShowCustomView` / `onHideCustomView`. Rotation pe survive.

14. **Scraper**: m3u8 / HLS extract → Media3 ExoPlayer. Ek extractor fail ho to playback session na mare.

15. **API**: GitHub/DB se URL fetch, seedha player.

16. **Player me quality select, subtitle track, stream URL copy**.

---

## PHASE 5 — WEBVIEW ADBLOCK

17. **Network-level block**: `shouldInterceptRequest` se + cosmetic filter list.

18. **Ad blocker notice dismisser**: Injected JS se, `onPageFinished` pe dobara inject (SPA navigation pe bhi). White page pe graceful fallback, site tode nahi.

---

## PHASE 6 — DATA LAYER

19. **Mihon/Tachiyomi backup import**: AUR export (`.tachibk` compatible), plus Aniyomi format. Round-trip test.

20. **AniList + MAL OAuth2 PKCE** (Tenrai/Kitsu ke alawa), read-only scrobble.

21. **Library GitHub mirror sync** (backup-style) — so sources/metadata user ke liye portable rahin.

---

## PHASE 7 — QUALITY GATE

22. **Har merge pe report**: cold start pass, 10 launch crash-free, category tabs, install → browse → read → uninstall, backup round-trip, app code me koi source naam nahi, har tile ka route graph me exist karta hai.

23. **Har phase ke baad git tag** (v2.0-p1, p2 …) — sirf green pe. Release workflow tab hi dispatch karo jab build green ho.

24. **Report har claim ke saath**: "kaunsi command → kya output".

---

**Hard NOs**: No backend, no CDN proxy, no content hosting. No compile-time source list. No file-type hacks into another app's APK. No DRM decryption (Widevine as-is only).

**Settings restructure**: Appearance → Library & Backup → Extensions → Sources → Playback → Ad blocking → Diagnostics.

---

**Design guarantee** (fundamental): No in-app anime streaming source is bundled / does not scrape / does not bypass DRM. Sources arrive at runtime from user-editable repo URLs only. Widevine decrypt nahi hota; playback use WebView EME. No CDN proxy, no Cloudflare bypass, no content hosting.