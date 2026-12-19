plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.more" }
dependencies {
    implementation(project(":domain:catalog"))
    implementation(project(":domain:extension"))
    implementation(project(":domain:playback"))
    implementation(project(":domain:storage"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:network"))
    implementation(libs.okhttp)
    implementation(libs.androidx.lifecycle.runtime.compose)
}
