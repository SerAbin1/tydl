package io.github.serabin1.tydl.guard

import io.github.serabin1.tydl.data.NoteStore
import io.github.serabin1.tydl.domain.obsidian.NoteMutations
import io.github.serabin1.tydl.domain.obsidian.ReflectionNotes
import java.time.LocalDateTime

/** In-memory [NoteStore] applying the production reflection mutations to a note string. */
internal class FakeNoteStore(
    var content: String,
) : NoteStore {
    val writes = mutableListOf<String>()

    private fun write(updated: String): Boolean {
        if (updated == content) return false
        content = updated
        writes += updated
        return true
    }

    override fun addTask(text: String): Boolean = write(NoteMutations.withTaskAdded(content, text))

    override fun setTaskReminder(
        taskText: String,
        reminder: LocalDateTime?,
    ): Boolean = write(NoteMutations.withTaskReminder(content, taskText, reminder))

    override fun completeTask(taskText: String): Boolean = write(NoteMutations.withTaskChecked(content, taskText))

    override fun appendReflection(note: String): Boolean = write(ReflectionNotes.withReflection(content, note))

    override fun appendSessionStarted(header: String): Boolean = write(ReflectionNotes.withSessionStarted(content, header))

    override fun appendExtension(
        header: String,
        bullet: String,
    ): Boolean = write(ReflectionNotes.withExtension(content, header, bullet))

    override fun appendPause(
        header: String,
        bullet: String,
    ): Boolean = write(ReflectionNotes.withPause(content, header, bullet))

    override fun appendSessionDone(
        startedHeader: String,
        endedHeader: String,
        doneBullet: String,
        rateMarker: String?,
    ): Boolean = write(ReflectionNotes.withSessionDone(content, startedHeader, endedHeader, doneBullet, rateMarker))
}
