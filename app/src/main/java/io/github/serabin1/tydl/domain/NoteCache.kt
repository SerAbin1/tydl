package io.github.serabin1.tydl.domain

/**
 * Memoizes note reads by filename. A note for the same filename is only read once; the read is
 * supplied lazily so the first miss pays the cost.
 */
class NoteCache {
    private val cache = HashMap<String, String?>()

    fun read(name: String, read: () -> String?): String? {
        if (!cache.containsKey(name)) {
            cache[name] = read()
        }
        return cache.getValue(name)
    }
}
