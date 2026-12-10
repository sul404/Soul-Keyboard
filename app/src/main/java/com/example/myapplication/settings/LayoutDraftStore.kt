package com.example.myapplication.settings

import android.content.Context
import com.example.myapplication.keyboard.*
import org.json.JSONObject
import java.util.UUID

data class LayoutDraft(val id: String, val title: String, val language: String, val layout: KeyboardLayout) {
    val placed get() = layout.keys.filter { it.x >= 0 && it.y >= 0 }
    val tray get() = layout.keys.filter { it.x < 0 || it.y < 0 }
    val board get() = layout.copy(keys = placed, rowGrids = emptyMap())
    fun fits(key: KeySpec): Boolean = key.x >= 0 && key.y >= 0 && key.x + key.width <= layout.columns + .001f &&
        key.y + key.height <= layout.rows + .001f && placed.none { other -> other.id != key.id &&
            key.x < other.x + other.width - .001f && key.x + key.width > other.x + .001f &&
            key.y < other.y + other.height - .001f && key.y + key.height > other.y + .001f }
    fun update(key: KeySpec): LayoutDraft {
        val safe = if (fits(key)) key else key.copy(x = -1f, y = -1f)
        return copy(layout = layout.copy(keys = layout.keys.map { if (it.id == key.id) safe else it }, rowGrids = emptyMap()))
    }
    fun resize(columns: Float, rows: Float): LayoutDraft {
        val resized = copy(layout = layout.copy(columns = columns, rows = rows, rowGrids = emptyMap()))
        return resized.copy(layout = resized.layout.copy(keys = resized.layout.keys.map { if (resized.fits(it)) it else it.copy(x = -1f, y = -1f) }))
    }
    fun spaceRow(): LayoutDraft {
        if (layout.keys.any { it.tap == KeyAction.text(" ") }) return this
        val source = DefaultKeyboardLayouts.get(language)
        val added = source.keys.filter { it.y == source.rows - 1 }.map {
            it.copy(id = UUID.randomUUID().toString(), x = it.x * layout.columns / source.columns,
                y = layout.rows - 1, width = it.width * layout.columns / source.columns)
        }
        // Existing pieces stay intact in the tray when the new bottom row needs their space.
        val retained = layout.keys.map { if (it.y >= 0 && it.y + it.height > layout.rows - 1) it.copy(x = -1f, y = -1f) else it }
        return copy(layout = layout.copy(keys = retained + added, rowGrids = emptyMap()))
    }
}

class LayoutDraftStore(context: Context) {
    private val prefs = context.getSharedPreferences("soul_layout_studio", Context.MODE_PRIVATE)
    var trayPage: Int
        get() = prefs.getInt("trayPage", 0)
        set(value) { prefs.edit().putInt("trayPage", value).apply() }
    var openId: String?
        get() = prefs.getString("open", null)
        set(value) { prefs.edit().putString("open", value).apply() }
    var selectedId: String?
        get() = prefs.getString("selected", null)
        set(value) { prefs.edit().putString("selected", value).apply() }
    fun read(id: String): LayoutDraft? = runCatching {
        val json = JSONObject(prefs.getString("draft_$id", null) ?: return null)
        LayoutDraft(id, json.getString("title"), json.getString("language"),
            LayoutTransfer.parseLayout(json.getJSONObject("layout"), true).copy(rowGrids = emptyMap()))
    }.getOrNull()
    fun all(): List<LayoutDraft> = prefs.all.keys.filter { it.startsWith("draft_") }.mapNotNull { read(it.removePrefix("draft_")) }.sortedBy { it.title }
    fun save(draft: LayoutDraft) {
        prefs.edit().putString("draft_${draft.id}", JSONObject().put("title", draft.title).put("language", draft.language)
            .put("layout", LayoutTransfer.layoutJson(draft.layout)).toString()).apply()
    }
    fun delete(id: String) { prefs.edit().remove("draft_$id").apply(); if (openId == id) openId = null }
}
