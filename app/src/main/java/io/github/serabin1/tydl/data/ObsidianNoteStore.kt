package io.github.serabin1.tydl.data

import java.time.LocalDateTime

/** [NoteStore] adapter over today's note in [ObsidianVault]. */
class ObsidianNoteStore(
    private val vault: ObsidianVault,
) : NoteStore {
    override fun addTask(text: String): Boolean = vault.addTask(text)

    override fun setTaskReminder(
        taskText: String,
        reminder: LocalDateTime?,
    ): Boolean = vault.setTaskReminder(taskText, reminder)

    override fun completeTask(taskText: String): Boolean = vault.completeTask(taskText)

    override fun appendReflection(note: String): Boolean = vault.appendReflection(note)

    override fun appendSessionStarted(header: String): Boolean = vault.appendSessionStarted(header)

    override fun appendExtension(
        header: String,
        bullet: String,
    ): Boolean = vault.appendExtension(header, bullet)

    override fun appendPause(
        header: String,
        bullet: String,
    ): Boolean = vault.appendPause(header, bullet)

    override fun appendSessionDone(
        startedHeader: String,
        endedHeader: String,
        doneBullet: String,
        rateMarker: String?,
    ): Boolean = vault.appendSessionDone(startedHeader, endedHeader, doneBullet, rateMarker)
}
