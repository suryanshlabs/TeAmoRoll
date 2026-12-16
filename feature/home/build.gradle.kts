plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.home" }
dependencies {
    implementation(project(":domain:catalog"))
    implementation(project(":domain:library"))
}
