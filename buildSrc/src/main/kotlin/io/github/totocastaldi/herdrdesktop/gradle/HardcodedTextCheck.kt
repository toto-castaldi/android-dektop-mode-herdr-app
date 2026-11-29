package io.github.totocastaldi.herdrdesktop.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails if a Kotlin source writes a user-facing text directly (REQ-NFR-005): a string literal with letters
 * passed to Compose `Text`/`BasicText`, to a `text`, `label`, `placeholder`, `title`, `contentDescription` or
 * `message` argument, to `showSnackbar` or to `Toast.makeText`. Texts come from string resources; literals
 * without letters (symbols, templates of values such as `"$a · $b"`) are allowed.
 */
abstract class HardcodedTextCheck : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    /** Empty marker written on success, so the task is up to date while the sources do not change. */
    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val found = sources.asFileTree.matching { include("**/*.kt") }.files.sorted().flatMap { file ->
            hardcodedTexts(file.readText()).map { (line, literal) -> "${file.path}:$line: $literal" }
        }
        if (found.isNotEmpty()) {
            throw GradleException(
                "User-facing texts written in the code; move them to string resources (REQ-NFR-005):\n" +
                    found.joinToString("\n")
            )
        }
        report.get().asFile.apply { parentFile.mkdirs() }.writeText("")
    }

    companion object {
        private val CALL = Regex(
            """(?:\b(?:Text|BasicText|showSnackbar)\(\s*|\bmakeText\([^,()]+,\s*|""" +
                """\b(?:text|label|placeholder|title|contentDescription|message)\s*=\s*)("(?:[^"\\\n]|\\.)*")"""
        )
        private val TEMPLATE = Regex("""\$\{[^}]*}|\$\w+|\\.""")

        /** Line and literal of every user-facing text written in [source]. */
        fun hardcodedTexts(source: String): List<Pair<Int, String>> = CALL.findAll(source).mapNotNull { match ->
            val literal = match.groupValues[1]
            val text = TEMPLATE.replace(literal.removeSurrounding("\""), "")
            if (text.any(Char::isLetter)) {
                source.substring(0, match.groups[1]!!.range.first).count { it == '\n' } + 1 to literal
            } else {
                null
            }
        }.toList()
    }
}
