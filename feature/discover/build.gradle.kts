plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.discover" }
dependencies {
    implementation(project(":domain:catalog"))
    implementation(project(":domain:playback"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:storage"))
}
