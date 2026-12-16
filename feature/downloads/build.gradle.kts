plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.downloads" }
dependencies {
    implementation(project(":domain:downloads"))
    implementation(project(":domain:storage"))
    implementation(project(":domain:catalog"))
}
