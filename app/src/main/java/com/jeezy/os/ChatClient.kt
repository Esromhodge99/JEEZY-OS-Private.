package com.jeezy.os

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal class AuthRequiredException : IllegalStateException("Auth error (401) — open Settings")

class ChatClient {
    private fun cleanKey(value: String): String =
        value.trim().trim('"', 39.toChar()).trim()
            .removePrefix("Bearer ").trim().trim('"', 39.toChar()).trim()

    /** Returns the provider-specific credential header without logging or exposing the secret. */
    internal fun credentialHeader(endpoint: String, key: String): Pair<String, String> {
        val secret = cleanKey(key)
        require(secret.isNotBlank()) { "No API key saved — add your provider key in SETTINGS" }
        val uri = URL(endpoint)
        val nativeGemini = uri.host.equals("generativelanguage.googleapis.com", true) && uri.path.endsWith(":generateContent")
        return if (nativeGemini) "x-goog-api-key" to secret else "Authorization" to "Bearer $secret"
    }

    // Never send a query-string API key alongside a header credential.
    private fun chatUrl(endpoint: String): URL {
        val uri = java.net.URI(endpoint)
        val query = uri.rawQuery?.split('&')?.filterNot {
            java.net.URLDecoder.decode(it.substringBefore("="), "UTF-8").equals("key", true)
        }?.joinToString("&")?.takeIf { it.isNotEmpty() }
        val base = endpoint.substringBefore('#').substringBefore('?')
        return URL(base + (query?.let { "?$it" } ?: ""))
    }
    private fun errorBody(connection: HttpURLConnection, secret: String): String {
        val raw = connection.errorStream?.bufferedReader()?.use { it.readText().take(4096) } ?: ""
        return (if (secret.isNotEmpty()) raw.replace(secret, "[REDACTED]") else raw).takeIf { it.isNotBlank() } ?: "No response body"
    }
    fun listModels(endpoint: String, key: String): List<String> {
        require(endpoint.startsWith("https://")) { "Model discovery requires HTTPS." }
        val secret = cleanKey(key)
        val isGemini = URL(endpoint).host.equals("generativelanguage.googleapis.com", true)
        val modelsUrl = if (isGemini) {
            "https://generativelanguage.googleapis.com/v1beta/models"
        } else {
            "${endpoint.substringBeforeLast("/chat/completions").trimEnd('/')}/models"
        }
        val connection = URL(modelsUrl).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            if (secret.isNotBlank()) {
                if (isGemini) connection.setRequestProperty("x-goog-api-key", secret)
                else connection.setRequestProperty("Authorization", "Bearer $secret")
            }
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status == 401) throw AuthRequiredException()
            if (status !in 200..299) throw IllegalStateException("Model list HTTP $status: ${errorBody(connection, secret)}")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val array = when {
                json.optJSONArray("data") != null -> json.getJSONArray("data")
                json.optJSONArray("models") != null -> json.getJSONArray("models")
                else -> JSONArray()
            }
            return (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                if (isGemini) {
                    val methods = item.optJSONArray("supportedGenerationMethods")
                    if (methods != null && (0 until methods.length()).none { methods.optString(it) == "generateContent" }) {
                        return@mapNotNull null
                    }
                }
                val raw = item.optString("id").takeIf { it.isNotBlank() }
                    ?: item.optString("name").takeIf { it.isNotBlank() }
                raw?.removePrefix("models/")?.takeIf { it.isNotBlank() }
            }.distinct().sorted()
        } finally {
            connection.disconnect()
        }
    }

    // Fail over once to the configured backup model instead of sleeping through retries.
    private class Unavailable : IllegalStateException("The selected AI model is busy. The backup model was tried if configured.")

    fun send(endpoint: String, model: String, key: String, turns: List<Turn>, fallback: String = ""): String {
        return try {
            sendOnce(endpoint, model, key, turns)
        } catch (e: Unavailable) {
            if (fallback.isBlank() || fallback == model) throw e
            val isGemini = URL(endpoint).host.equals("generativelanguage.googleapis.com", true)
            val backupEndpoint = if (isGemini) endpoint.replace("/models/$model:", "/models/$fallback:") else endpoint
            try { sendOnce(backupEndpoint, fallback, key, turns) }
            catch (backup: Unavailable) { throw IllegalStateException("Primary and backup AI models are busy. Try again shortly.", backup) }
        } catch (e: java.net.SocketTimeoutException) {
            if (fallback.isBlank() || fallback == model) throw IllegalStateException("AI response timed out. Try a faster model in SETTINGS.", e)
            val isGemini = URL(endpoint).host.equals("generativelanguage.googleapis.com", true)
            val backupEndpoint = if (isGemini) endpoint.replace("/models/$model:", "/models/$fallback:") else endpoint
            try { sendOnce(backupEndpoint, fallback, key, turns) }
            catch (backup: Exception) { throw IllegalStateException("AI response timed out on both models. Try a faster model in SETTINGS.", backup) }
        }
    }


    /** Stream OpenAI-compatible SSE deltas; native Gemini endpoints use the regular request path. */
    fun stream(endpoint: String, model: String, key: String, turns: List<Turn>, onDelta: (String) -> Unit): String {
        require(ChatRules.validConfig(endpoint, model)) { "Configure an HTTPS chat endpoint and model." }
        val url = chatUrl(endpoint)
        if (url.host.equals("generativelanguage.googleapis.com", true) && url.path.endsWith(":generateContent")) {
            val completed = send(endpoint, model, key, turns)
            onDelta(completed)
            return completed
        }
        val secret = cleanKey(key)
        require(secret.isNotBlank()) { "No API key saved — add your provider key in SETTINGS" }
        require(secret.none { it.isWhitespace() || it.isISOControl() }) { "Invalid whitespace in API key; re-enter it in SETTINGS." }
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 7000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "text/event-stream")
            val credential = credentialHeader(url.toString(), secret)
            connection.setRequestProperty(credential.first, credential.second)
            val messages = JSONArray()
            ChatRules.bound(turns).forEach { messages.put(JSONObject().put("role", it.role).put("content", it.content)) }
            val body = JSONObject().put("model", model).put("messages", messages)
                .put("stream", true).put("max_tokens", 768)
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status == 401) throw AuthRequiredException()
            if (status == 408 || status == 425 || status == 429 || status == 500 || status == 502 || status == 503 || status == 504) {
                throw IllegalStateException("The selected AI model is busy. Try again shortly.")
            }
            if (status !in 200..299) throw IllegalStateException("HTTP $status: ${errorBody(connection, secret)}")
            val answer = StringBuilder()
            connection.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (!line.startsWith("data:")) return@forEach
                    val payload = line.substringAfter("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") return@forEach
                    val json = runCatching { JSONObject(payload) }.getOrNull() ?: return@forEach
                    val choices = json.optJSONArray("choices") ?: return@forEach
                    val delta = choices.optJSONObject(0)?.optJSONObject("delta")
                    val text = delta?.optString("content").orEmpty()
                    if (text.isNotEmpty()) { answer.append(text); onDelta(text) }
                }
            }
            if (answer.isEmpty()) throw IllegalStateException("The provider returned an empty streamed response.")
            return answer.toString()
        } finally { connection.disconnect() }
    }

    private fun sendOnce(endpoint: String, model: String, key: String, turns: List<Turn>): String {
        require(ChatRules.validConfig(endpoint, model)) { "Configure an HTTPS chat endpoint and model." }
        val secret = cleanKey(key)
        require(secret.isNotBlank()) { "No API key saved — add your Gemini key in SETTINGS" }
        require(secret.none { it.isWhitespace() || it.isISOControl() }) { "Invalid whitespace in API key; re-enter it in SETTINGS." }
        val url = chatUrl(endpoint)
        val nativeGemini = url.host.equals("generativelanguage.googleapis.com", true) &&
            url.path.endsWith(":generateContent")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 7000
            connection.readTimeout = 30000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            val credential = credentialHeader(url.toString(), secret)
            connection.setRequestProperty(credential.first, credential.second)
            val body: JSONObject
            if (nativeGemini) {
                val contents = JSONArray()
                val system = JSONArray()
                ChatRules.bound(turns).forEach {
                    val part = JSONObject().put("text", it.content)
                    if (it.role == "system") system.put(part)
                    else contents.put(JSONObject()
                        .put("role", if (it.role == "assistant") "model" else "user")
                        .put("parts", JSONArray().put(part)))
                }
                body = JSONObject().put("contents", contents)
                    .put("generationConfig", JSONObject().put("maxOutputTokens", 768).put("temperature", 0.7))
                if (system.length() > 0) body.put("systemInstruction", JSONObject().put("parts", system))
            } else {
                val messages = JSONArray()
                ChatRules.bound(turns).forEach {
                    messages.put(JSONObject().put("role", it.role).put("content", it.content))
                }
                body = JSONObject().put("model", model).put("messages", messages)
                    .put("stream", false).put("max_tokens", 768)
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status == 408 || status == 425 || status == 429 || status == 500 || status == 502 || status == 503 || status == 504) throw Unavailable()
            if (status == 401) throw AuthRequiredException()
            if (status !in 200..299) throw IllegalStateException("HTTP $status: ${errorBody(connection, secret)}")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (nativeGemini) {
                val parts = json.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                return (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optString("text") }
                    .joinToString("")
            }
            return json.getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        } finally { connection.disconnect() }
    }
}
