plugins { id("teamo.android.library.compose") }
android { namespace = "dev.teamoroll.android.core.designsystem" }
dependencies {
    implementation(project(":core:model"))
    implementation(libs.coil.compose)
    implementation(libs.androidx.core.ktx)
}
