package io.github.serabin1.tydl.data

import android.annotation.SuppressLint
import android.content.Context
import androidx.core.content.edit
import io.github.serabin1.tydl.domain.GuardCodec
import io.github.serabin1.tydl.domain.GuardState
import io.github.serabin1.tydl.domain.SleepTracker

/** SharedPreferences persistence. The codecs are pure, so only Android I/O remains here. */
class GuardStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): GuardState = GuardCodec.decode(prefs.getString(KEY_STATE, null))

    // commit(), not apply(): a just-started session must survive an OEM process kill
    // or reboot, which the async apply() flush does not guarantee.
    @SuppressLint("ApplySharedPref")
    fun save(state: GuardState) {
        prefs.edit(commit = true) { putString(KEY_STATE, GuardCodec.encode(state)) }
    }

    /** Diagnostics only: proves whether unlock broadcasts are reaching the guard. */
    fun loadLastUnlock(): Long = prefs.getLong(KEY_LAST_UNLOCK, 0L)

    fun saveLastUnlock(at: Long) {
        prefs.edit { putLong(KEY_LAST_UNLOCK, at) }
    }

    fun loadSleepState(): SleepTracker.State =
        GuardCodec.decodeSleep(prefs.getString(KEY_SLEEP_STATE, null))

    // commit(), not apply(): a screen-off candidate must survive the process dying overnight.
    // Skipped when unchanged: screen events that leave the state alone would otherwise fsync
    // on the main thread on every SCREEN_ON/OFF/USER_PRESENT.
    @SuppressLint("ApplySharedPref")
    fun saveSleepState(state: SleepTracker.State) {
        val encoded = GuardCodec.encodeSleep(state)
        if (prefs.getString(KEY_SLEEP_STATE, null) == encoded) return
        prefs.edit(commit = true) { putString(KEY_SLEEP_STATE, encoded) }
    }

    companion object {
        const val PREFS = "tydl_guard"
        const val KEY_STATE = "state"
        const val KEY_LAST_UNLOCK = "last_unlock"
        const val KEY_SLEEP_STATE = "sleep_state"
    }
}
