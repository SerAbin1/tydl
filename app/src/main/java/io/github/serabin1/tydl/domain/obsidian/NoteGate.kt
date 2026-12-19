package io.github.serabin1.tydl.domain.obsidian

import kotlinx.coroutines.sync.Mutex

/**
 * One process-wide lock for daily-note reads and writes. Rollover, note writes and the task read
 * behind the unlock prompt all take it, so no reader can land inside a write's truncate window
 * and no two read-modify-write passes can interleave.
 */
object NoteGate {
    val mutex = Mutex()
}
