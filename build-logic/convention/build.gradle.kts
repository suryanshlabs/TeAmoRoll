plugins {
    `kotlin-dsl`
}

group = "dev.teamoroll.buildlogic"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("teamoAndroidLibrary") {
            id = "teamo.android.library"
            implementationClass = "dev.teamoroll.buildlogic.TeAmoAndroidLibraryConventionPlugin"
        }
        register("teamoAndroidComposeLibrary") {
            id = "teamo.android.library.compose"
            implementationClass = "dev.teamoroll.buildlogic.TeAmoComposeLibraryConventionPlugin"
        }
        register("teamoAndroidFeature") {
            id = "teamo.android.feature"
            implementationClass = "dev.teamoroll.buildlogic.TeAmoAndroidFeatureConventionPlugin"
        }
        register("teamoAndroidApplication") {
            id = "teamo.android.application"
            implementationClass = "dev.teamoroll.buildlogic.TeAmoAndroidApplicationConventionPlugin"
        }
        register("teamoJvmLibrary") {
            id = "teamo.jvm.library"
            implementationClass = "dev.teamoroll.buildlogic.TeAmoJvmLibraryConventionPlugin"
        }
    }
}
