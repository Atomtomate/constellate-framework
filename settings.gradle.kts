// The framework: one build, one module per part, so that an app takes in only what it uses.
rootProject.name = "constellate-framework"

include("importer")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
