package dev.glasscast.app.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

data class ClipItem(
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
)

/**
 * Shared clipboard history store used by both the Launcher and the Keyboard IME.
 * Because the IME is active across apps, it can reliably capture clipboard updates on Android 10+.
 */
class ClipboardStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_clipboard", Context.MODE_PRIVATE)
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private val _items = MutableStateFlow<List<ClipItem>>(load())
    val items: StateFlow<List<ClipItem>> = _items.asStateFlow()

    private val listener = ClipboardManager.OnPrimaryClipChangedListener {
        captureCurrent()
    }

    init {
        clipboard.addPrimaryClipChangedListener(listener)
    }

    fun captureCurrent() {
        val clip = runCatching { clipboard.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
        if (!text.isNullOrEmpty()) {
            add(text)
        }
    }

    fun add(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val updated = buildList {
            add(ClipItem(trimmed))
            addAll(_items.value.filterNot { it.text == trimmed })
        }.take(MAX_ITEMS)
        _items.value = updated
        save(updated)
    }

    fun copyToSystem(text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("GlassCast", text))
        add(text)
    }

    fun remove(text: String) {
        val updated = _items.value.filterNot { it.text == text }
        _items.value = updated
        save(updated)
    }

    fun clear() {
        _items.value = emptyList()
        save(emptyList())
    }

    private fun load(): List<ClipItem> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i -> ClipItem(arr.getString(i)) }
        }.getOrDefault(emptyList())
    }

    private fun save(items: List<ClipItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.text) }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    companion object {
        private const val KEY_HISTORY = "history_json"
        private const val MAX_ITEMS = 40
    }
}
