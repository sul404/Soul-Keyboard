package com.example.myapplication.settings

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import com.example.myapplication.R

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.keyboard.*
import kotlin.math.roundToInt


@Composable
fun SoulSettingsScreen(onEnableKeyboard: () -> Unit, onChooseKeyboard: () -> Unit, initialTab: Int = 0, pageRequest: Int = 0) {
    SoulSettingsContent(onEnableKeyboard, onChooseKeyboard, initialTab, pageRequest)
}

@Composable
private fun SoulSettingsContent(onEnableKeyboard: () -> Unit, onChooseKeyboard: () -> Unit, initialTab: Int, pageRequest: Int) {
    val context = LocalContext.current
    val store = remember { KeyboardPreferences(context) }
    var options by remember { mutableStateOf(store.load()) }
    var tab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 7)) }
    LaunchedEffect(pageRequest) { if (pageRequest > 0) tab = initialTab.coerceIn(0, 7) }
    var appThemeChoice by remember { mutableStateOf(store.prefs.getString("appThemeChoice", "system") ?: "system") }
    val appSilver = when (appThemeChoice) { "silver" -> true; "black" -> false; else -> !androidx.compose.foundation.isSystemInDarkTheme() }
    var navigation by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = tab != 0 && !navigation) { tab = 0 }
    var revision by remember { mutableIntStateOf(0) }
    var previewId by rememberSaveable { mutableStateOf(store.activeLayout(store.language())) }
    var previewVisible by rememberSaveable { mutableStateOf(true) }
    var previewMenu by remember { mutableStateOf(false) }
    DisposableEffect(store) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++; options = store.load() }
        store.prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { store.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val previewLayout = remember(previewId, revision) {
        val layout = store.displayLayout(previewId)
        val bottom = layout.keys.maxOfOrNull { it.y } ?: 0f
        val keys = layout.keys.filter { kotlin.math.abs(it.y - bottom) < .001f }
        val rowHeight = keys.maxOfOrNull { it.height } ?: 1f
        // Normalize just the bottom row into the fixed-height theme sample.
        layout.copy(rows = 1f, keys = keys.map { it.copy(y = 0f, height = it.height / rowHeight) }, rowGrids = emptyMap())
    }
    val pages = listOf("Home", "Layouts", "Gestures", "Appearance", "Suggestions", "Languages", "Emoji", "Help & sources")
    val save: (KeyboardOptions) -> Unit = { options = it; store.save(it) }
    val theme = if (appSilver) KeyboardTheme(background = 0xFFBFC4CB.toInt(), key = 0xFFE2E5E9.toInt(),
        text = 0xFF24282D.toInt(), accent = 0xFF565D65.toInt(), pressed = 0xFF8E99A5.toInt(),
        invertedText = 0xFF11151A.toInt()) else KeyboardTheme()
    SideEffect {
        (context as? android.app.Activity)?.window?.let { window ->
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = appSilver
                isAppearanceLightNavigationBars = appSilver
            }
        }
    }
    val colors = (if (appSilver) lightColorScheme() else darkColorScheme()).copy(primary = Color(theme.pressed), onPrimary = Color(theme.invertedText),
        background = Color(theme.background), onBackground = Color(theme.text), surface = Color(theme.key), onSurface = Color(theme.text),
        primaryContainer = Color(theme.key), onPrimaryContainer = Color(theme.text),
        secondary = Color(theme.accent), onSecondary = Color(theme.invertedText), secondaryContainer = Color(theme.key), onSecondaryContainer = Color(theme.text),
        tertiary = Color(theme.pressed), onTertiary = Color(theme.invertedText), tertiaryContainer = Color(theme.key), onTertiaryContainer = Color(theme.text),
        surfaceContainer = Color(theme.key), surfaceContainerLow = Color(theme.background), surfaceContainerHigh = Color(theme.key),
        surfaceContainerHighest = Color(theme.key), surfaceContainerLowest = Color(theme.background), surfaceVariant = Color(theme.key),
        onSurfaceVariant = Color(theme.accent), outline = Color(theme.accent), outlineVariant = Color(theme.key), surfaceTint = Color.Transparent)
    val type = Typography().let { it.copy(bodyLarge = it.bodyLarge.copy(fontSize = 14.sp), bodyMedium = it.bodyMedium.copy(fontSize = 13.sp),
        headlineSmall = it.headlineSmall.copy(fontSize = 18.sp)) }
    MaterialTheme(colorScheme = colors, typography = type) {
        CompositionLocalProvider(LocalLayoutDirection provides androidx.compose.ui.platform.LocalConfiguration.current.let { if (it.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr }) {
            Scaffold { padding ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.fillMaxHeight().widthIn(max = 840.dp).fillMaxWidth().padding(padding)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        UiText("Soul Keyboard", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    }
                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        FilledTonalButton({ navigation = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                            Icon(painterResource(R.drawable.ic_menu), localized("Pages"), Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            UiText(pages[tab], Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                            UiText("▾")
                        }
                        if (navigation) androidx.compose.ui.window.Dialog(onDismissRequest = { navigation = false }) {
                          Surface(Modifier.widthIn(max = 340.dp), shape = RoundedCornerShape(20.dp), color = Color(theme.background)) {
                            val pageIcons = listOf(R.drawable.ic_keyboard, R.drawable.ic_shapes, R.drawable.ic_hand, R.drawable.ic_palette,
                                R.drawable.ic_scan_text, R.drawable.ic_hash, R.drawable.ic_smile, R.drawable.ic_lightbulb)
                            Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                pages.forEachIndexed { index, title ->
                                    if (index == 5) return@forEachIndexed
                                    val selected = index == tab
                                    val foreground = Color(if (selected) theme.invertedText else theme.text)
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                        .background(Color(if (selected) theme.pressed else theme.key))
                                        .clickable { tab = index; navigation = false }.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(painterResource(pageIcons[index]), contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
                                        UiText(title, color = foreground, modifier = Modifier.weight(1f))
                                        if (selected) Icon(painterResource(R.drawable.ic_check), localized("Current page"), tint = foreground, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                    }
                    if (tab == 3) CompactButton({ previewVisible = !previewVisible }, Modifier.padding(horizontal = 12.dp)) {
                        UiText(if (previewVisible) "Hide preview" else "Show preview")
                    }
                    if (tab == 3 && previewVisible) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            UiText("Preview", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            Box {
                                val previewTitle = when (previewId) { "numbers" -> "Numbers"; "emoji" -> "Emoji"; else -> store.profiles().firstOrNull { it.id == previewId }?.title ?: KeyboardLanguages.get(previewId).title }
                                CompactButton({ previewMenu = true }) { UiText(previewTitle + " ▾") }
                                DropdownMenu(previewMenu, { previewMenu = false }) {
                                    (KeyboardLanguages.all.map { it.id to it.title } + listOf("numbers" to "Numbers") + store.profiles().map { it.id to it.title }).forEach { (id, title) ->
                                        DropdownMenuItem(text = { UiText(title) }, onClick = { previewId = id; previewMenu = false })
                                    }
                                }
                            }
                        }
                        androidx.compose.ui.viewinterop.AndroidView(factory = { SoulKeyboardView(it) }, update = {
                            it.renderLayout(previewLayout, options, locale = java.util.Locale.forLanguageTag(if (previewId in listOf("numbers", "emoji")) store.language() else store.layoutLanguage(previewId)))
                        }, modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp).clip(RoundedCornerShape(18.dp)))
                    }
                    key(tab) {
                        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            when (tab) {
                                0 -> SetupPage(onEnableKeyboard, onChooseKeyboard) {
                                    options = store.load()
                                    appThemeChoice = store.prefs.getString("appThemeChoice", "system") ?: "system"
                                    previewId = store.activeLayout(store.language())
                                    revision++
                                }
                                1 -> LayoutEditor(store) { previewId = it }
                                2 -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { GestureSettings(options, save) }
                                3 -> {
                                    UiText("App theme", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("system" to "System", "black" to "Black", "silver" to "Silver").forEach { (value, title) ->
                                            FilterChip(appThemeChoice == value, { appThemeChoice = value; store.prefs.edit().putString("appThemeChoice", value).apply() }, label = { UiText(title) })
                                        }
                                    }
                                    AppearanceSettings(options, save)
                                }
                                4 -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        UiText("Suggestions", Modifier.weight(1f))
                                        Switch(options.suggestions, { save(options.copy(suggestions = it)) })
                                    }
                                    TranslationSettings(store)
                                    HorizontalDivider()
                                    UiText("Word dictionaries", style = MaterialTheme.typography.titleMedium)
                                    DictionarySettings()
                                }
                                5 -> LayoutEditor(store) { previewId = it }
                                6 -> EmojiSettings()
                                7 -> HelpSettings()
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SetupPage(enable: () -> Unit, choose: () -> Unit, onRestored: () -> Unit) {
    var text by remember { mutableStateOf("") }
    Button(enable, Modifier.fillMaxWidth()) { UiText("Enable keyboard") }
    OutlinedButton(choose, Modifier.fillMaxWidth()) { UiText("Choose keyboard", color = MaterialTheme.colorScheme.onSurface, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold) }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { UiText("Try typing here") }, minLines = 3)
    BackupSettings(onRestored)
    GestureTutorials()
}

@Composable
fun SettingSlider(title: String, value: Int, range: IntRange, unit: String = "", onChange: (Int) -> Unit) {
    Column {
        Row { UiText(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); UiText("$value$unit", style = MaterialTheme.typography.bodyMedium) }
        Slider(value.toFloat(), { onChange(it.roundToInt()) }, Modifier.height(32.dp), valueRange = range.first.toFloat()..range.last.toFloat())
    }
}

@Composable
private fun AppearanceSettings(options: KeyboardOptions, save: (KeyboardOptions) -> Unit) {
    SettingSlider("Key highlight duration", options.feedbackMillis, 0..3000, " ms") { save(options.copy(feedbackMillis = it / 50 * 50)) }
    UiText("Key highlight style", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyHighlightStyle.entries.forEach { style ->
            FilterChip(selected = options.highlightStyle == style,
                onClick = { save(options.copy(highlightStyle = style)) },
                label = { UiText(if (style == KeyHighlightStyle.FILL) "Fill key" else "Outline key") })
        }
    }
    ThemeSettings(options, save)
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiText("Show background gradient", Modifier.weight(1f))
        Switch(options.showZones, { save(options.copy(showZones = it)) })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiText("Animate gradient while typing", Modifier.weight(1f))
        Switch(options.animateGradient, { save(options.copy(animateGradient = it)) }, enabled = options.showZones)
    }
    SettingSlider("Sound volume (0 = off)", options.soundVolume, 0..100, "%") { save(options.copy(soundVolume = it)) }
    SettingSlider("Vibration strength (0 = off)", options.vibrationStrength, 0..100, "%") { save(options.copy(vibrationStrength = it)) }
    SettingSlider("Press highlight opacity", options.highlightOpacity, 0..100, "%") { save(options.copy(highlightOpacity = it)) }
    SettingSlider("Key opacity", options.keyOpacity, 0..100, "%") { save(options.copy(keyOpacity = it)) }
    HorizontalDivider()
    UiText("100% fills the available screen height, including the suggestion bar and bottom gap.", style = MaterialTheme.typography.bodySmall)
    SettingSlider("Portrait height", options.portraitHeight, 20..100, "%") { save(options.copy(portraitHeight = it)) }
    SettingSlider("Landscape height", options.landscapeHeight, 20..100, "%") { save(options.copy(landscapeHeight = it)) }
    SettingSlider("Bottom gap (quarter rows)", options.bottomGapQuarters, 0..8) { save(options.copy(bottomGapQuarters = it)) }
    SettingSlider("Keyboard width", options.portraitWidth, 60..100, "%") { save(options.copy(portraitWidth = it)) }
    SettingSlider("Suggestion font", options.suggestionSize, 12..30, " sp") { save(options.copy(suggestionSize = it)) }
    SettingSlider("Suggestion bar height", options.suggestionHeight, 28..80, " dp") { save(options.copy(suggestionHeight = it)) }
}

@Composable
internal fun ColorSetting(title: String, value: Int, save: (Int) -> Unit) {
    var opened by remember { mutableStateOf(false) }
    CompactButton({ opened = true }, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 4.dp)) {
        UiText(title, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
        Box(Modifier.size(24.dp).background(Color(value), RoundedCornerShape(4.dp)))
        Spacer(Modifier.width(8.dp)); UiText("#%06X".format(value and 0xFFFFFF))
    }
    if (opened) {
        var color by remember { mutableIntStateOf(value) }
        var hex by remember { mutableStateOf("%06X".format(value and 0xFFFFFF)) }
        fun update(next: Int) { color = next; hex = "%06X".format(next and 0xFFFFFF) }
        AlertDialog(onDismissRequest = { opened = false }, title = { UiText(title) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth().height(40.dp).background(Color(color), RoundedCornerShape(6.dp)))
                OutlinedTextField(hex, { raw ->
                    hex = raw.removePrefix("#").take(6)
                    if (hex.length == 6) hex.toLongOrNull(16)?.let { color = (it or 0xFF000000).toInt() }
                }, label = { UiText("Hex color (RRGGBB)") }, singleLine = true)
                // 104 swatches: grayscale plus twelve hue families, from pastels to deep shades.
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(13) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            repeat(8) { col ->
                                val swatch = if (row == 0) android.graphics.Color.HSVToColor(floatArrayOf(0f, 0f, col / 7f))
                                    else android.graphics.Color.HSVToColor(floatArrayOf((row - 1) * 30f, if (col < 4) .3f else .85f, .28f + (col % 4) * .24f))
                                Box(Modifier.weight(1f).height(32.dp).background(Color(swatch), RoundedCornerShape(4.dp)).clickable { update(swatch) })
                            }
                        }
                    }
                }
            }
        }, confirmButton = { CompactButton({ save(color); opened = false }, enabled = hex.length == 6 && hex.toLongOrNull(16) != null) { UiText("Apply") } },
            dismissButton = { CompactButton({ opened = false }) { UiText("Cancel") } })
    }
}

@Composable
private fun GestureSettings(options: KeyboardOptions, save: (KeyboardOptions) -> Unit) {
    var editing by remember { mutableStateOf<Pair<Int, Boolean>?>(null) }
    fun resize(columns: Int, split: Boolean) {
        val defaults = defaultZones(columns, split)
        val zones = defaults.mapIndexed { index, fallback ->
            val col = index % columns
            val row = index / columns
            val oldCol = when { col == columns - 1 -> options.columns - 1; col < options.columns - 1 -> col; else -> -1 }
            if (oldCol < 0) fallback else options.zones.getOrNull(oldCol + if (row == 1 && options.splitZones) options.columns else 0) ?: fallback
        }
        editing = null
        save(options.copy(columns = columns, splitZones = split, zones = zones))
    }
    UiText("Gesture zones", style = MaterialTheme.typography.headlineSmall)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton({ resize(options.columns - 1, options.splitZones) }, enabled = options.columns > 1) { UiText("−") }
        UiText("Columns: " + options.columns)
        OutlinedButton({ resize(options.columns + 1, options.splitZones) }, enabled = options.columns < 4) { UiText("+") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiText("Split into two rows", Modifier.weight(1f))
        Switch(options.splitZones, { resize(options.columns, it) })
    }
    Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(14.dp))) {
        androidx.compose.ui.viewinterop.AndroidView(factory = { SoulKeyboardView(it).apply { isEnabled = false } }, update = {
            it.renderLayout(DefaultKeyboardLayouts.get("en"), options.copy(keyOpacity = 30))
        }, modifier = Modifier.matchParentSize())
        Column(Modifier.matchParentSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(if (options.splitZones) 2 else 1) { row ->
                Row(Modifier.weight(if (!options.splitZones) 1f else if (row == 0) Gestures.TOP_FRACTION else 1f - Gestures.TOP_FRACTION), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(options.columns) { col ->
                        val index = row * options.columns + col
                        val zone = options.zones[index]
                        Surface(Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = .86f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                            Column(Modifier.padding(4.dp), verticalArrangement = Arrangement.Center) {
                                listOf(true to zone.left, false to zone.right).forEach { (left, action) ->
                                    Row(Modifier.fillMaxWidth().weight(1f).clickable { editing = index to left }.padding(4.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(painterResource(if (left) R.drawable.ic_arrow_left else R.drawable.ic_arrow_right), localized(if (left) "Swipe left" else "Swipe right"), Modifier.size(20.dp))
                                        UiText(if (action.type == ActionType.TEXT) action.text else action.type.title, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    UiText("Space bar swipes", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true to options.spaceSwipes.left, false to options.spaceSwipes.right).forEach { (left, action) ->
            OutlinedButton({ editing = -1 to left }, Modifier.weight(1f)) {
                UiText((if (left) "← " else "→ ") + localized(if (action.type == ActionType.TEXT) action.text else action.type.title))
            }
        }
    }
    editing?.let { (index, left) ->
        val zone = if (index < 0) options.spaceSwipes else options.zones[index]
        val current = if (left) zone.left else zone.right
        var text by remember(index, left) { mutableStateOf(current.text) }
        fun assign(action: KeyAction) {
            val updated = if (left) zone.copy(left = action) else zone.copy(right = action)
            if (index < 0) save(options.copy(spaceSwipes = updated))
            else save(options.copy(zones = options.zones.toMutableList().apply { this[index] = updated }))
            editing = null
        }
        AlertDialog(onDismissRequest = { editing = null }, title = { UiText(if (left) "Swipe left" else "Swipe right") }, text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(text, { text = it.take(100) }, label = { UiText("Custom text") }, singleLine = true)
                CompactButton({ assign(KeyAction.text(text)) }, enabled = text.isNotEmpty()) { UiText("Use text") }
                ActionType.entries.filter { it != ActionType.TEXT }.forEach { action ->
                    CompactButton({ assign(KeyAction(action)) }, Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth()) { UiText(action.title); UiText(action.description, style = MaterialTheme.typography.bodySmall) } }
                }
            }
        }, confirmButton = { CompactButton({ editing = null }) { UiText("Cancel") } })
    }
    SettingSlider("Swipe distance", options.swipeDistance, 12..60, " dp") { save(options.copy(swipeDistance = it)) }
    OutlinedButton({ editing = null; save(options.copy(columns = 2, splitZones = true, zones = defaultZones(2, true), spaceSwipes = defaultSpaceSwipes())) }) {
        UiText("Reset gestures")
    }
}


@Composable
fun ActionEditor(title: String, value: KeyAction, allowOneHand: Boolean = false, onChange: (KeyAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            UiText(title, Modifier.weight(1f))
            Box {
                CompactButton({ expanded = true }) { UiText(value.type.title + " ▾") }
                DropdownMenu(expanded, { expanded = false }) {
                    ActionType.entries.filter { allowOneHand || it !in listOf(ActionType.ONE_HAND_LEFT, ActionType.ONE_HAND_RIGHT, ActionType.ONE_HAND_OFF) }.forEach { type -> DropdownMenuItem(text = { Column { UiText(type.title); UiText(type.description, style = MaterialTheme.typography.bodySmall) } }, onClick = {
                        expanded = false; onChange(KeyAction(type, if (type == ActionType.TEXT) value.text else ""))
                    }) }
                }
            }
        }
        UiText(value.type.description, style = MaterialTheme.typography.bodySmall)
        if (value.type == ActionType.TEXT) OutlinedTextField(value.text, { if (it.length <= 100) onChange(value.copy(text = it)) }, Modifier.fillMaxWidth(), label = { UiText("Text") })
    }
}


