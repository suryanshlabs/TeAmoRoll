plugins {
    id("teamo.android.library")
}

android { namespace = "dev.teamoroll.android.core.diagnostics" }

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}
