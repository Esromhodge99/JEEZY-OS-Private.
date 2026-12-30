package com.jeezy.os

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChatClient {
    fun listModels(endpoint: String, key: String): List<String> {
        require(endpoint.startsWith("https://")) { "Model discovery requires HTTPS." }
        val base = endpoint.substringBeforeLast("/chat/completions").trimEnd('/')
        val connection = URL("$base/models").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 20000
            if (key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $key")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("Model list HTTP $status")
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            val array = when {
                json.optJSONArray("data") != null -> json.getJSONArray("data")
                json.optJSONArray("models") != null -> json.getJSONArray("models")
                else -> JSONArray()
            }
            return (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                item.optString("id").takeIf { it.isNotBlank() }
                    ?: item.optString("name").takeIf { it.isNotBlank() }
            }.distinct().sorted()
        } finally {
            connection.disconnect()
        }
    }

    fun send(endpoint: String, model: String, key: String, turns: List<Turn>): String {
        require(ChatRules.validConfig(endpoint, model)) { "Configure an HTTPS chat endpoint and model." }
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            if (key.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer $key")
            val messages = JSONArray()
            ChatRules.bound(turns).forEach {
                messages.put(JSONObject().put("role", it.role).put("content", it.content))
            }
            val body = JSONObject().put("model", model).put("messages", messages).put("stream", false)
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw IllegalStateException("HTTP $status")
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(json).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content")
        } finally { connection.disconnect() }
    }
}
