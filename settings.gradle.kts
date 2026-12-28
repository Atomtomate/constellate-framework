rootProject.name = "constellate-framework"

include("importer")
include("examples:connection")
include("examples:people", "examples:calendar")
include("examples:appointments", "examples:agenda")

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}
