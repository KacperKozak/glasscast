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

    /** Adds a snippet ([id] == null) or updates one. The keyword follows the title unless it already exists. */
    fun upsert(id: String?, title: String, text: String) {
        val current = _snippets.value
        val existing = id?.let { key -> current.firstOrNull { it.id == key } }
        val updated = if (existing == null) {
            current + Snippet(UUID.randomUUID().toString(), uniqueKeyword(title, current), title, text)
        } else {
            val keyword = if (existing.title == title) existing.keyword else uniqueKeyword(title, current - existing)
            current.map { if (it.id == existing.id) it.copy(keyword = keyword, title = title, text = text) else it }
        }
        save(updated)
    }

    fun delete(id: String) = save(_snippets.value.filterNot { it.id == id })

    private fun uniqueKeyword(title: String, others: List<Snippet>): String {
        val base = ";" + title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "snip" }.take(16)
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
                Snippet(o.getString("id"), o.getString("keyword"), o.getString("title"), o.getString("text"))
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

    private companion object {
        const val KEY = "snippets"
    }
}
