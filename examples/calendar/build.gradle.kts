plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass = "examples.calendar.CalendarKt"
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(project(":examples:connection"))
    implementation(libs.serialization.json)
    implementation(libs.sqlite)

    // Only the tests know both apps.
    testImplementation(project(":examples:people"))
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
