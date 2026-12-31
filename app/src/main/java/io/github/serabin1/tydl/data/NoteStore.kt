package io.github.serabin1.tydl.data

import java.time.LocalDateTime

/** Today's-note read-modify-write operations the guard needs, isolated from Android SAF. */
interface NoteStore {
    fun addTask(text: String): Boolean

    fun setTaskReminder(
        taskText: String,
        reminder: LocalDateTime?,
    ): Boolean

    fun completeTask(taskText: String): Boolean

    fun appendReflection(note: String): Boolean

    fun appendSessionStarted(header: String): Boolean

    fun appendExtension(
        header: String,
        bullet: String,
    ): Boolean

    fun appendPause(
        header: String,
        bullet: String,
    ): Boolean

    fun appendSessionDone(
        startedHeader: String,
        endedHeader: String,
        doneBullet: String,
        rateMarker: String?,
    ): Boolean
}
