package com.example.myapplication.settings

import com.example.myapplication.keyboard.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

/** Versioned UTF-8 layout files always carry their language separately from display names. */
data class SharedLayout(val title: String, val language: String?, val kind: String, val layout: KeyboardLayout)
object LayoutTransfer {
    const val MAX_BYTES = 2 * 1024 * 1024
    fun encode(values: List<SharedLayout>): String {
        require(values.size in 1..64)
        val array = JSONArray()
        values.forEach { entry ->
            validate(entry)
            array.put(JSONObject().put("name", entry.title).put("language", entry.language ?: JSONObject.NULL)
                .put("kind", entry.kind).put("layout", layoutJson(entry.layout)))
        }
        return JSONObject().put("format", "soul-keyboard-layouts").put("version", 1).put("layouts", array).toString(2)
            .also { require(it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Export is too large" } }
    }
    fun read(input: InputStream): List<SharedLayout> {
        val bytes = com.example.myapplication.suggestions.DictionaryFiles.readLimited(input, MAX_BYTES)
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        return decode(text)
    }
    fun decode(text: String): List<SharedLayout> {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "File is too large" }
        val root = JSONObject(text)
        require(root.getString("format") == "soul-keyboard-layouts" && root.getInt("version") == 1) { "Unsupported layout file version" }
        val array = root.getJSONArray("layouts")
        require(array.length() in 1..64) { "Invalid number of layouts" }
        val result = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            SharedLayout(item.getString("name"), if (item.isNull("language")) null else item.getString("language"),
                item.getString("kind"), parseLayout(item.getJSONObject("layout"))).also(::validate)
        }
        require(result.filter { it.kind != "letters" }.map { it.kind }.distinct().size == result.count { it.kind != "letters" }) { "Duplicate shared pages" }
        return result
    }
    private fun validate(entry: SharedLayout) {
        require(entry.title.isNotBlank() && entry.title.length <= 40) { "Invalid layout name" }
        require(entry.kind in listOf("letters", "numbers", "emoji")) { "Unknown layout kind" }
        if (entry.kind == "letters") require(KeyboardLanguages.all.any { it.id == entry.language }) { "Unsupported or missing layout language" }
        else require(entry.language == null) { "Shared pages must not have a language" }
        require(entry.layout.validate() == null) { entry.layout.validate().orEmpty() }
    }
    fun layoutJson(layout: KeyboardLayout): JSONObject {
        val keys = JSONArray()
        fun action(action: KeyAction) = JSONObject().put("type", action.type.name).put("text", action.text)
        layout.keys.forEach { k -> keys.put(JSONObject().put("id", k.id).put("label", k.label)
            .put("tap", action(k.tap)).put("up", action(k.up)).put("down", action(k.down))
            .put("x", k.x.toDouble()).put("y", k.y.toDouble()).put("width", k.width.toDouble()).put("height", k.height.toDouble())) }
        val rows = JSONArray()
        layout.rowGrids.forEach { (index, row) ->
            rows.put(JSONObject().put("index", index).put("cells", row.cells).put("offset", row.offset.toDouble()).put("fromRight", row.fromRight))
        }
        return JSONObject().put("shortcutVersion", 3).put("gridVersion", 2).put("columns", layout.columns.toDouble()).put("rows", layout.rows.toDouble()).put("keys", keys).put("rowGrids", rows)
    }
    internal fun parseLayout(json: JSONObject, allowEmpty: Boolean = false): KeyboardLayout {
        val keys = json.getJSONArray("keys"); require(keys.length() in (if (allowEmpty) 0 else 1)..120)
        fun action(obj: JSONObject) = KeyAction(ActionType.valueOf(obj.getString("type")), obj.getString("text"))
        val values = (0 until keys.length()).map { index -> val key = keys.getJSONObject(index)
            KeySpec(key.getString("id").also { require(it.isNotBlank() && it.length <= 100) }, key.getString("label"),
                action(key.getJSONObject("tap")), action(key.getJSONObject("up")), action(key.getJSONObject("down")),
                key.getDouble("x").toFloat(), key.getDouble("y").toFloat(), key.getDouble("width").toFloat(), key.getDouble("height").toFloat())
        }
        val rows = json.getJSONArray("rowGrids"); require(rows.length() <= 10)
        val grids = (0 until rows.length()).map { index -> val row = rows.getJSONObject(index)
            row.getInt("index") to RowGrid(row.getInt("cells"), row.getDouble("offset").toFloat(), row.getBoolean("fromRight"))
        }
        require(grids.map { it.first }.distinct().size == grids.size)
        return KeyboardLayout(json.getDouble("columns").toFloat(), json.getDouble("rows").toFloat(), values, grids.toMap())
    }
}
