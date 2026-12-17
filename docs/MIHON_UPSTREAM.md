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
  - `SourceEntry`, `ExtensionPackage`, `ExtensionRepository` domain models.
  - `PackageDeduplicator`: one entry per package name (highest version code wins).
  - `InstallPlanner`: per-category install plans; only packages that provide
    a source of that category are selected; installed packages are skipped;
    packages already being installed are skipped so one package is installed
    only once even when it provides sources in several categories.
  - `ExtensionPackageParser`: parses a real extension package from the
    upstream meta-data contract and rejects unsupported lib versions.
  - `SourceCategoryResolver`: maps known source ids to categories.
- `data:extension` module: persists repositories, installed packages and
  registered source entries in DataStore.

## Not implemented (blockers)

- The Mihon upstream source itself is not included in this repository, so a
  real extension APK cannot be compiled here yet. The upstream build needs
  Gradle 9.8.2 and Java 21 (it does not configure with the TeAmoRoll
  Gradle 8.9 / Java 17 toolchain).
- The test extension fixture has not been built, so no real compatible
  extension package has been loaded yet.
- Browsing source content and the Mihon-compatible reader have not been
  implemented; no source provides working content until a real compatible
  extension is loaded.
- The Compose UI for category/source management has not been wired to the
  new domain/data layer.
