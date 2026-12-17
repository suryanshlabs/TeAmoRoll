plugins {
    id("teamo.android.library")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android { namespace = "dev.teamoroll.android.data.extension" }
dependencies {
    implementation(project(":core:datastore"))
    implementation(project(":core:diagnostics"))
    implementation(project(":domain:extension"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.gson)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
