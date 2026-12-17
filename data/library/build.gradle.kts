plugins {
    id("teamo.android.library")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android { namespace = "dev.teamoroll.android.data.library" }
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:common"))
    implementation(project(":core:diagnostics"))
    implementation(project(":domain:library"))
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}
