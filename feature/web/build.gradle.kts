plugins { id("teamo.android.feature") }
android { namespace = "dev.teamoroll.android.feature.web" }
dependencies {
    implementation(project(":domain:storage"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:network"))
    implementation(libs.androidx.lifecycle.runtime.compose)
}
