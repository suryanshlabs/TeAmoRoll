# Mihon upstream investigation (v1.3.0 extension work)

## Exact upstream version

- Repository: https://github.com/mihonapp/mihon
- Version tag: v0.21.3
- Commit: feadad5e1e2bf638be6e2ca317d11657b09d4596 ("Release v0.21.3", 2026-10-26)

Mihon is Apache-2.0 licensed. Its source is the only legal, real source of the
extension runtime.

## Components found in upstream (all under the checked-out tag)

| Component | Upstream path |
| --- | --- |
| Extension loader (meta-data checks, class loading, source instantiation) | `app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionLoader.kt` |
| Extension manager / store listing / updates | `app/src/main/java/eu/kanade/tachiyomi/extension/ExtensionManager.kt` |
| Installers (system package install, private install) | `app/src/main/java/eu/kanade/tachiyomi/extension/installer/Installer.kt`, `.../PackageInstallerInstaller.kt`, `.../ShizukuInstaller.kt` |
| Install receiver / service / activity | `app/src/main/java/eu/kanade/tachiyomi/extension/util/ExtensionInstallReceiver.kt`, `.../ExtensionInstallService.kt`, `.../ExtensionInstallActivity.kt` |
| Extension model (Extension, Loaded, Available, NotLoaded) | `domain/src/main/java/eu/kanade/tachiyomi/extension/model/Extension.kt` |
| Extension stores (repository index, signing keys) | `domain/src/main/java/mihon/domain/extension/model/ExtensionStore.kt`, `.../repository/ExtensionStoreRepository.kt` |
| Source API (Source, SourceFactory, models) | `source-api/src/main/kotlin/eu/kanade/tachiyomi/source/...` |
| Source manager / source registration | `domain/src/main/java/mihon/domain/source/...` (SourceManager, SourceProvider) |

## Real extension contract (from upstream `ExtensionLoader`)

An extension APK must carry application meta-data:

- `tachiyomix.name` - extension display name
- `tachiyomix.extensionLib` - extension lib version (only 1.4 and 1.6 are supported by this upstream)
- `tachiyomix.contentWarning` / `tachiyomi.extension.nsfw` - content warning
- `tachiyomi.extension.class` - `;`-separated source class names
- `tachiyomi.extension.factory` - optional package factory

Malformed packages (missing versionName, empty source class list, unsupported
lib version) are reported as `NotLoaded` with a named reason. Source classes
must implement `eu.kanade.tachiyomi.source.Source` or `SourceFactory`; a
`Source` is instantiated directly, a `SourceFactory` is asked for
`createSources()`.

Extensions are trusted only if their APK signature matches a signing key
of a configured extension store (repository index). Private extensions are
installed into the app's private directory; shared extensions are installed
with the system package manager.

## What was implemented in TeAmoRoll

- `domain:extension` module:
  - `ContentCategory` (MANGA, MANHWA, MANHUA, WEBTOON, COMICS, LIGHT_NOVEL).
  - `SourceEntry`, `ExtensionPackage` (with optional repository provenance,
    signing certificate hashes and SHA-256), `ExtensionRepository` domain models.
  - `PackageDeduplicator`: resolves package name + repository provenance +
    signing certificate identity + version code + integrity. Conflicting or
    untrusted variants are rejected instead of merged.
  - `InstallPlanner`: per-category/preview plans; safe deduplication; installed
    packages are skipped; packages in progress are skipped; failure, cancel and
    success release the in-progress entry so retries are safe.
  - `ExtensionPackageParser`: parses a real extension package from the
    upstream meta-data contract and rejects unsupported lib versions.
  - `SourceCategoryResolver`: uses declared categories or verified overrides
    only; unknown or ambiguous sources stay unclassified; never guesses from a
    source name.
  - `ExtensionCatalogRepository`: domain entry point for Manage Sources.
- `data:extension` module: persists repositories, installed packages and
  registered source entries in DataStore with an explicit JSON codec (safe
  missing/null/unknown-enum handling, corruption logging and backup of the raw
  unreadable value before replacement, serialized writes).
- Manage Sources now shows the six content categories, discovered extension
  sources, Install All preview with unique package count, individual install,
  progress/error state and an honest error because no real loader/installer is
  connected yet.

