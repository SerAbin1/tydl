package io.github.serabin1.tydl

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Enforces the functional-core / imperative-shell split mechanically: the domain package must
 * stay pure Kotlin/JDK so it remains unit-testable without Android and never depends on the
 * data, guard, ui, log or tile shells.
 */
class ArchitectureTest {
    @Test
    fun `domain imports only domain and the jdk`() {
        val mainSources = File(System.getProperty("tydl.mainSourceDir") ?: "src/main/java")
        val domainDir = File(mainSources, "io/github/serabin1/tydl/domain")
        assertTrue("Domain sources not found at ${domainDir.absolutePath}", domainDir.isDirectory)

        val files = domainDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("No domain sources found under ${domainDir.absolutePath}", files.isNotEmpty())

        val violations =
            files.flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    val trimmed = line.trim()
                    if (!trimmed.startsWith("import ")) return@mapIndexedNotNull null
                    val imported = trimmed.removePrefix("import ").substringBefore(" as ").trim()
                    if (isForbidden(imported)) {
                        "${file.relativeTo(mainSources)}:${index + 1}: $imported"
                    } else {
                        null
                    }
                }
            }

        if (violations.isNotEmpty()) {
            fail(
                "Domain must not import Android or outer layers (data/guard/ui/log/tile):\n" +
                    violations.joinToString("\n") { "  $it" },
            )
        }
    }

    private fun isForbidden(imported: String): Boolean {
        if (imported.startsWith("android.") || imported.startsWith("androidx.")) return true
        if (!imported.startsWith("io.github.serabin1.tydl")) return false
        return imported != "io.github.serabin1.tydl.domain" &&
            !imported.startsWith("io.github.serabin1.tydl.domain.")
    }
}
