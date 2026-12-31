package com.example.myapplication.settings

import android.content.Context
import android.content.SharedPreferences
import com.example.myapplication.clipboard.ClipboardHistory
import com.example.myapplication.suggestions.DictionaryFiles
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.InputStream
import java.nio.ByteBuffer

/** The backup preserves preference types and layout IDs, including the active layout and drafts. */
internal object SettingsBackup {
    private const val FORMAT = "soul-keyboard-backup"
    private const val VERSION = 1
    private const val MAX_BYTES = 16 * 1024 * 1024

    private val keyboard = "soul_keyboard"
    private val studio = "soul_layout_studio"
    private val emoji = "soul_emoji"
    private val dictionaries = "soul_dictionary_bundles"
    private val clipboard = "clipboard_history"
    private val sections = setOf(keyboard, studio, emoji, dictionaries, clipboard)
    private val emojiKeys = setOf("automatic", "page", "pagePosition", "pageOffset", "recent")

    class Snapshot internal constructor(internal val values: Map<String, Map<String, Any>>) {
        val includesClipboard get() = clipboard in values
    }

    private fun prefs(context: Context, section: String) =
        context.getSharedPreferences(section, Context.MODE_PRIVATE)

    private fun portable(section: String, key: String): Boolean = when (section) {
        emoji -> key in emojiKeys
        clipboard -> key == "items"
        keyboard -> key !in setOf("dictionary_revision", "translationRetired")
        else -> true
    }

    fun encode(context: Context, includeClipboard: Boolean): ByteArray {
        if (includeClipboard) ClipboardHistory(context).records()
        val data = JSONObject()
        sections.filter { it != clipboard || includeClipboard }.forEach { section ->
            val entries = JSONObject()
            prefs(context, section).all.toSortedMap().forEach { (key, value) ->
                if (value != null && portable(section, key)) entries.put(key, encodeValue(value))
            }
            data.put(section, entries)
        }
        return JSONObject().put("format", FORMAT).put("version", VERSION).put("preferences", data)
            .toString(2).toByteArray(Charsets.UTF_8).also { require(it.size <= MAX_BYTES) }
    }

    fun read(input: InputStream): Snapshot {
        val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(DictionaryFiles.readLimited(input, MAX_BYTES))).toString()
        val tokens = JSONTokener(text)
        val root = tokens.nextValue() as? JSONObject ?: error("Invalid backup")
        require(tokens.nextClean() == '\u0000')
        require(root.opt("format") == FORMAT && root.opt("version") == VERSION)
        val data = root.getJSONObject("preferences")
        require(data.keys().asSequence().all { it in sections })
        require(data.has(keyboard) && data.has(studio))

