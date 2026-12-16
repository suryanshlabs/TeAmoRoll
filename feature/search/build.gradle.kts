plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.search" }
dependencies {
    implementation(project(":domain:catalog"))
}
