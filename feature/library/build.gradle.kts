plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.library" }
dependencies {
    implementation(project(":domain:library"))
}
