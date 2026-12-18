plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.settings" }
dependencies {
    implementation(project(":domain:storage"))
    implementation(project(":core:diagnostics"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:catalog"))
    implementation(project(":domain:playback"))
    implementation(project(":domain:extension"))
    implementation(libs.coil)
    implementation(libs.androidx.lifecycle.runtime.ktx)
}
