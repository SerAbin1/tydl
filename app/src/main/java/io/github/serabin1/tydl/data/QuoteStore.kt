package io.github.serabin1.tydl.data

import android.content.Context

class QuoteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tydl_quotes", Context.MODE_PRIVATE)
    fun load(): List<String> = prefs.getStringSet("quotes", emptySet())?.toList() ?: emptyList()
    fun save(quotes: List<String>) { prefs.edit().putStringSet("quotes", quotes.toSet()).apply() }
    fun add(quote: String) { save(load() + quote) }
    fun remove(quote: String) { save(load() - quote) }
}
