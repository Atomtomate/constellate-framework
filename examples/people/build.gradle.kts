plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "examples.people.PeopleKt"
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

dependencies {
    // `api`: the store hands out a StateFlow.
    api(libs.coroutines.core)
    implementation(project(":examples:connection"))
    implementation(libs.serialization.json)
    implementation(libs.sqlite)
}
