# Build

## Requirements

- JDK 17
- Android SDK: compileSdk/targetSdk 35, build-tools 35.0.0
- Gradle 8.9 (wrapper files are not committed in this workspace; install Gradle 8.9 or generate the wrapper with `gradle wrapper --gradle-version 8.9`)

## Toolchain versions

AGP 8.7.3, Kotlin 2.0.21, KSP 2.0.21-1.0.28, Hilt 2.52, Compose BOM 2024.12.01, Media3 1.5.1, Room 2.6.1, Retrofit 2.11.0, OkHttp 4.12.0, Coil 2.7.0, Navigation Compose 2.8.5, DataStore 1.1.1, Material 1.12.0. minSdk 26.

## Commands

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug          # debug APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew test                        # JVM unit tests for all modules
./gradlew :app:assembleRelease        # release APK
```

`gradle.properties` sets the Gradle daemon to a 2 GB heap with a 512 MB Metaspace limit, disables parallel execution, uses one worker, and sets `kotlin.daemon.jvmargs=-Xmx1g`. `checkReleaseBuilds = false` in `app/build.gradle.kts` skips lint during release assembly; run lint separately.

## Release signing

Release signing is read only from environment secrets. The required values are:

- `TEAMO_KEYSTORE_FILE`
- `TEAMO_KEYSTORE_PASSWORD`
- `TEAMO_KEY_ALIAS`
- `TEAMO_KEY_PASSWORD`

The keystore file must be outside the repository. Never commit the keystore, passwords, or keys. If any value is missing, the release build is unsigned (`app-release-unsigned.apk`). With all four values set, the release output is `app-release.apk`.

## R8 and resource shrinking

Release minification is enabled: `isMinifyEnabled = true` and `isShrinkResources = true` in `app/build.gradle.kts`. `app/proguard-rules.pro` keeps the Gson/retrofit DTO classes, `TypeToken` subclasses, OkHttp/Retrofit platform warnings, and Room enums.

In this build environment, the R8 task completed when run as:

```bash
gradle :app:minifyReleaseWithR8 --no-daemon --max-workers=1 --console=plain
```

That invocation completed in about 3 minutes. The R8 mapping is written to `app/build/outputs/mapping/release/mapping.txt`. A full `assembleRelease` also completed after that task.

## Release outputs

- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release-unsigned.apk` (or `app-release.apk` when signing secrets are set)
- R8 mapping: `app/build/outputs/mapping/release/mapping.txt`
