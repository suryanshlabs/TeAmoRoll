# Repository Rules for Contributors and Automation

These rules are binding for every change in the TeAmoRoll repository.

1. **Brand**: The product name is **TeAmoRoll** everywhere (code, UI, docs, APK label, package `dev.teamoroll.android`).
2. **No piracy**: Never scrape streaming sites, embed unofficial streams, or bypass DRM or paywalls. In-app playback uses only authorised providers with a documented integration agreement, local user-selected files, or the user's own exported downloads.
3. **No fake URLs**: Never hard-code placeholder, guessed, or invented stream/API URLs. Every endpoint in the codebase must be real and reachable, or absent.
4. **No backend**: The app is local-first. There is no TeAmoRoll server, account system, sync, or telemetry.
5. **No ads, analytics, or accounts**: Do not add advertising SDKs, analytics, crash reporting, or login flows.
6. **Metadata sources**: Tenrai (`https://api.tenrai.org/v1`) and Kitsu (`https://kitsu.io/api/edge`, public read-only GETs) are the enabled metadata providers. AniList GraphQL is not registered: its terms prohibit use in competing anime list/tracker apps. The public Jikan API is discontinued (issue #613, 1 October 2026) and must stay disabled; it appears only as an informational "not available" row. Metadata providers must stay separate from the authorised playback provider registry.
7. **Manual downloads only**: A download starts only after an explicit user confirmation dialog. Streaming playback must never trigger a download automatically.
8. **Defaults**: Data Saver is OFF by default. Wi-Fi-only downloads is ON by default. Connections per download is 2 by default (allowed 2/4/8/16/32). Simultaneous episode downloads is 1 by default (allowed 1/2/3).
9. **Storage permissions**: Request no legacy storage permissions (`READ/WRITE_EXTERNAL_STORAGE`, `MANAGE_EXTERNAL_STORAGE`). Use the Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`, `ACTION_OPEN_DOCUMENT`) and app-private storage only.
10. **Downloads folder layout**: Exported files live under `TeAmoRoll/<Anime>/Season NN/Episode NN.ext` (or `TeAmoRoll/<Anime>/Movie.ext` for movies) inside the user-selected document tree.
11. **Secrets and signing**: Never invent, generate, or commit signing keys, keystores, passwords, or API tokens. Release signing reads only `TEAMO_KEYSTORE_FILE`, `TEAMO_KEYSTORE_PASSWORD`, `TEAMO_KEY_ALIAS`, and `TEAMO_KEY_PASSWORD` from the environment. If they are absent, the release APK is unsigned and labelled as such.
12. **No automatic publishing**: Do not push tags, publish releases, upload APKs to stores, or push to remotes unless the user asks explicitly.
13. **Clean Architecture**: `feature -> domain <- data -> core`. Domain modules are pure JVM Kotlin with no Android imports. UI never talks to data sources directly; ViewModels use domain repositories.
14. **Tests**: Pure logic must have JVM unit tests (file naming, identity resolution, catalogue merge, playback planning, download rules and range downloads, routing). Run tests before handing off changes.
15. **Honest reporting**: State what was built and verified, and what was not verified on a device/emulator. Do not claim runtime behaviour that was not observed.
16. **Offline degraded state**: Missing network, missing provider, missing metadata, or absent download folder must produce a clear, non-crashing state with retry where sensible.
17. **Respect the user's device**: No hidden background work. Foreground download service only for user-confirmed downloads; notifications only for active downloads.
