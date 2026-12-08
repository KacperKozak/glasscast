package dev.glasscast.app.core.text

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Loads the word lists off the main thread; [engine] is null until ready (~0.3 s). */
class TextEngineHost(context: Context) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow<TextEngine?>(null)
    val engine: StateFlow<TextEngine?> = state.asStateFlow()

    init {
        scope.launch {
            val lexicon = Lexicon.load(LANGS.map { app.assets.open("dict/$it.tsv").bufferedReader() })
            state.value = TextEngine(lexicon, PrefsUserWords(app))
        }
    }

    private companion object {
        val LANGS = listOf("pl", "en")
    }
}

/** [UserWords] persisted as one JSON blob; small (hundreds of entries), so rewrites are cheap. */
private class PrefsUserWords(context: Context) : UserWords {
    private val prefs = context.getSharedPreferences("glasscast_user_words", Context.MODE_PRIVATE)
    private val mem = InMemoryUserWords()

    init {
        runCatching {
            val json = JSONObject(prefs.getString("data", null) ?: return@runCatching)
            json.optJSONObject("words")?.let { o -> o.keys().forEach { mem.words[it] = o.getInt(it) } }
            json.optJSONObject("accepted")?.let { o -> o.keys().forEach { mem.accepted[it] = o.getInt(it) } }
            json.optJSONArray("rejected")?.let { a -> for (i in 0 until a.length()) mem.rejected += a.getString(i) }
        }
    }

    @Synchronized private fun save() {
        val json = JSONObject()
            .put("words", JSONObject(mem.words.toMap()))
            .put("accepted", JSONObject(mem.accepted.toMap()))
            .put("rejected", org.json.JSONArray(mem.rejected.toList()))
        prefs.edit().putString("data", json.toString()).apply()
    }

    override fun isKnown(word: String) = mem.isKnown(word)
    override fun isRejected(typed: String, fix: String) = mem.isRejected(typed, fix)
    override fun acceptCount(typed: String, fix: String) = mem.acceptCount(typed, fix)
    override fun learnWord(word: String) { mem.learnWord(word); save() }
    override fun reject(typed: String, fix: String) { mem.reject(typed, fix); save() }
    override fun accept(typed: String, fix: String) { mem.accept(typed, fix); save() }
    override fun typed(word: String) { mem.typed(word); save() }
}
