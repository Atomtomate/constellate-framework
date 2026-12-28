plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.coroutines.core)
    // `api`: the apps talk over the connection they are handed.
    api(libs.jnats)

    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
