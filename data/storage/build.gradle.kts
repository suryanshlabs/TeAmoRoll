plugins {
    id("teamo.android.library")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}
android { namespace = "dev.teamoroll.android.data.storage" }
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:datastore"))
    implementation(project(":core:storage"))
    implementation(project(":core:common"))
    implementation(project(":domain:storage"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
}
