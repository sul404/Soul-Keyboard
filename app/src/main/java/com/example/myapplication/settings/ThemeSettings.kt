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
    data class Theme(val name: String, val colors: KeyboardTheme, val zone: Int, val opacity: Int = 50, val highlight: Int = 100, val zoneFeedback: Boolean = true) {
        fun apply(options: KeyboardOptions) = options.copy(colors = colors, zoneColor = zone, highlightOpacity = highlight, zoneFeedback = zoneFeedback)
    }
    private fun preset(name: String, bg: String, key: String, text: String, secondary: String, press: String, inverse: String, zone: String): Theme {
        fun c(hex: String) = AndroidColor.parseColor("#" + hex)
        return Theme(name, KeyboardTheme(name, c(bg), c(key), c(text), c(secondary), c(text), c(press), c(inverse), c(press)), c(zone))
    }
    private val featured = listOf(
        preset("Inkwell", "111B32", "26334D", "F2F5FE", "B8C7E2", "9CB6E7", "182238", "263D68"),
        preset("Deep Turquoise", "062C2D", "154343", "ECFAF8", "A4D8D0", "79CBBB", "092A2A", "196362"),
        preset("Black & Gold", "100F0D", "29251C", "F7F0DE", "D9BB77", "D6B25D", "20170D", "4D3B20"),
        preset("White & Gold", "F9F7F1", "FFFDF8", "3A2C16", "77603B", "DCC58D", "2B2010", "E4D3A9"),
        preset("Slate Gray", "5E656D", "39404A", "F7F8FA", "D0D6DF", "BEC8D6", "242B34", "79838F"),
        preset("Ink to Teal", "121A34", "293747", "F0FAF9", "AFCED4", "9BD4CB", "132D36", "206864"),
        preset("Burgundy to Ink", "13182F", "3F2C41", "FFF2F1", "E3BCC9", "D4AAB7", "281C32", "652F4A"),
    )
    val presets = featured + listOf(
        preset("Pure White", "FFFFFF", "FFFFFF", "202124", "62666B", "D5DAE0", "16191D", "ECEEF1").copy(opacity = 100),
        preset("Pure Black", "000000", "17191C", "F4F5F7", "B1B5BB", "5B6169", "FFFFFF", "171A1F").copy(opacity = 100),
        preset("Silver", "BFC4CB", "E2E5E9", "24282D", "565D65", "8E99A5", "11151A", "C3C8CF").copy(opacity = 100),
        preset("Midnight", "101B2D", "243A56", "EEF5FF", "A1B8D7", "91C4FF", "142940", "315B8A"),
        preset("Forest", "13251E", "2B493B", "ECF7EF", "A6C7B1", "94D8AA", "163A24", "387653"),
        preset("Plum", "281D32", "493451", "FAEDFF", "CFB1DC", "DDB5F3", "3A194C", "805790"),
        preset("Cloud", "E9EFF7", "FFFFFF", "182B45", "516683", "598BCB", "FFFFFF", "B2C7E5"),
        preset("Sand", "F2EBDD", "FFF9EC", "403527", "7E6A50", "AE7C43", "FFFFFF", "D8BD91"),
        preset("Graphite", "111214", "292B2F", "F1F2F4", "A5ABB5", "9FAABA", "12151A", "252A32"),
        preset("Deep Ocean", "081A21", "16343D", "E3F5FA", "95B9C5", "67C8DF", "09202A", "174653"),
        preset("Ember", "211513", "3C2824", "FBECE5", "C9A89A", "E7AC8C", "301912", "57352B"),
        preset("Aurora", "101B28", "304A56", "ECFFF8", "9CD8CC", "66E5BC", "102A27", "355381"),
        preset("Porcelain", "F2F0EA", "FFFEFA", "303F49", "758691", "ADC8D8", "1C303C", "D3DDD8"),
        preset("Neon Ink", "12101D", "29223D", "F6F1FF", "BEA5EA", "D4EE6A", "1C2023", "54356F"),
        preset("Rose", "F5E9EF", "FFF7FB", "492A3B", "876375", "B76B94", "FFFFFF", "DCAAC4"))
    val featuredCount = featured.size + 3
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
    var showClassic by remember { mutableStateOf(false) }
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
    val classicIndices = SoulThemes.featuredCount until SoulThemes.presets.size
    val visibleIndices = (0 until SoulThemes.featuredCount).toList() +
        (if (showClassic || selectedIndex in classicIndices) classicIndices.toList() else emptyList()) +
        (SoulThemes.presets.size until themes.size)
    visibleIndices.chunked(4).forEach { row ->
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
    if (selectedIndex !in classicIndices) {
        CompactButton({ showClassic = !showClassic }) { UiText(if (showClassic) "Hide classic themes" else "Show classic themes") }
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
