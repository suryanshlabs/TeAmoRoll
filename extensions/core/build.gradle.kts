plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

base {
    archivesName.set("teamo-core-extension-1.0.0")
}

android {
    namespace = "dev.teamoroll.extension.core"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.teamoroll.extension.core"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "lib-1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // The extension APK is signed with the local debug key so it is a
            // valid, loadable APK without any secret in the repository.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
