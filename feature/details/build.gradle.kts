plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.details" }
dependencies {
    implementation(project(":domain:catalog"))
    implementation(project(":domain:library"))
    implementation(project(":domain:playback"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:storage"))
    implementation(project(":core:diagnostics"))
}