        return Snapshot(data.keys().asSequence().associateWith { section ->
            val entries = data.getJSONObject(section)
            entries.keys().asSequence().associateWith { key ->
                require(key.isNotBlank() && key.length <= 512 && portable(section, key))
                val entry = entries.getJSONObject(key)
                val value = decodeValue(entry)
                validateKnownValue(section, key, value)
                value
            }
        })
    }

    @Synchronized
    fun restore(context: Context, snapshot: Snapshot) {
        val changes = snapshot.values.entries.sortedBy { it.key == keyboard }.map { (section, values) ->
            val prefs = prefs(context, section)
            val original = prefs.all.filter { (key, _) -> portable(section, key) }.mapValues { checkNotNull(it.value) }
            val types = original.mapValues { encodeValue(it.value).getString("type") }
            values.forEach { (key, value) ->
                require(key !in types || types[key] == encodeValue(value).getString("type"))
            }
            Triple(prefs, original, values)
        }
        val applied = mutableListOf<Triple<SharedPreferences, Map<String, Any>, Map<String, Any>>>()
        try {
            for (change in changes) {
                applied.add(change)
                val (prefs, original, values) = change
                check(write(prefs, original.keys, values))
            }
        } catch (failure: Exception) {
            applied.asReversed().forEach { (prefs, original, values) ->
                runCatching { check(write(prefs, values.keys, original)) }.exceptionOrNull()?.let(failure::addSuppressed)
            }
            throw failure
        }
        if (snapshot.includesClipboard) ClipboardHistory(context).records()
    }

    private fun write(prefs: SharedPreferences, oldKeys: Set<String>, values: Map<String, Any>): Boolean {
        val editor = prefs.edit()
        (oldKeys - values.keys).forEach(editor::remove)
        values.forEach { (key, value) ->
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is String -> editor.putString(key, value)
                is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
                else -> error("Unknown preference type")
            }
        }
        return editor.commit()
    }

    private fun encodeValue(value: Any): JSONObject {
        val (type, encoded) = when (value) {
            is Boolean -> "boolean" to value
            is Int -> "int" to value
            is Long -> "long" to value.toString()
            is Float -> "float" to value.toString()
            is String -> "string" to value
            is Set<*> -> "set" to JSONArray(value.map { it as String }.sorted())
            else -> error("Unknown preference type")
        }
        return JSONObject().put("type", type).put("value", encoded)
    }

    private fun decodeValue(entry: JSONObject): Any {
        val value = entry.get("value")
        return when (entry.getString("type")) {
            "boolean" -> value as Boolean
            "int" -> value as Int
            "long" -> (value as String).toLong()
            "float" -> (value as String).toFloat().also { require(it.isFinite()) }
            "string" -> value as String
            "set" -> (value as JSONArray).let { array -> (0 until array.length()).map { array.get(it) as String }.toSet() }
            else -> error("Unknown preference type")
        }
    }

    private fun validateKnownValue(section: String, key: String, value: Any) {
        val expected = when (section) {
            keyboard -> when {
                key in keyboardBooleans -> "boolean"
                key in keyboardInts || key.startsWith("color_") -> "int"
                key in keyboardStrings || layoutPrefixes.any(key::startsWith) -> "string"
                key in setOf("enabledLanguages", "enabledLayouts") -> "set"
                else -> null
            }
            studio -> when {
                key == "trayPage" -> "int"
                key in setOf("open", "selected") || key.startsWith("draft_") -> "string"
                else -> null
            }
            emoji -> when (key) {
                "automatic" -> "boolean"
                "pagePosition", "pageOffset" -> "int"
                else -> "string"
            }
            dictionaries -> if (key.startsWith("disabled_")) "boolean" else null
            clipboard -> "string"
            else -> null
        }
        require(expected == null || encodeValue(value).getString("type") == expected)
        if (section == studio && key.startsWith("draft_")) {
            val draft = JSONObject(value as String)
            require(draft.get("title") is String && draft.get("language") is String)
            LayoutTransfer.parseLayout(draft.getJSONObject("layout"), allowEmpty = true)
        }
        if (section == keyboard && layoutPrefixes.dropLast(1).any(key::startsWith)) {
            val layout = JSONObject(value as String)
            layout.getJSONArray("keys")
            require(layout.getDouble("columns").isFinite() && layout.getDouble("rows").isFinite())
        }
        if ((section == keyboard && key in setOf("profiles", "customThemes", "zones")) || section == clipboard) {
            JSONArray(value as String)
        }
    }

    private val layoutPrefixes = listOf("layout_", "archived_layout_", "activeLayout_")
    private val keyboardBooleans = setOf(
        "animateGradient", "bundledSuggestions23", "defaultsV14", "defaultsV15", "feedbackDefault36", "fixedBuiltins30", "gestureDefaultRepair22",
        "hideLetterControls", "layoutSelection31", "legacyThemeTileV1", "sentenceTranslation", "showZones", "soulTranslation",
        "spaceSwipeDefaults37", "splitZones", "suggestions", "themeDefaults39", "zoneColorsDefaultV2", "zoneFeedback",
    )
    private val keyboardInts = setOf(
        "bottomGapDefaultVersion", "bottomGapQuarters", "columns", "defaultsV13", "feedbackMillis",
        "gestureDefaultsVersion", "highlightOpacity", "keyOpacity", "landscapeHeight", "landscapeHeightPercent",
        "portraitHeight", "portraitHeightPercent", "portraitWidth", "soundVolume", "suggestionHeight",
        "suggestionSize", "swipeDistance", "theme", "vibrationStrength", "zoneColor",
    )
    private val keyboardStrings = setOf(
        "appThemeChoice", "customThemes", "landscapeOneHand", "language", "portraitOneHand", "profiles",
        "selectedLayout", "selectedThemeTile", "spaceSwipes", "highlightStyle", "themeName", "translateSource", "translateTarget", "soulSource", "soulTarget", "zones",
    )
}
