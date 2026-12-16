plugins {
    id("teamo.android.library")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android { namespace = "dev.teamoroll.android.core.storage" }
dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(libs.androidx.documentfile)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}
