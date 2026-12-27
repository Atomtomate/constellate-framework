import dev.detekt.gradle.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.jlleitschuh.gradle.ktlint.KtlintExtension

// Named once here, so that the modules share one copy of the Kotlin plugin.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
}

val ktlintVersion = libs.versions.ktlint.get()

// The checks of the agents' `coding/kotlin.md`, for every module.
subprojects {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        apply(plugin = "dev.detekt")
        apply(plugin = "org.jlleitschuh.gradle.ktlint")

        configure<DetektExtension> {
            buildUponDefaultConfig = true
            config.setFrom(rootProject.file("detekt.yml"))
        }
        configure<KtlintExtension> { version = ktlintVersion }

        tasks.withType<KotlinCompile>().configureEach {
            compilerOptions.allWarningsAsErrors = true
        }
        // These two know the types; plain `detekt`, which `check` runs by itself, does not.
        tasks.named("check") { dependsOn("detektMain", "detektTest") }
    }
}
