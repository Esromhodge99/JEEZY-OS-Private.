package com.jeezy.os

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Bounded on-device chat transcript. No cloud sync. */
internal object ChatHistoryStore {
    private const val KEY = "chat_history_v1"
    fun load(prefs: SharedPreferences): List<Turn> = runCatching {
        val json = JSONArray(prefs.getString(KEY, "[]") ?: "[]")
        (0 until json.length()).mapNotNull { i ->
            val item = json.optJSONObject(i) ?: return@mapNotNull null
            val role = item.optString("role"); val content = item.optString("content")
            if (role in setOf("user", "assistant", "system") && content.isNotBlank()) Turn(role, content) else null
        }.takeLast(60)
    }.getOrDefault(emptyList())
    fun save(prefs: SharedPreferences, turns: List<Turn>) {
        val json = JSONArray()
        turns.takeLast(60).forEach { json.put(JSONObject().put("role", it.role).put("content", it.content)) }
        prefs.edit().putString(KEY, json.toString()).apply()
    }
    fun clear(prefs: SharedPreferences) { prefs.edit().remove(KEY).apply() }
}
