package io.github.serabin1.tydl.domain

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * One-line persistence for [GuardState]. No Android, no JSON library, and reasons are
 * URL-encoded so any text survives.
 */
object GuardCodec {
    private const val VERSION = "v14"
    private const val NONE = "-"
    private const val SEPARATOR = "|"
    private const val PARTS = 25

    fun encode(state: GuardState): String {
        val session = state.session
        return listOf(
            VERSION,
            session?.let { URLEncoder.encode(it.reason, Charsets.UTF_8.name()) } ?: "",
            session?.startedAt?.toString() ?: NONE,
            session?.endsAt?.toString() ?: NONE,
            session?.requestedMinutes?.toString() ?: NONE,
            session?.extensionsUsed?.toString() ?: NONE,
            session?.lockIn?.toString() ?: "false",
            state.pausedUntil.toString(),
            state.completedSession?.let { URLEncoder.encode(it.reason, Charsets.UTF_8.name()) } ?: "",
            state.completedSession?.startedAt?.toString() ?: NONE,
            state.completedSession?.endsAt?.toString() ?: NONE,
            state.completedSession?.requestedMinutes?.toString() ?: NONE,
            state.completedSession?.extensionsUsed?.toString() ?: NONE,
            state.completedSession?.lockIn?.toString() ?: "false",
            state.selectedTask?.let { URLEncoder.encode(it.raw, Charsets.UTF_8.name()) } ?: "",
            state.selectedTask?.let { URLEncoder.encode(it.display, Charsets.UTF_8.name()) } ?: "",
            state.promptOnPauseEnd.toString(),
            session?.leisureRatePercent?.toString() ?: NONE,
            state.completedSession?.leisureRatePercent?.toString() ?: NONE,
            session?.pausedAt?.toString() ?: NONE,
            session?.pausedMs?.toString() ?: NONE,
            state.completedSession?.pausedAt?.toString() ?: NONE,
            state.completedSession?.pausedMs?.toString() ?: NONE,
            state.pauseReason.takeIf { it.isNotEmpty() }?.let { URLEncoder.encode(it, Charsets.UTF_8.name()) } ?: "",
            state.pauseStartedAt.takeIf { it != 0L }?.toString() ?: NONE,
        ).joinToString(SEPARATOR)
    }

    fun decode(raw: String?): GuardState {
        if (raw.isNullOrBlank()) return GuardState()
        val parts = raw.split(SEPARATOR)
        return try {
            if (parts[0] != VERSION || parts.size != PARTS) return GuardState()
            GuardState(
                session = decodeSession(parts, 1, 17, 19, 20),
                completedSession = decodeSession(parts, 8, 18, 21, 22),
                pausedUntil = parts[7].toLong(),
                selectedTask =
                    run {
                        val raw = parts[14].ifBlank { null }?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) }
                        val display = parts[15].ifBlank { null }?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) }
                        if (raw == null) null else PickedTask(raw = raw, display = display ?: raw)
                    },
                promptOnPauseEnd = parts[16].toBoolean(),
                pauseReason = parts[23].ifBlank { null }?.let { URLDecoder.decode(it, Charsets.UTF_8.name()) } ?: "",
                pauseStartedAt = parts[24].takeIf { it != NONE }?.toLongOrNull() ?: 0L,
            )
        } catch (e: Exception) {
            GuardState()
        }
    }

    fun encodeSleep(state: SleepTracker.State): String =
        listOf(
            state.screenOffAt?.toString() ?: NONE,
            state.lastSleepWakeDay ?: NONE,
        ).joinToString(SEPARATOR)

    fun decodeSleep(raw: String?): SleepTracker.State {
        if (raw.isNullOrBlank()) return SleepTracker.State()
        val parts = raw.split(SEPARATOR)
        return try {
            if (parts.size != 2) return SleepTracker.State()
            SleepTracker.State(
                screenOffAt = parts[0].takeIf { it != NONE }?.toLong(),
                lastSleepWakeDay = parts[1].takeIf { it != NONE },
            )
        } catch (e: Exception) {
            SleepTracker.State()
        }
    }

    private fun decodeSession(
        parts: List<String>,
        reasonIndex: Int,
        rateIndex: Int,
        pausedAtIndex: Int,
        pausedMsIndex: Int,
    ): Session? {
        val reason = parts[reasonIndex]
        if (reason.isEmpty()) return null
        return Session(
            reason = URLDecoder.decode(reason, Charsets.UTF_8.name()),
            startedAt = parts[reasonIndex + 1].toLong(),
            endsAt = parts[reasonIndex + 2].toLong(),
            requestedMinutes = parts[reasonIndex + 3].toInt(),
            extensionsUsed = parts[reasonIndex + 4].toInt(),
            lockIn = parts[reasonIndex + 5].toBoolean(),
            leisureRatePercent =
                parts
                    .getOrNull(rateIndex)
                    ?.takeIf { it != NONE }
                    ?.toIntOrNull()
                    ?: LeisureTime.DEFAULT_RATIO_PERCENT,
            pausedAt = parts.getOrNull(pausedAtIndex)?.takeIf { it != NONE }?.toLongOrNull(),
            pausedMs = parts.getOrNull(pausedMsIndex)?.takeIf { it != NONE }?.toLongOrNull() ?: 0L,
        )
    }
}
