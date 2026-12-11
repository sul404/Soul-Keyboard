package com.example.myapplication.settings

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.myapplication.keyboard.KeyboardTheme
import org.json.JSONObject
import org.json.JSONArray

/** Portable themes contain only visual settings, never layouts or personal data. */
object SoulThemes {
    data class Theme(val name: String, val colors: KeyboardTheme, val zone: Int,
        val opacity: Int = DEFAULT_KEY_OPACITY, val highlight: Int = DEFAULT_HIGHLIGHT_OPACITY, val zoneFeedback: Boolean = true) {
        fun apply(options: KeyboardOptions) = options.copy(colors = colors, zoneColor = zone,
            keyOpacity = opacity, highlightOpacity = highlight, zoneFeedback = zoneFeedback)
    }
    private fun preset(name: String, bg: String, key: String, text: String, secondary: String, press: String, inverse: String, zone: String): Theme {
        fun c(hex: String) = AndroidColor.parseColor("#" + hex)
        return Theme(name, KeyboardTheme(name, c(bg), c(key), c(text), c(secondary), c(text), c(press), c(inverse), c(press)), c(zone))
    }
    val presets = listOf(
        preset("Inkwell", "040711", "182338", "EDF3FF", "AABAD9", "6688BC", "071125", "0B1428"),
        preset("Deep Turquoise", "062C2D", "154343", "ECFAF8", "A4D8D0", "79CBBB", "092A2A", "196362"),
        preset("Black & Gold", "030303", "252525", "DFB867", "C7A25E", "353535", "DFB867", "101010"),
        preset("White & Gold", "FFFFFF", "E7E7E7", "856019", "8D651E", "DDDDDD", "856019", "F2F2F2"),
        preset("Slate Gray", "5E656D", "39404A", "F7F8FA", "D0D6DF", "BEC8D6", "242B34", "79838F"),
        preset("Ink to Teal", "121A34", "293747", "F0FAF9", "AFCED4", "9BD4CB", "132D36", "206864"),
        preset("Burgundy to Ink", "13182F", "3F2C41", "FFF2F1", "E3BCC9", "D4AAB7", "281C32", "652F4A"),
    )
    val default = presets.first()
    fun current(name: String, options: KeyboardOptions) = Theme(name, options.colors.copy(name = name), options.zoneColor, options.keyOpacity, options.highlightOpacity, options.zoneFeedback)
    fun encode(theme: Theme): String = JSONObject().put("format", "soul-keyboard-theme").put("version", 1).put("name", theme.name)
        .put("background", theme.colors.background).put("key", theme.colors.key).put("text", theme.colors.text)
        .put("secondary", theme.colors.accent).put("suggestions", theme.colors.suggestions).put("pressed", theme.colors.pressed)
        .put("invertedText", theme.colors.invertedText).put("fade", theme.colors.fadeColor).put("zone", theme.zone)
        .put("zoneFeedback", theme.zoneFeedback).put("keyOpacity", theme.opacity).put("highlightOpacity", theme.highlight).toString(2)
    fun decode(text: String): Theme {
        require(text.toByteArray(Charsets.UTF_8).size <= 65536) { "Theme file is too large" }
        val j = JSONObject(text)
        require(j.getString("format") == "soul-keyboard-theme" && j.getInt("version") == 1) { "Unsupported theme file" }
        val name = j.getString("name").trim(); require(name.isNotEmpty() && name.length <= 40) { "Invalid theme name" }
        fun color(key: String): Int {
            val value = j.get(key); require(value is Number && value.toDouble() == value.toLong().toDouble()) { "Invalid color" }
            val number = value.toLong(); require(number in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "Invalid color" }
            return number.toInt()
        }
        val opacity = j.getInt("keyOpacity"); val highlight = j.getInt("highlightOpacity")
        require(opacity in 0..100 && highlight in 0..100) { "Invalid opacity" }
        return Theme(name, KeyboardTheme(name, color("background"), color("key"), color("text"), color("secondary"),
            color("suggestions"), color("pressed"), color("invertedText"), color("fade")), color("zone"), opacity, highlight, j.optBoolean("zoneFeedback", true))
    }
}

