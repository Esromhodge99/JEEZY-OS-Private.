package com.jeezy.os

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChatClient {
    private fun cleanKey(value: String): String =
        value.trim().trim('"', 39.toChar()).trim()
            .removePrefix("Bearer ").trim().trim('"', 39.toChar()).trim()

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

    // Retry only transient service unavailability; never retry invalid credentials.
    private class Unavailable : IllegalStateException("Gemini is busy. Try again or select another model in SETTINGS.")

    fun send(endpoint: String, model: String, key: String, turns: List<Turn>, fallback: String = ""): String {
        for (attempt in 0..2) {
            try {
                return sendOnce(endpoint, model, key, turns)
            } catch (e: Unavailable) {
                if (attempt == 2) {
                    if (fallback.isNotBlank() && fallback != model && URL(endpoint).host.equals("generativelanguage.googleapis.com", true)) {
                        return try { sendOnce(endpoint.replace("/models/$model:", "/models/$fallback:"), fallback, key, turns) }
                        catch (busy: Unavailable) { throw busy }
                    }
                    throw e
                }
                val delay = (500L shl attempt) + kotlin.random.Random.nextLong(0L, 251L)
                Thread.sleep(delay) // send must run on the existing background worker
            }
        }
        throw Unavailable()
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
            connection.connectTimeout = 10000
            connection.readTimeout = 45000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (nativeGemini) connection.setRequestProperty("x-goog-api-key", secret)
            else connection.setRequestProperty("Authorization", "Bearer $secret")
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
                if (system.length() > 0) body.put("systemInstruction", JSONObject().put("parts", system))
            } else {
                val messages = JSONArray()
                ChatRules.bound(turns).forEach {
                    messages.put(JSONObject().put("role", it.role).put("content", it.content))
                }
                body = JSONObject().put("model", model).put("messages", messages).put("stream", false)
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status == 503) throw Unavailable()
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
