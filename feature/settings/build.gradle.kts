plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.settings" }
dependencies {
    implementation(project(":domain:storage"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:catalog"))
    implementation(libs.coil)
    implementation(libs.androidx.lifecycle.runtime.ktx)
}