@Composable
fun ThemeSettings(options: KeyboardOptions, save: (KeyboardOptions) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { KeyboardPreferences(context).prefs }
    var custom by remember { mutableStateOf(runCatching {
        val list = JSONArray(prefs.getString("customThemes", "[]"))
        var values = (0 until list.length()).map { SoulThemes.decode(list.getString(it)) }

        values
    }.getOrDefault(emptyList())) }
    var selectedTile by remember { mutableStateOf(prefs.getString("selectedThemeTile", null)) }
    fun selectTile(id: String) { selectedTile = id; prefs.edit().putString("selectedThemeTile", id).apply() }
    var message by remember { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf(options) }
    var editingName by remember { mutableStateOf<String?>(null) }
    var editorError by remember { mutableStateOf("") }
    var exportData by remember { mutableStateOf("") }
    fun retain(theme: SoulThemes.Theme) {
        require(custom.size < 48 || custom.any { it.name == theme.name }) { "Keep up to 48 custom themes" }
        custom = custom.filterNot { it.name == theme.name } + theme
        prefs.edit().putString("customThemes", JSONArray(custom.map(SoulThemes::encode)).toString()).apply()
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(exportData.toByteArray(Charsets.UTF_8)) }; "Theme exported"
        }.getOrElse { "Could not export theme" }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) message = runCatching {
            val data = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (out.size() <= 65536) {
                    val count = input.read(buffer, 0, minOf(buffer.size, 65537 - out.size()))
                    if (count < 0) break
                    out.write(buffer, 0, count)
                }
                out.toByteArray() }
            require(data.size <= 65536) { "Theme file is too large" }
            val theme = SoulThemes.decode(data.toString(Charsets.UTF_8)); retain(theme); selectTile("custom:" + theme.name); save(theme.apply(options)); "Imported " + theme.name
        }.getOrElse { it.message ?: "Could not import theme" }
    }
    val themes = SoulThemes.presets + custom
    fun tileId(index: Int) = if (index < SoulThemes.presets.size) "preset:" + themes[index].name else "custom:" + themes[index].name
    val matchingIndices = themes.indices.filter { themes[it].colors == options.colors && themes[it].zone == options.zoneColor }
    val selectedIndex = matchingIndices.firstOrNull { tileId(it) == selectedTile } ?: matchingIndices.lastOrNull() ?: -1
    val selectedCustom = themes.getOrNull(selectedIndex)?.takeIf { selectedIndex >= SoulThemes.presets.size }
    fun openEditor(theme: SoulThemes.Theme? = null) {
        name = theme?.name.orEmpty(); editingName = theme?.name
        draft = theme?.apply(options) ?: options
        editorError = ""; naming = true
    }
    UiText("Themes", style = MaterialTheme.typography.titleMedium)
    themes.indices.chunked(4).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { index ->
                val theme = themes[index]
                val isSelected = selectedIndex == index
                val shape = RoundedCornerShape(12.dp)
                Box(Modifier.weight(1f).aspectRatio(1f)
                    .border(if (isSelected) 3.dp else 0.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                    .padding(3.dp).clip(RoundedCornerShape(8.dp))
                    .background(Brush.linearGradient(listOf(Color(theme.colors.background), Color(theme.zone))))
                    .semantics { selected = isSelected }
                    .clickable { selectTile(tileId(index)); save(theme.apply(options)); message = "" }.padding(5.dp)) {
                    UiText(theme.name, color = Color(theme.colors.text), style = MaterialTheme.typography.labelSmall)
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CompactButton({ openEditor() }) { UiText("Add custom") }
        CompactButton({ exportData = SoulThemes.encode(SoulThemes.current(options.colors.name, options)); export.launch("Soul-Theme.json") }) { UiText("Export") }
        CompactButton({ import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { UiText("Import") }
    }
    if (selectedCustom != null) Row {
        CompactButton({ openEditor(selectedCustom) }) { UiText("Edit custom") }
        CompactButton({ custom = custom - selectedCustom; prefs.edit().putString("customThemes", JSONArray(custom.map(SoulThemes::encode)).toString()).apply() }) { UiText("Remove custom") }
    }
    if (message.isNotEmpty()) UiText(message, style = MaterialTheme.typography.labelMedium)
    if (naming) AlertDialog(onDismissRequest = { naming = false }, title = { UiText(if (editingName == null) "Add custom theme" else "Edit custom theme") }, text = {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(name, { name = it.take(40); editorError = "" }, label = { UiText("Theme name") }, singleLine = true)
            Box(Modifier.fillMaxWidth().height(42.dp).background(Brush.linearGradient(listOf(Color(draft.colors.key), Color(draft.zoneColor), Color(draft.colors.background))), RoundedCornerShape(8.dp)))
            val colors = draft.colors
            ColorSetting("Main letters", colors.text) { draft = draft.copy(colors = colors.copy(text = it)) }
            ColorSetting("Secondary letters", colors.accent) { draft = draft.copy(colors = colors.copy(accent = it)) }
            ColorSetting("Keys", colors.key) { draft = draft.copy(colors = colors.copy(key = it)) }
            ColorSetting("Background", colors.background) { draft = draft.copy(colors = colors.copy(background = it)) }
            ColorSetting("Suggestions", colors.suggestions) { draft = draft.copy(colors = colors.copy(suggestions = it)) }
            ColorSetting("Pressed keys", colors.pressed) { draft = draft.copy(colors = colors.copy(pressed = it)) }
            ColorSetting("Fade-out color", colors.fadeColor) { draft = draft.copy(colors = colors.copy(fadeColor = it)) }
            ColorSetting("Pressed letters", colors.invertedText) { draft = draft.copy(colors = colors.copy(invertedText = it)) }
            ColorSetting("Gradient base color", draft.zoneColor) { draft = draft.copy(zoneColor = it) }
            Row {
                UiText("Swipe arrows and action labels", Modifier.weight(1f))
                Switch(draft.zoneFeedback, { draft = draft.copy(zoneFeedback = it) })
            }
            SettingSlider("Press highlight opacity", draft.highlightOpacity, 0..100, "%") { draft = draft.copy(highlightOpacity = it) }
            if (editorError.isNotEmpty()) UiText(editorError, color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = { CompactButton({
        runCatching {
            val title = name.trim()
            require(themes.none { it.name.equals(title, ignoreCase = true) && it.name != editingName }) { "Choose a different theme name" }
            require(custom.size < 48 || editingName != null) { "Keep up to 48 custom themes" }
            val theme = SoulThemes.current(title, draft)
            val next = custom.filterNot { it.name == editingName } + theme
            prefs.edit().putString("customThemes", JSONArray(next.map(SoulThemes::encode)).toString()).apply()
            custom = next; selectTile("custom:" + theme.name); save(theme.apply(options)); naming = false; message = ""
        }.onFailure { editorError = it.message.orEmpty() }
    }, enabled = name.isNotBlank()) { UiText("OK") } }, dismissButton = { CompactButton({ naming = false }) { UiText("Cancel") } })
}
