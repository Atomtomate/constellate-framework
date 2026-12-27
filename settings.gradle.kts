rootProject.name = "constellate-framework"

include("importer", "examples:people", "examples:calendar")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
