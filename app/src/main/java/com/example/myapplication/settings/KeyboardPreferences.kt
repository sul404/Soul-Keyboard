package com.example.myapplication.settings
import android.content.Context
import android.content.SharedPreferences
import com.example.myapplication.keyboard.*
import org.json.JSONArray
import org.json.JSONObject

const val DEFAULT_KEY_FEEDBACK_MILLIS = 200
const val DEFAULT_KEY_OPACITY = 25
const val DEFAULT_HIGHLIGHT_OPACITY = 60

data class KeyboardOptions(
    val theme: Int = 0, val portraitHeight: Int = 40, val landscapeHeight: Int = 60,
    val portraitWidth: Int = 100, val suggestionSize: Int = 16, val suggestionHeight: Int = 35,
    val suggestions: Boolean = true, val columns: Int = 2, val splitZones: Boolean = true,
    val swipeDistance: Int = 24,
    val zones: List<ZoneActions> = defaultZones(2, true),
    val bottomGapQuarters: Int = 2,
    val colors: KeyboardTheme = SoulThemes.default.colors,
    val feedbackMillis: Int = DEFAULT_KEY_FEEDBACK_MILLIS,
    val keyOpacity: Int = DEFAULT_KEY_OPACITY,
    val soundVolume: Int = 0,
    val vibrationStrength: Int = 44,
    val showZones: Boolean = true,
    val zoneColor: Int = SoulThemes.default.zone,
    val oneHand: String = "off",
    val highlightOpacity: Int = DEFAULT_HIGHLIGHT_OPACITY,
    val hideLetterControls: Boolean = false,
    val zoneFeedback: Boolean = true,
    val portraitOneHand: String = "off",
    val animateGradient: Boolean = false,
    val spaceSwipes: ZoneActions = defaultSpaceSwipes(),
    val highlightStyle: KeyHighlightStyle = KeyHighlightStyle.FILL,
)
data class LayoutProfile(val id: String, val title: String, val language: String)

