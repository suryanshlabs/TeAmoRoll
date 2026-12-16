plugins { id("teamo.jvm.library") }
dependencies {
    implementation(project(":core:model"))
    implementation(libs.kotlinx.coroutines.core)
}
