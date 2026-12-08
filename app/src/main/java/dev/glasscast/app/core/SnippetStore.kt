package dev.glasscast.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * User-editable text snippet. [text] may contain placeholders expanded at insert time:
 * `{date}` (2026-12-08), `{time}` (14:05), `{datetime}` (2026-12-08 14:05).
 */
data class Snippet(
    val id: String,
    val keyword: String,
    val title: String,
    val text: String,
) {
    fun content(): String {
        if ('{' !in text) return text
        val now = LocalDateTime.now()
        return text
            .replace("{datetime}", now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
            .replace("{date}", LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE))
            .replace("{time}", now.format(DateTimeFormatter.ofPattern("HH:mm")))
    }
}

/** Snippets persisted in SharedPreferences; seeded with defaults on first run. */
class SnippetStore(context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_snippets", Context.MODE_PRIVATE)

    private val defaultSnippets = listOf(
        Snippet("date", ";date", "Today's Date (ISO)", "{date}"),
        Snippet("now", ";now", "Date & Time", "{datetime}"),
        Snippet("shrug", ";shrug", "Shrug", "¯\\_(ツ)_/¯"),
        Snippet("check", ";check", "Checkmark", "✅"),
        Snippet("pl", ";pl", "Polish Diacritics", "ąćęłńóśźż"),
    )

    private val _snippets = MutableStateFlow(load())
    val snippets: StateFlow<List<Snippet>> = _snippets.asStateFlow()

    fun expand(keyword: String): String? =
        _snippets.value.firstOrNull { it.keyword.equals(keyword, ignoreCase = true) }?.content()

    /** Adds a snippet ([id] == null) or updates one. A blank [keyword] is made from the title. */
    fun upsert(id: String?, title: String, keyword: String, text: String) {
        val current = _snippets.value
        val existing = id?.let { key -> current.firstOrNull { it.id == key } }
        val others = if (existing == null) current else current - existing
        val key = uniqueKeyword(keyword.trim().ifEmpty { defaultKeyword(title) }, others)
        val updated = if (existing == null) {
            current + Snippet(UUID.randomUUID().toString(), key, title, text)
        } else {
            current.map { if (it.id == existing.id) it.copy(keyword = key, title = title, text = text) else it }
        }
        save(updated)
    }

    fun delete(id: String) = save(_snippets.value.filterNot { it.id == id })

    private fun uniqueKeyword(base: String, others: List<Snippet>): String {
        var keyword = base
        var n = 2
        while (others.any { it.keyword.equals(keyword, ignoreCase = true) }) keyword = base + n++
        return keyword
    }

    private fun load(): List<Snippet> {
        val raw = prefs.getString(KEY, null) ?: return defaultSnippets
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                val s = Snippet(o.getString("id"), o.getString("keyword"), o.getString("title"), o.getString("text"))
                // Keywords used to get a ";" put in front of the title; user snippets get what they named them.
                if (s.id !in DEFAULT_IDS && s.keyword == ";" + defaultKeyword(s.title)) s.copy(keyword = defaultKeyword(s.title)) else s
            }
        }.getOrDefault(defaultSnippets)
    }

    private fun save(items: List<Snippet>) {
        _snippets.value = items
        val array = JSONArray()
        items.forEach {
            array.put(JSONObject().put("id", it.id).put("keyword", it.keyword).put("title", it.title).put("text", it.text))
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    companion object {
        private const val KEY = "snippets"
        private val DEFAULT_IDS = setOf("date", "now", "shrug", "check", "pl")

        fun defaultKeyword(title: String): String =
            title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "snip" }.take(16)

        /**
         * The snippet whose keyword was just typed (the text before the cursor ends with it, and it
         * starts a word), longest keyword first. Returns it with the keyword's start in [before].
         */
        fun match(before: String, snippets: List<Snippet>): Pair<Snippet, Int>? =
            snippets
                .filter { it.keyword.isNotBlank() && before.endsWith(it.keyword, ignoreCase = true) }
                .sortedByDescending { it.keyword.length }
                .firstNotNullOfOrNull { s ->
                    val start = before.length - s.keyword.length
                    val prev = before.getOrNull(start - 1)
                    if (prev == null || !prev.isLetterOrDigit()) s to start else null
                }
    }
}
