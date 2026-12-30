plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // `api`: the store hands out a StateFlow.
    api(libs.coroutines.core)
    implementation(project(":examples:connection"))
    implementation(libs.serialization.json)
    implementation(libs.sqlite)
}
