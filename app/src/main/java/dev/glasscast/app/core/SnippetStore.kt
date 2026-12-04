package dev.glasscast.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class Snippet(
    val keyword: String,
    val title: String,
    val content: () -> String,
)

class SnippetStore(@Suppress("UNUSED_PARAMETER") context: Context) {
    private val defaultSnippets = listOf(
        Snippet(";date", "Today's Date (ISO)") {
            LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        },
        Snippet(";now", "Date & Time") {
            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        },
        Snippet(";shrug", "Shrug") { "¯\\_(ツ)_/¯" },
        Snippet(";check", "Checkmark") { "✅" },
        Snippet(";pl", "Polish Diacritics") { "ąćęłńóśźż" },
    )

    private val _snippets = MutableStateFlow(defaultSnippets)
    val snippets: StateFlow<List<Snippet>> = _snippets.asStateFlow()

    fun expand(keyword: String): String? {
        return _snippets.value.firstOrNull { it.keyword.equals(keyword, ignoreCase = true) }?.content?.invoke()
    }
}
