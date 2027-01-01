package io.github.serabin1.tydl.domain

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * One-line persistence for [GuardState]. No Android, no JSON library, and reasons are
 * URL-encoded so any text survives.
 */
object GuardCodec {
    private const val VERSION = "v15"
    private const val NONE = "-"
    private const val SEPARATOR = "|"
    private const val PARTS = 25

    private fun encodeText(raw: String?): String = raw?.let { URLEncoder.encode(it, Charsets.UTF_8.name()) } ?: ""

    private fun encodeOptional(
        value: Any?,
        fallback: String = NONE,
    ): String = value?.toString() ?: fallback

    private fun encodeSessionCore(session: Session?): List<String> =
        listOf(
            encodeText(session?.reason),
            encodeOptional(session?.startedAt),
            encodeOptional(session?.endsAt),
            encodeOptional(session?.requestedMinutes),
            encodeOptional(session?.extensionsUsed),
            encodeOptional(session?.lockIn, fallback = "false"),
        )

    private fun encodeSelectedTask(task: PickedTask?): List<String> =
        listOf(
            encodeText(task?.raw),
            encodeText(task?.display),
        )

    private fun encodePause(state: GuardState): List<String> =
        listOf(
            encodeText(state.pauseReason.takeIf { it.isNotEmpty() }),
            encodeOptional(state.pauseStartedAt.takeIf { it != 0L }),
        )

    fun encode(state: GuardState): String =
        buildList {
            add(VERSION)
            addAll(encodeSessionCore(state.session))
            add(state.pausedUntil.toString())
            addAll(encodeSessionCore(state.completedSession))
            addAll(encodeSelectedTask(state.selectedTask))
            add(state.pauseRecordsReflection.toString())
            add(encodeOptional(state.session?.leisureRatePercent))
            add(encodeOptional(state.completedSession?.leisureRatePercent))
            add(encodeOptional(state.session?.pausedAt))
            add(encodeOptional(state.session?.pausedMs))
            add(encodeOptional(state.completedSession?.pausedAt))
            add(encodeOptional(state.completedSession?.pausedMs))
            addAll(encodePause(state))
        }.joinToString(SEPARATOR)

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
                pauseRecordsReflection = parts[16].toBoolean(),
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
