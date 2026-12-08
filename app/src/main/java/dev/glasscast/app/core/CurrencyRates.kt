package dev.glasscast.app.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * ECB reference rates (units per 1 EUR) from Frankfurter: no key, nothing about the user is sent.
 * Kept on disk so the calculator converts offline with the last known rates.
 */
class CurrencyRates(context: Context) {
    private val prefs = context.getSharedPreferences("glasscast_rates", Context.MODE_PRIVATE)
    private val _rates = MutableStateFlow(load())
    val rates: StateFlow<Map<String, Double>?> = _rates.asStateFlow()
    private var fetching = false

    /** Fetches when the stored rates are older than [maxAgeMs] (or missing). */
    suspend fun refreshIfStale(maxAgeMs: Long = 6 * 60 * 60 * 1000L) {
        if (fetching || System.currentTimeMillis() - prefs.getLong(KEY_AT, 0) < maxAgeMs) return
        fetching = true
        try {
            val body = withContext(Dispatchers.IO) {
                runCatching {
                    val conn = URL(URL_LATEST).openConnection() as HttpURLConnection
                    conn.connectTimeout = 6000
                    conn.readTimeout = 6000
                    conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
                }.getOrNull()
            } ?: return
            val parsed = parse(body) ?: return
            prefs.edit().putString(KEY_JSON, body).putLong(KEY_AT, System.currentTimeMillis()).apply()
            _rates.value = parsed
        } finally {
            fetching = false
        }
    }

    private fun load(): Map<String, Double>? = prefs.getString(KEY_JSON, null)?.let(::parse)

    private fun parse(json: String): Map<String, Double>? = runCatching {
        val r = JSONObject(json).getJSONObject("rates")
        r.keys().asSequence().associateWith { r.getDouble(it) } + ("EUR" to 1.0)
    }.getOrNull()

    private companion object {
        const val URL_LATEST = "https://api.frankfurter.dev/v1/latest"
        const val KEY_JSON = "json"
        const val KEY_AT = "at"
    }
}
