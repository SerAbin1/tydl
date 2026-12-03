package io.github.serabin1.tydl.domain

/**
 * Good-call recognition: a task session started inside a dead hour is a good call.
 */
object GoodCall {

    fun recognize(taskSession: Boolean, deadHours: Set<Int>, hour: Int): Boolean =
        taskSession && deadHours.contains(hour)
}
