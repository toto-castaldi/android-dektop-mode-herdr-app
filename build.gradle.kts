import io.github.totocastaldi.herdrdesktop.gradle.HardcodedTextCheck
import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}

val ktlintVersion = libs.versions.ktlint.cli.get()
val detektConfig = rootProject.file("config/detekt/detekt.yml")

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    extensions.configure<KtlintExtension> {
        version.set(ktlintVersion)
        android.set(true)
    }

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(detektConfig)
        source.setFrom("src/main/kotlin", "src/test/kotlin", "src/androidTest/kotlin")
    }

    // No user-facing text written in the code (REQ-NFR-005): checked before every build of the module.
    val hardcodedText = tasks.register<HardcodedTextCheck>("hardcodedTextCheck") {
        sources.from("src/main/kotlin")
        report.set(layout.buildDirectory.file("reports/hardcoded-text/ok"))
    }
    tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(hardcodedText) }
}