## Real upstream build investigation (2026-12-17)

- Upstream `mihonapp/mihon` tag `v0.21.3` (commit
  `feadad5e1e2bf638be6e2ca317d11657b09d4596`) was cloned and inspected.
- Upstream module `:source-api` uses Gradle `9.8.2`, Android Gradle Plugin
  `9.4.1`, Kotlin `2.4.21`, compile SDK `37.2`, and a `gradle/build-logic`
  included build. TeAmoRoll uses Gradle `8.9`, AGP `8.7.3`, Kotlin `2.0.21`,
  compile SDK `35`.
- First attempt: upstream `./gradlew :source-api:assembleDebug` with JDK 21
  was run at the same time as a TeAmoRoll build; the Gradle 9.8.2 daemon was
  killed during configuration (memory pressure in the 8 GB VM).
- Retry alone (after the TeAmoRoll build finished): `./gradlew :source-api:assembleDebug`
  with JDK 21 and `-Dorg.gradle.jvmargs=-Xmx3g` succeeded in 1m 40s. The real
  upstream `source-api` AAR was produced. So the source API itself can be built
  in this VM with Java 21 and Gradle 9.8.2; it does **not** configure with the
  TeAmoRoll Gradle 8.9 / AGP 8.7.3 / Kotlin 2.0.21 toolchain.
- Upgrading TeAmoRoll to AGP 9.4.1 / Kotlin 2.4.21 / Gradle 9.8.2 was not done:
  it is a broad project-wide toolchain migration and is not required for this
  stability task. The upstream AAR also depends on upstream `core:common` and
  Android runtime APIs, and the real loader (`ExtensionLoader`) needs an Android
  `PackageManager` and class loader at runtime.
- The VM has no Android device or emulator (no KVM), so a real APK could not be
  installed, loaded or run to register sources and show content.

## Test extension APK built against real upstream source-api (2026-12-17)

A minimal, Apache-2.0-compatible test extension was compiled in a temporary
clone of upstream `v0.21.3` (`/tmp/mihon/test-extension`, not part of the
TeAmoRoll repository):

- Package: `dev.teamoroll.testextension`, versionName `1.6.0`, versionCode `1`.
- Source class: `dev.teamoroll.testextension.TestSource` implements the real
  upstream `eu.kanade.tachiyomi.source.CatalogueSource` interface from
  `source-api` (`id = 9876543210001`, name `TeAmoRoll Test Source`, lang `en`).
- Manifest: `<uses-feature android:name="tachiyomi.extension" android:required="false"/>`
  and meta-data `tachiyomix.name = TeAmoRoll Test Extension`,
  `tachiyomix.extensionLib = 1.6`, `tachiyomi.extension.class = dev.teamoroll.testextension.TestSource`.
- Built with upstream Gradle 9.8.2 / JDK 21 / AGP 9.4.1:
  `BUILD SUCCESSFUL in 51s`; APK 969,828 bytes; SHA-256
  `fe868a2f7100e61b3d7342dacf14899fd6015798acf6ee482c2ec13828d95451`.
- `aapt2 dump badging/xmltree` verified the package, version, feature and all
  three meta-data entries. The APK is debug-signed; `apksigner verify` checked
  the signature.
- This proves the extension package format, metadata contract and a real
  source class compiled against real upstream `source-api` are compatible with
  the parser fields TeAmoRoll expects. It does **not** prove TeAmoRoll can load
  the APK at runtime: installation, trust against a store, class loading,
  source registration, categories, search, content listings and chapters were
  not run because no Android device/emulator exists in this environment.
- `ExtensionPackageParser` tests use fixture data and are **not** proof of
  Mihon runtime compatibility; the built APK is the strongest verified step.

## Not implemented (blockers)

- TeAmoRoll's own toolchain is unchanged (Gradle 8.9 / JDK 17 / AGP 8.7.3 /
  Kotlin 2.0.21). Native integration of the upstream `source-api` AAR and the
  real `ExtensionLoader` still needs either a toolchain migration or an explicit
  vendored/prebuilt integration decision.
- No real extension APK has been loaded on a device, no real source has been
  registered, and no content listing or reader is implemented.
- Extension installation from Manage Sources reports an honest error until a
  real loader/installer is connected.
- Device/emulator testing was not possible.
