package io.github.serabin1.tydl.domain

/**
 * The policy for reasons a user types: at least [minWords] words once they type anything
 * (0 = optional, no minimum), and trimmed so the same sentence always compares the same.
 * A reason pre-filled from a picked task is already a real answer, so [accepted] lets it
 * stand when the user hasn't added words.
 */
object Reasons {
    /** Default minimum words for a typed reason (used when no setting is passed). */
    const val DEFAULT_MIN_WORDS = 4

    private val SPACES = Regex("\\s+")

    fun typed(
        text: String,
        minWords: Int = DEFAULT_MIN_WORDS,
    ): String? {
        val n = normalize(text)
        return if (minWords <= 0) n else n.takeIf { words(n) >= minWords }
    }

    fun picked(text: String): String? = normalize(text).ifBlank { null }

    fun accepted(
        text: String,
        preFilled: Boolean,
        minWords: Int = DEFAULT_MIN_WORDS,
    ): String? = typed(text, minWords) ?: if (preFilled) picked(text) else null

    fun words(text: String): Int = normalize(text).split(SPACES).count { it.isNotEmpty() }

    private fun normalize(text: String): String = text.trim().replace(SPACES, " ")
}
