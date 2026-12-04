package dev.glasscast.app.core.ai

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.SocketTimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class AiProvider(private val settings: AiSettingsStore) {
    suspend fun transform(systemPrompt: String, userText: String): Result<String> =
        withContext(Dispatchers.IO) {
            val config = settings.config.value
            val endpoint = parseAiBaseUrl(config.baseUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Check the AI Base URL in Settings."))
            if (config.apiKey.isBlank() && !endpoint.isLocalAiEndpoint()) {
                return@withContext Result.failure(IllegalStateException("Add an API key in AI Provider Settings."))
            }

            if (config.apiKey.any { it == '\n' || it == '\r' }) {
                return@withContext Result.failure(IllegalArgumentException("Check your AI API key."))
            }

            try {
                Result.success(complete(config, endpoint, systemPrompt, userText))
            } catch (error: AiResponseException) {
                Result.failure(error)
            } catch (_: SocketTimeoutException) {
                Result.failure(IOException("The AI request timed out."))
            } catch (_: IOException) {
                Result.failure(IOException("Could not reach the AI provider."))
            } catch (_: JSONException) {
                Result.failure(IOException("The AI provider returned an invalid response."))
            }
        }

    private fun complete(config: AiConfig, baseUrl: URI, systemPrompt: String, userText: String): String {
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", systemPrompt))
            .put(JSONObject().put("role", "user").put("content", userText))
        val body = JSONObject().put("model", config.model).put("messages", messages)
        val url = URI(baseUrl.toString().trimEnd('/') + "/chat/completions").toURL()
        val connection = url.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 30_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            val host = baseUrl.host.lowercase()
            if (host == "openrouter.ai" || host.endsWith(".openrouter.ai")) {
                connection.setRequestProperty("X-Title", "GlassCast")
                connection.setRequestProperty("HTTP-Referer", "https://glasscast.dev")
            }
            if (config.apiKey.isNotBlank()) {
                connection.setRequestProperty("Authorization", "Bearer ${config.apiKey}")
            }
            connection.outputStream.writer(Charsets.UTF_8).use { it.write(body.toString()) }
            val status = connection.responseCode
            if (status !in 200..299) {
                val errorBody = try {
                    connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().trim() }
                } catch (_: IOException) {
                    null
                }
                val detail = errorBody?.takeIf { it.isNotEmpty() }?.let {
                    val message = try {
                        JSONObject(it).optJSONObject("error")?.opt("message") as? String
                    } catch (_: JSONException) {
                        null
                    }
                    message?.trim()?.takeIf { it.isNotEmpty() } ?: it.take(140)
                }
                throw AiResponseException(
                    if (detail != null) "HTTP $status: $detail" else when (status) {
                        401, 403 -> "Check your AI API key."
                        429 -> "AI provider limit reached. Try again later."
                        else -> "AI provider returned HTTP $status."
                    },
                )
            }

            val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val content = JSONObject(response).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").opt("content") as? String
            return content?.takeIf { it.isNotBlank() }
                ?: throw AiResponseException("The AI provider returned no text.")
        } finally {
            connection.disconnect()
        }
    }

    private class AiResponseException(message: String) : IOException(message)
}

internal fun parseAiBaseUrl(value: String): URI? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    if (uri.host == null || uri.userInfo != null || uri.query != null || uri.fragment != null || uri.port > 65535) return null
    return uri.takeIf {
        it.scheme.equals("https", ignoreCase = true) ||
            (it.scheme.equals("http", ignoreCase = true) && it.isLocalAiEndpoint())
    }
}

private fun URI.isLocalAiEndpoint(): Boolean =
    host.lowercase() in setOf("localhost", "127.0.0.1", "10.0.2.2")
