plugins {
    id("teamo.android.library")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android { namespace = "dev.teamoroll.android.data.downloads" }
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:common"))
    implementation(project(":core:diagnostics"))
    implementation(project(":core:storage"))
    implementation(project(":core:downloads"))
    implementation(project(":core:network"))
    implementation(project(":domain:downloads"))
    implementation(project(":domain:storage"))
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.androidx.documentfile)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.datasource)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.kotlinx.coroutines.test)
}
