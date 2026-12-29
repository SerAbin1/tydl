package io.github.serabin1.tydl.domain.obsidian

import java.io.IOException
import java.time.LocalDateTime

/**
 * Shared in-memory [DailyNoteVault] for the rollover and reconciliation tests.
 *
 * Read contract mirrors `ObsidianVault.readNote`: a name in [unreadable]
 * either returns null (the default — like a missing/unopenable SAF stream)
 * or throws when [unreadableThrows] is set (reconciliation treats a thrown
 * read as fatal, rollover treats null as fatal; both paths are exercised via
 * the knob). [dropNextWrite] simulates a write that reports success but
 * stores nothing, which the rollover verify step must catch.
 */
internal class FakeDailyNoteVault(
    var configured: Boolean = true,
    var format: String = "DD-MM-YYYY",
    val files: LinkedHashMap<String, String> = linkedMapOf(),
    var template: String? = null,
    var todayName: String? = "24-11-2026.md",
    var failCreate: Boolean = false,
    val unreadable: Set<String> = emptySet(),
    var unreadableThrows: Boolean = false,
    val unwritable: MutableSet<String> = mutableSetOf(),
    var dropNextWrite: String? = null,
) : DailyNoteVault {
    /** Alias kept for tests written against the older fakes' `notes` name. */
    val notes: LinkedHashMap<String, String> get() = files

    var createAttempts = 0
    val writes = mutableListOf<String>()
    val reads = mutableListOf<String>()
    val writtenNotes = mutableListOf<Pair<String, String>>()
    val createdTemplates = mutableListOf<String>()

    /** Runs before a write stores its content, so a test can hold the write mid-flight. */
    var beforeWriteStore: ((name: String, content: String) -> Unit)? = null

    /** Mirrors `openOutputStream("wt")`: clear the note before the new content lands. */
    var truncateBeforeWrite: Boolean = false

    override fun isConfigured(): Boolean = configured

    override fun noteNameFor(now: LocalDateTime): String =
        todayName ?: throw UnsupportedOperationException("not needed in reconciliation tests")

    override fun createFromTemplate(name: String): Boolean {
        createAttempts++
        createdTemplates.add(name)
        if (failCreate || template == null) return false
        if (!files.containsKey(name)) files[name] = template!!
        return true
    }

    override fun readNote(name: String): String? {
        reads += name
        if (name in unreadable) {
            if (unreadableThrows) throw IOException("simulated unreadable: $name")
            return null
        }
        return files[name]
    }

    override fun writeNote(
        name: String,
        content: String,
    ): Boolean {
        if (name in unwritable) return false
        writes += name
        writtenNotes += name to content
        if (dropNextWrite == name) {
            dropNextWrite = null
            return true
        }
        if (truncateBeforeWrite) files[name] = ""
        beforeWriteStore?.invoke(name, content)
        files[name] = content
        return true
    }

    override fun deleteNote(name: String): Boolean = files.remove(name) != null

    override fun listNoteNames(): List<String> = files.keys.toList()

    override fun filenameFormat(): String = format
}
