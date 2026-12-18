package io.github.serabin1.tydl.domain

/**
 * The session-end clang the user picked in settings. Pure: storage keys and labels only —
 * the mapping to raw audio resources lives in the shell (SessionSoundPlayer).
 */
enum class SessionEndSound(val key: String, val label: String) {
    ARPEGGIO("arpeggio", "Bell arpeggio"),
    CHIME("chime", "Bright chime"),
    CLANG("clang", "Metallic clang"),
    ;

    companion object {
        val DEFAULT = ARPEGGIO

        /** Unknown or missing keys (older installs) fall back to the default. */
        fun fromKey(key: String?): SessionEndSound =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
