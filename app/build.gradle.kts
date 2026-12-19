plugins {
    id("teamo.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing is read from protected environment secrets only.
// Never commit a keystore or passwords. If any value is missing, the release
// APK is left unsigned instead of inventing an ephemeral identity.
val releaseKeystorePath = System.getenv("TEAMO_KEYSTORE_FILE")?.trim().orEmpty()
val releaseStorePassword = System.getenv("TEAMO_KEYSTORE_PASSWORD")?.trim().orEmpty()
val releaseKeyAlias = System.getenv("TEAMO_KEY_ALIAS")?.trim().orEmpty()
val releaseKeyPassword = System.getenv("TEAMO_KEY_PASSWORD")?.trim().orEmpty()
val releaseSigningReady = listOf(
    releaseKeystorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { it.isNotEmpty() }

// Only the store index (repo.json) is bundled as an asset. Extension source
// code never ships inside the app APK.
val syncRepoAsset by tasks.registering(Copy::class) {
    from(rootProject.file("extensions/repo.json"))
    into(layout.buildDirectory.dir("generated/repoAsset"))
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(syncRepoAsset)
}

android {
    namespace = "dev.teamoroll.android"
    defaultConfig {
        applicationId = "dev.teamoroll.android"
        versionCode = 8
        versionName = "2.1.0"
        vectorDrawables { useSupportLibrary = true }
    }
    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            // Always installable: use the release keystore from CI secrets when
            // present, otherwise sign with the debug key. Never ship unsigned.
            signingConfig = if (releaseSigningReady) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    buildFeatures { buildConfig = true }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/repoAsset"))
    lint {
        // Run lint separately so the release build stays within build memory limits.
        checkReleaseBuilds = false
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val bom = platform(libs.androidx.compose.bom)
    implementation(bom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.google.material)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(project(":core:common"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:navigation"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:media"))
    implementation(project(":core:downloads"))
    implementation(project(":core:storage"))

    implementation(project(":domain:catalog"))
    implementation(project(":domain:library"))
    implementation(project(":domain:playback"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:extension"))
    implementation(project(":domain:storage"))

    implementation(project(":data:catalog"))
    implementation(project(":data:library"))
    implementation(project(":data:playback"))
    implementation(project(":data:downloads"))
    implementation(project(":data:extension"))
    implementation(project(":data:storage"))

    implementation(project(":feature:home"))
    implementation(project(":feature:discover"))
    implementation(project(":feature:more"))
    implementation(project(":feature:web"))
    implementation(project(":feature:search"))
    implementation(project(":feature:details"))
    implementation(project(":feature:player"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:library"))
    implementation(project(":feature:settings"))

    testImplementation(libs.junit)
}
