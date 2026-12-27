plugins {
    alias(libs.plugins.kotlin.jvm)
}

group = "constellate.framework"

kotlin {
    jvmToolchain(21)
}

dependencies {
    // `api`: an importer's `import` hands out a Flow.
    api(libs.coroutines.core)
}