class KeyboardPreferences(private val context: Context) {
    val prefs = context.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE)
    init {
        if (!prefs.getBoolean("fixedBuiltins30", false)) {
            val all = profiles().toMutableList()
            val edit = prefs.edit()
            KeyboardLanguages.all.forEach { language ->
                prefs.getString("layout_" + language.id, null)?.let { raw ->
                    val id = "custom_" + java.util.UUID.randomUUID()
                    all.add(LayoutProfile(id, language.title + " (saved)", language.id))
                    edit.putString("layout_" + id, raw).remove("layout_" + language.id)
                    if (prefs.getString("activeLayout_" + language.id, language.id) == language.id)
                        edit.putString("activeLayout_" + language.id, id)
                }
            }
            val array = JSONArray()
            all.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("language", it.language)) }
            edit.putString("profiles", array.toString()).putBoolean("fixedBuiltins30", true).apply()
        }
    }
    init {
        if (!prefs.getBoolean("layoutSelection31", false)) {
            val drafts = LayoutDraftStore(context)
            val generated = profiles().filter { it.title == KeyboardLanguages.get(it.language).title + " (saved)" && drafts.read(it.id) == null }
            val edit = prefs.edit()
            // Archive the automatic migration copies, not user-created layouts or edited drafts.
            generated.forEach { profile ->
                prefs.getString("layout_" + profile.id, null)?.let { edit.putString("archived_layout_" + profile.id, it) }
                edit.remove("activeLayout_" + profile.language)
            }
            val remaining = profiles().filterNot { it in generated }
            saveProfiles(remaining)
            val enabled = prefs.getStringSet("enabledLanguages", setOf("en", "ar")).orEmpty().map { language ->
                prefs.getString("activeLayout_" + language, language)?.takeIf { id -> remaining.any { it.id == id } } ?: language
            }.toSet().ifEmpty { setOf("en") }
            edit.putStringSet("enabledLayouts", enabled).remove("hideLetterControls").putBoolean("layoutSelection31", true).apply()
        }
    }
    fun load(): KeyboardOptions {
        if (!prefs.getBoolean("bundledSuggestions23", false)) {
            prefs.edit().putBoolean("bundledSuggestions23", true).putBoolean("suggestions", true).apply()
        }
        if (!prefs.contains("soundVolume")) prefs.edit().putInt("soundVolume", 0).apply()
        if (!prefs.contains("vibrationStrength")) prefs.edit().putInt("vibrationStrength", 44).apply()
        if (!prefs.getBoolean("defaultsV15", false)) {
            val edit = prefs.edit().putBoolean("defaultsV15", true)
            if (prefs.getInt("feedbackMillis", DEFAULT_KEY_FEEDBACK_MILLIS) == 1500) edit.putInt("feedbackMillis", DEFAULT_KEY_FEEDBACK_MILLIS)
            edit.apply()
        }
        if (!prefs.getBoolean("feedbackDefault36", false)) {
            val edit = prefs.edit().putBoolean("feedbackDefault36", true)
            // Older installs stored their 500 ms default as if it were a chosen value.
            if (prefs.getInt("feedbackMillis", DEFAULT_KEY_FEEDBACK_MILLIS) == 500) {
                edit.putInt("feedbackMillis", DEFAULT_KEY_FEEDBACK_MILLIS)
            }
            edit.apply()
        }
        if (!prefs.getBoolean("defaultsV14", false)) {
            prefs.edit().putBoolean("defaultsV14", true).remove("minimal").remove("oneHand")
                .putString("landscapeOneHand", "off").putBoolean("suggestions", true)
                .putInt("suggestionHeight", (prefs.getInt("suggestionHeight", 44) * .8f).toInt().coerceIn(28, 80))
                .putInt("suggestionSize", (prefs.getInt("suggestionSize", 18) * .9f).toInt().coerceIn(12, 30)).apply()
        }
        if (prefs.getInt("defaultsV13", 0) == 0) {
            val edit = prefs.edit().putInt("defaultsV13", 1).remove("translationEnabled").remove("translation_revision")
            if (prefs.getString("themeName", "Custom").orEmpty().let { it == "Custom" || it.matches(Regex("Personal( [0-9]+)?")) }) {
                val theme = SoulThemes.default
                edit.putThemeColors(theme.colors, theme.zone).putString("selectedThemeTile", "preset:" + theme.name)
            }
            val list = runCatching { JSONArray(prefs.getString("customThemes", "[]")) }.getOrDefault(JSONArray())
            val kept = JSONArray()
            for (i in 0 until list.length()) if (!runCatching { JSONObject(list.getString(i)).getString("name").matches(Regex("Personal( [0-9]+)?")) }.getOrDefault(false)) kept.put(list.getString(i))
            edit.putString("customThemes", kept.toString()).putBoolean("legacyThemeTileV1", true)
            if (prefs.getInt("portraitHeight", 240) == 250) edit.putInt("portraitHeight", 240)
            if (prefs.getInt("landscapeHeight", 180) == 250) edit.putInt("landscapeHeight", 180)
            edit.apply()
        }
        migrateThemeDefaults()
        if (prefs.getInt("bottomGapDefaultVersion", 0) < 2) {
            val editor = prefs.edit().putInt("bottomGapDefaultVersion", 2)
            if (prefs.getInt("bottomGapQuarters", 2) == 4) editor.putInt("bottomGapQuarters", 2)
            editor.apply()
        }
        if (!prefs.getBoolean("zoneColorsDefaultV2", false)) {
            prefs.edit().putBoolean("zoneColorsDefaultV2", true).putBoolean("showZones", true).apply()
        }
        val columns = prefs.getInt("columns", 2).coerceIn(1, 4)
        var split = prefs.getBoolean("splitZones", !prefs.contains("zones"))
        val defaults = defaultZones(columns, split)
        var zones = runCatching {
            val values = JSONArray(prefs.getString("zones", "[]"))
            defaults.mapIndexed { i, fallback ->
                values.optJSONObject(i)?.let {
                    ZoneActions(readAction(it.optJSONObject("left")), readAction(it.optJSONObject("right")))
                } ?: fallback
            }
        }.getOrDefault(defaults)
        // Repair only the recognized historical default with reversed upper zones.
        // Never replace a user's arbitrary assignments during an app update.
        if (columns == 2 && split && zones.size == 4) {
            val historical = defaultZones(2, true).toMutableList().apply {
                this[2] = oldLowerLeftZone
                this[0] = ZoneActions(KeyAction(ActionType.UNDO), KeyAction(ActionType.REDO))
                this[1] = ZoneActions(KeyAction(ActionType.ONE_HAND_LEFT), KeyAction(ActionType.ONE_HAND_RIGHT))
            }
            if (!prefs.getBoolean("gestureDefaultRepair22", false) && zones == historical) {
                zones = defaultZones(2, true)
                val values = JSONArray()
                zones.forEach { values.put(JSONObject().put("left", actionJson(it.left)).put("right", actionJson(it.right))) }
                prefs.edit().putString("zones", values.toString()).apply()
            }
        }
        if (!prefs.getBoolean("gestureDefaultRepair22", false)) prefs.edit().putBoolean("gestureDefaultRepair22", true).apply()
        if (!prefs.getBoolean("spaceSwipeDefaults37", false)) {
            val editor = prefs.edit().putBoolean("spaceSwipeDefaults37", true)
            if (split && zones.getOrNull(columns) == oldLowerLeftZone) {
                zones = zones.toMutableList().apply { this[columns] = lowerLeftZone }
                editor.putString("zones", zonesJson(zones).toString())
            }
            editor.apply()
        }
        // Saved gestures belong to the user. Only missing entries use current defaults.
        if (!prefs.contains("portraitHeightPercent")) {
            val config = context.resources.configuration
            val longSide = maxOf(config.screenHeightDp, config.screenWidthDp)
            val shortSide = minOf(config.screenHeightDp, config.screenWidthDp)
            val gap = prefs.getInt("bottomGapQuarters", 2)
            val bar = prefs.getInt("suggestionHeight", 35)
            fun percent(key: String, fallback: Int, screen: Int): Int {
                val total = prefs.getInt(key, fallback) * (1f + gap / 16f) + bar
                return (total * 100f / screen.coerceAtLeast(1)).toInt().coerceIn(20, 100)
            }
            prefs.edit().putInt("portraitHeightPercent", percent("portraitHeight", 240, longSide))
                .putInt("landscapeHeightPercent", percent("landscapeHeight", 180, shortSide)).apply()
        }
        val defaultTheme = SoulThemes.default
        val defaultColors = defaultTheme.colors
        val pressed = prefs.getInt("color_pressed", defaultColors.pressed)
        return KeyboardOptions(
            prefs.getInt("theme", 0).coerceIn(0, 3),
            prefs.getInt("portraitHeightPercent", 40).coerceIn(20, 100),
            prefs.getInt("landscapeHeightPercent", 60).coerceIn(20, 100),
            prefs.getInt("portraitWidth", 100).coerceIn(60, 100),
            prefs.getInt("suggestionSize", 16).coerceIn(12, 30),
            prefs.getInt("suggestionHeight", 35).coerceIn(28, 80),
            prefs.getBoolean("suggestions", true), columns, split,
            prefs.getInt("swipeDistance", 24).coerceIn(12, 60), zones, prefs.getInt("bottomGapQuarters", 2).coerceIn(0, 8),
            KeyboardTheme(name = prefs.getString("themeName", defaultColors.name) ?: defaultColors.name,
                background = prefs.getInt("color_background", defaultColors.background),
                key = prefs.getInt("color_key", defaultColors.key), text = prefs.getInt("color_text", defaultColors.text),
                accent = prefs.getInt("color_secondary", defaultColors.accent), suggestions = prefs.getInt("color_suggestions", defaultColors.suggestions),
                pressed = pressed, invertedText = prefs.getInt("color_inverted", defaultColors.invertedText),
                fadeColor = prefs.getInt("color_fade", pressed)),
            prefs.getInt("feedbackMillis", DEFAULT_KEY_FEEDBACK_MILLIS).coerceIn(0, 3000),
            prefs.getInt("keyOpacity", DEFAULT_KEY_OPACITY).coerceIn(0, 100), prefs.getInt("soundVolume", 0).coerceIn(0,100), prefs.getInt("vibrationStrength", 44).coerceIn(0,100), prefs.getBoolean("showZones", true), prefs.getInt("zoneColor", defaultTheme.zone),
            prefs.getString("landscapeOneHand", "off").takeIf { it in listOf("off", "left", "right") } ?: "off", prefs.getInt("highlightOpacity", DEFAULT_HIGHLIGHT_OPACITY).coerceIn(0, 100), prefs.getBoolean("hideLetterControls", false), prefs.getBoolean("zoneFeedback", true), prefs.getString("portraitOneHand", "off").takeIf { it in listOf("off", "left", "right") } ?: "off",
            prefs.getBoolean("animateGradient", false), runCatching {
                val json = JSONObject(prefs.getString("spaceSwipes", null) ?: return@runCatching defaultSpaceSwipes())
                ZoneActions(readAction(json.getJSONObject("left")), readAction(json.getJSONObject("right")))
            }.getOrDefault(defaultSpaceSwipes()),
            KeyHighlightStyle.entries.firstOrNull { it.name == prefs.getString("highlightStyle", null) } ?: KeyHighlightStyle.FILL)
    }
    private fun zoneJson(zone: ZoneActions) = JSONObject().put("left", actionJson(zone.left)).put("right", actionJson(zone.right))
    private fun zonesJson(zones: List<ZoneActions>) = JSONArray().also { array -> zones.forEach { array.put(zoneJson(it)) } }

    private fun migrateThemeDefaults() {
        if (prefs.getBoolean("themeDefaults39", false)) return
        val edit = prefs.edit().putBoolean("themeDefaults39", true)
        val selection = prefs.getString("selectedThemeTile", null)
        val name = prefs.getString("themeName", "Pure Black")
        if (selection == "preset:$name" || selection == null && name == "Pure Black") {
            val theme = SoulThemes.presets.firstOrNull { it.name == name } ?: SoulThemes.default
            edit.putThemeColors(theme.colors, theme.zone).putString("selectedThemeTile", "preset:" + theme.name)
            if (prefs.getInt("keyOpacity", 50) == 50) edit.putInt("keyOpacity", DEFAULT_KEY_OPACITY)
            if (prefs.getInt("highlightOpacity", 100) == 100) edit.putInt("highlightOpacity", DEFAULT_HIGHLIGHT_OPACITY)
        }
        edit.apply()
    }

    private fun SharedPreferences.Editor.putThemeColors(colors: KeyboardTheme, gradient: Int): SharedPreferences.Editor =
        putString("themeName", colors.name).putInt("color_background", colors.background).putInt("color_key", colors.key)
            .putInt("color_text", colors.text).putInt("color_secondary", colors.accent)
            .putInt("color_suggestions", colors.suggestions).putInt("color_pressed", colors.pressed)
            .putInt("color_fade", colors.fadeColor).putInt("color_inverted", colors.invertedText).putInt("zoneColor", gradient)

    fun save(options: KeyboardOptions) {
        prefs.edit().putString("portraitOneHand", options.portraitOneHand).putBoolean("zoneFeedback", options.zoneFeedback).putBoolean("hideLetterControls", options.hideLetterControls).putInt("highlightOpacity", options.highlightOpacity).putString("highlightStyle", options.highlightStyle.name).putString("landscapeOneHand", options.oneHand).putInt("bottomGapDefaultVersion", 2).remove("theme").putInt("keyOpacity", options.keyOpacity)
            .putInt("gestureDefaultsVersion", 2).putBoolean("showZones", options.showZones).putBoolean("animateGradient", options.animateGradient)
            .putThemeColors(options.colors, options.zoneColor).putBoolean("themeDefaults39", true)
            .putInt("soundVolume", options.soundVolume).putInt("vibrationStrength", options.vibrationStrength)
            .putInt("feedbackMillis", options.feedbackMillis).putBoolean("feedbackDefault36", true)
            .putInt("portraitHeightPercent", options.portraitHeight).putInt("landscapeHeightPercent", options.landscapeHeight)
            .putInt("portraitWidth", options.portraitWidth).putInt("suggestionSize", options.suggestionSize)
            .putInt("suggestionHeight", options.suggestionHeight).putBoolean("suggestions", options.suggestions)
            .putInt("columns", options.columns).putBoolean("splitZones", options.splitZones)
            .remove("doubleSwipeMs").putInt("swipeDistance", options.swipeDistance)
            .putInt("bottomGapQuarters", options.bottomGapQuarters).putString("zones", zonesJson(options.zones).toString())
            .putString("spaceSwipes", zoneJson(options.spaceSwipes).toString()).putBoolean("spaceSwipeDefaults37", true).apply()
    }
    fun layout(name: String): KeyboardLayout {
        if (KeyboardLanguages.all.any { it.id == name }) return DefaultKeyboardLayouts.get(name)
        return runCatching {
        val text = prefs.getString("layout_" + name, null) ?: return DefaultKeyboardLayouts.get(layoutLanguage(name))
        val json = JSONObject(text)
        val values = json.getJSONArray("keys")
        val keys = (0 until values.length()).map { i ->
            val k = values.getJSONObject(i)
            KeySpec(k.getString("id"), k.getString("label"), readAction(k.optJSONObject("tap")),
                readAction(k.optJSONObject("up")), readAction(k.optJSONObject("down")),
                k.getDouble("x").toFloat(), k.getDouble("y").toFloat(),
                k.getDouble("width").toFloat(), k.getDouble("height").toFloat())
        }
        val grids = json.optJSONArray("rowGrids") ?: JSONArray()
        val rows = (0 until grids.length()).associate { i ->
            val row = grids.getJSONObject(i)
            row.getInt("index") to RowGrid(row.getInt("cells"), row.getDouble("offset").toFloat(), row.optBoolean("fromRight"))
        }
        var value = KeyboardLayout(json.getDouble("columns").toFloat(), json.getDouble("rows").toFloat(), keys, rows)
        if (json.optInt("shortcutVersion") < 1) {
            value = value.copy(keys = value.keys.map(DefaultShortcuts::apply))
        }
        if (json.optInt("shortcutVersion") < 2) {
            value = value.copy(keys = value.keys.map { key ->
                when {
                    key.tap.type == ActionType.ENTER && key.up.type == ActionType.CLIPBOARD && key.down.type == ActionType.SELECT_ALL ->
                        key.copy(up = KeyAction(ActionType.SELECT_ALL), down = KeyAction())
                    key.y == value.rows - 1 && key.tap == KeyAction.text(".") && key.up.type == ActionType.PASTE && key.down.type == ActionType.COPY ->
                        key.copy(label = "Clipboard", tap = KeyAction(ActionType.CLIPBOARD))
                    else -> key
                }
            })
        }
        if (json.optInt("shortcutVersion") < 3) value = value.copy(keys = value.keys.map { key ->
            when {
                key.tap.type == ActionType.LANGUAGE && key.up.type == ActionType.SETTINGS -> key.copy(up = KeyAction(ActionType.EMOJI))
                key.tap.type in listOf(ActionType.NUMPAD, ActionType.LETTERS) && key.up.type == ActionType.EMOJI -> key.copy(up = KeyAction(ActionType.SETTINGS))
                else -> key
            }
        })
        if (json.optInt("gridVersion") < 2 && layoutLanguage(name) == "ar") value = DefaultKeyboardLayouts.arabicMarks(value)
        if (json.optInt("gridVersion") < 1) GridEditing.migrate(value).also {
            // Keep the original JSON available if a user needs to recover an old layout.
            if (!prefs.contains("layout_legacy_" + name)) prefs.edit().putString("layout_legacy_" + name, text).apply()
            saveLayout(name, it)
        } else value.also { require(it.validate() == null); if (json.optInt("shortcutVersion") < 3) saveLayout(name, it) }
    }.getOrElse { DefaultKeyboardLayouts.get(layoutLanguage(name)) }
    }
    fun saveLayout(name: String, layout: KeyboardLayout) {
        require(KeyboardLanguages.all.none { it.id == name }) { "Built-in layouts are read-only" }
        require(layout.validate() == null) { layout.validate().orEmpty() }
        val keys = JSONArray()
        layout.keys.forEach { k -> keys.put(JSONObject().put("id", k.id).put("label", k.label)
            .put("tap", actionJson(k.tap)).put("up", actionJson(k.up)).put("down", actionJson(k.down))
            .put("x", k.x.toDouble()).put("y", k.y.toDouble())
            .put("width", k.width.toDouble()).put("height", k.height.toDouble())) }
        val rowGrids = JSONArray()
        layout.rowGrids.forEach { (index, row) -> rowGrids.put(JSONObject().put("index", index)
            .put("cells", row.cells).put("offset", row.offset.toDouble()).put("fromRight", row.fromRight)) }
        prefs.edit().putString("layout_" + name, JSONObject().put("shortcutVersion", 3).put("gridVersion", 2).put("rowGrids", rowGrids).put("columns", layout.columns.toDouble())
            .put("rows", layout.rows.toDouble()).put("keys", keys).toString()).apply()
    }
    fun displayLayout(name: String, hideControls: Boolean = false): KeyboardLayout = layout(name)
    fun resetLayout(name: String) { prefs.edit().remove("layout_" + name).apply() }
    fun enabledLayouts(): List<String> {
        val ids = profiles().map { it.id } + KeyboardLanguages.all.map { it.id }
        val enabled = prefs.getStringSet("enabledLayouts", setOf("en", "ar")).orEmpty()
        return ids.filter { it in enabled }.ifEmpty { listOf("en") }
    }
    fun setLayoutEnabled(id: String, enabled: Boolean) {
        val values = enabledLayouts().toMutableSet()
        if (enabled) values.add(id) else values.remove(id)
        if (values.isNotEmpty()) prefs.edit().putStringSet("enabledLayouts", values).apply()
    }
    fun enabledLanguages(): List<String> = enabledLayouts().map(::layoutLanguage).distinct()
    fun language(): String = prefs.getString("language", "en").takeIf { it in enabledLanguages() } ?: enabledLanguages().first()
    fun nextLanguage(current: String, forward: Boolean = true): String {
        val values = enabledLayouts()
        val index = values.indexOf(activeLayout(current)).coerceAtLeast(0)
        val next = values[(index + values.size + if (forward) 1 else -1) % values.size]
        prefs.edit().putString("selectedLayout", next).putString("language", layoutLanguage(next)).apply()
        return layoutLanguage(next)
    }
    fun setLanguage(language: String) { prefs.edit().putString("language", language).apply() }
    fun profiles(): List<LayoutProfile> = runCatching {
        val array = JSONArray(prefs.getString("profiles", "[]"))
        (0 until array.length()).map { array.getJSONObject(it).let { obj ->
            LayoutProfile(obj.getString("id"), obj.getString("title"), obj.getString("language"))
        } }
    }.getOrDefault(emptyList())
    fun layoutLanguage(id: String) = profiles().firstOrNull { it.id == id }?.language ?: id
    fun activeLayout(language: String): String {
        val enabled = enabledLayouts()
        return prefs.getString("selectedLayout", null)?.takeIf { it in enabled && layoutLanguage(it) == language }
            ?: enabled.firstOrNull { layoutLanguage(it) == language } ?: enabled.first()
    }
    fun useLayout(id: String) {
        require(KeyboardLanguages.all.any { it.id == layoutLanguage(id) })
        setLayoutEnabled(id, true)
        prefs.edit().putString("selectedLayout", id).putString("language", layoutLanguage(id)).apply()
    }
    fun createLayout(title: String, language: String): LayoutProfile {
        require(title.isNotBlank() && title.length <= 40 && KeyboardLanguages.all.any { it.id == language })
        val profile = LayoutProfile("custom_" + java.util.UUID.randomUUID(), title.trim(), language)
        saveProfiles(profiles() + profile)
        saveLayout(profile.id, DefaultKeyboardLayouts.get(language))
        useLayout(profile.id)
        return profile
    }
    fun deleteLayout(id: String) {
        val profile = profiles().firstOrNull { it.id == id } ?: return
        if (activeLayout(profile.language) == id) prefs.edit().remove("activeLayout_" + profile.language).apply()
        saveProfiles(profiles().filterNot { it.id == id })
        prefs.edit().remove("layout_" + id).remove("layout_legacy_" + id).apply()
    }
    fun shareLayout(id: String): SharedLayout {
        val shared = id in listOf("numbers", "emoji")
        val profile = profiles().firstOrNull { it.id == id }
        return SharedLayout(profile?.title ?: when (id) { "numbers" -> "Numbers"; "emoji" -> "Compact emoji"; else -> KeyboardLanguages.get(id).title },
            if (shared) null else layoutLanguage(id), if (shared) id else "letters", layout(id))
    }
    fun importLayouts(values: List<SharedLayout>): List<LayoutProfile> {
        // Validate the complete package before committing any preference changes.
        LayoutTransfer.decode(LayoutTransfer.encode(values))
        val added = values.filter { it.kind == "letters" }.map { entry ->
            LayoutProfile("custom_" + java.util.UUID.randomUUID(), entry.title, entry.language!!)
        }
        val allProfiles = profiles() + added
        val array = JSONArray()
        allProfiles.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("language", it.language)) }
        val editor = prefs.edit().putString("profiles", array.toString())
        var letter = 0
        values.forEach { entry ->
            val id = if (entry.kind == "letters") added[letter++].id else entry.kind
            if (entry.kind != "letters") prefs.getString("layout_" + id, null)?.let { editor.putString("layout_before_import_" + id, it) }
            editor.putString("layout_" + id, LayoutTransfer.layoutJson(entry.layout).toString())
        }
        editor.apply()
        return added
    }
    fun publishDraft(id: String, title: String, language: String, layout: KeyboardLayout) {
        require(id.startsWith("custom_") && title.isNotBlank() && title.length <= 40)
        require(KeyboardLanguages.all.any { it.id == language })
        saveLayout(id, layout)
        saveProfiles(profiles().filterNot { it.id == id } + LayoutProfile(id, title, language))
        useLayout(id)
    }
    private fun saveProfiles(values: List<LayoutProfile>) {
        val array = JSONArray()
        values.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("language", it.language)) }
        prefs.edit().putString("profiles", array.toString()).apply()
    }
    private fun actionJson(action: KeyAction) = JSONObject().put("type", action.type.name).put("text", action.text)
    private fun readAction(json: JSONObject?): KeyAction = runCatching {
        KeyAction(ActionType.valueOf(json?.optString("type") ?: "NONE"), json?.optString("text").orEmpty())
    }.getOrDefault(KeyAction())
}


