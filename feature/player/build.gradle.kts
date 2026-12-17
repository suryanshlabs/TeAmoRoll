plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.player" }
dependencies {
    implementation(project(":domain:catalog"))
    implementation(project(":domain:library"))
    implementation(project(":domain:playback"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:storage"))
    implementation(project(":core:media"))
    implementation(project(":core:diagnostics"))
    implementation(libs.media3.ui)
    implementation(libs.media3.common)
    implementation(libs.media3.exoplayer)
    implementation(libs.androidx.lifecycle.runtime.ktx)
}
