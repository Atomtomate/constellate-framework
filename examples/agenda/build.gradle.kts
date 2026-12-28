plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(project(":examples:connection"))
    implementation(libs.serialization.json)
    implementation(libs.sqlite)

    // Only the tests know both apps.
    testImplementation(project(":examples:appointments"))
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
