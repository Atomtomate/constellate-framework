plugins {
    alias(libs.plugins.kotlin.jvm)
}

group = "constellate.framework"

kotlin {
    jvmToolchain(21)
}

dependencies {
    // `api`: an importer's `run` hands out a Flow.
    api(libs.coroutines.core)

    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
