package com.example.myapplication.clipboard

import android.content.ClipData
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class ClipboardEntry(val text: String, val created: Long, val pinned: Boolean = false)

/** Plain text only. Pinned entries never expire or get evicted. */
class ClipboardHistory(context: Context, private val now: () -> Long = System::currentTimeMillis) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("clipboard_history", Context.MODE_PRIVATE)
    private fun load(): MutableList<ClipboardEntry> = runCatching {
        val array = JSONArray(prefs.getString("items", "[]"))
        (0 until array.length()).mapNotNull { index ->
            val value = array.get(index)
            val entry = if (value is JSONObject) ClipboardEntry(value.getString("text"), value.getLong("created"), value.optBoolean("pinned"))
                else ClipboardEntry(value.toString(), now()) // Migrate 0.6 entries once.
            entry.takeIf { it.text.isNotBlank() && it.text.length <= 20000 }
        }.distinctBy { it.text }.toMutableList()
    }.getOrDefault(mutableListOf())
    fun records(): List<ClipboardEntry> {
        val items = load()
        items.removeAll { !it.pinned && now() - it.created >= TTL }
        while (items.size > MAX_ITEMS) {
            val index = items.indexOfLast { !it.pinned }
            if (index < 0) break
            items.removeAt(index)
        }
        persist(items)
        return items.sortedByDescending { it.pinned }
    }
    fun entries(): List<String> = records().map { it.text }
    fun capture(clip: ClipData?): Boolean {
        val items = records().toMutableList()
        if (clip == null || clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true) return false
        val text = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).text?.toString() }.joinToString("\n")
        if (text.isBlank() || text.length > 20000) return false
        // A copied device credential must not be collected when another editor opens.
        if (text.trim().matches(Regex("[a-f0-9]{64}"))) return false
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        // Distinguish a newly copied identical value from rereading the same system clip.
        val stamp = if (android.os.Build.VERSION.SDK_INT >= 26) clip.description.timestamp else 0L
        val token = if (stamp > 0) "$digest:$stamp" else digest
        if (token == prefs.getString("lastSeenClip", "")) return false
        prefs.edit().putString("lastSeenClip", token).apply()
        val old = items.firstOrNull { it.text == text }
        if (old?.pinned == true) return false
        items.removeAll { it.text == text }
        items.add(0, ClipboardEntry(text, now()))
        while (items.size > MAX_ITEMS || items.sumOf { it.text.length } > 200000) {
            val index = items.indexOfLast { !it.pinned }
            if (index < 0) return false
            items.removeAt(index)
        }
        persist(items)
        return items.any { it.text == text }
    }
    fun togglePin(text: String) {
        val items = records().map { if (it.text == text) it.copy(pinned = !it.pinned, created = now()) else it }
        persist(items)
    }
    fun delete(text: String) { persist(records().filterNot { it.text == text }) }
    private fun persist(items: List<ClipboardEntry>) {
        val values = JSONArray()
        items.forEach { values.put(JSONObject().put("text", it.text).put("created", it.created).put("pinned", it.pinned)) }
        val encoded = values.toString()
        if (prefs.getString("items", null) != encoded) prefs.edit().putString("items", encoded).apply()
        ClipboardExpiry.schedule(app, items.filterNot { it.pinned }.minOfOrNull { it.created + TTL })
    }
    companion object {
        const val MAX_ITEMS = 20
        const val TTL = 4 * 60 * 60 * 1000L
        fun preview(text: String): String = text.take(300).replace(Regex("\\s+"), " ").trim()
    }
}
