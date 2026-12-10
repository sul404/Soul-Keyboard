package com.example.myapplication.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.myapplication.keyboard.KeyboardLanguages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class SymbolItem(val text: String, val name: String, val group: String) {
    val code = text.codePoints().toArray().joinToString(" ") { "U+" + it.toString(16).uppercase(Locale.ROOT).padStart(4, '0') }
    val display: String get() = if (Character.getType(text.codePointAt(0)) in listOf(6, 7, 8)) "\u25CC$text" else if (text.isBlank() || text in listOf("\u200C", "\u200D")) code else text
}
private object SymbolLibrary {
    @Volatile var cache: List<SymbolItem>? = null
    fun all(): List<SymbolItem> = cache ?: buildList {
        for (cp in 0..0x10FFFF) {
            val group = when (Character.getType(cp)) {
                20, 21, 22, 23, 24, 29, 30 -> "Punctuation"
                25 -> "Math"
                26 -> "Currency"
                27, 28 -> "Other symbols"
                6, 7, 8 -> "Marks"
                9, 10, 11 -> "Numbers"
                12 -> "Spaces"
                else -> if (cp == 0x200C || cp == 0x200D) "Spaces" else continue
            }
            add(item(String(Character.toChars(cp)), group))
        }
    }.also { cache = it }
    fun item(text: String, group: String) = SymbolItem(text, text.codePoints().toArray().joinToString(" + ") { Character.getName(it).orEmpty() }, group)
    fun letters(id: String): List<SymbolItem> {
        val language = KeyboardLanguages.get(id)
        val extra = when (id) {
            "ar" -> "ابتثجحخدذرزسشصضطظعغفقكلمنهويءآأإؤئاةىچگپڤ"
            "fr" -> "àâæçéèêëîïôœùûüÿ"
            "de" -> "äöüß"
            "es" -> "áéíñóúü"
            "pt" -> "áàâãçéêíóôõúü"
            "it" -> "àèéìíîòóùú"
            "tr" -> "çğıİöşü"
            "fa" -> "آأإؤئءپچژگککییۀة"
            "ur" -> "آأإؤئءٹڈڑںھہےۃژثخضصظغ"
            "ru" -> "ёъыьэюя"
            "uk" -> "ґєіїь"
            "el" -> "άέήίόύώϊϋΐΰς"
            "he" -> "אבגדהוזחטיכךלמםנןסעפףצץקרשת"
            "nl" -> "áäéëíïóöúüèĳ"
            "sv" -> "åäöé"
            else -> ""
        }
        val exemplars = extra.codePoints().toArray().map { String(Character.toChars(it)) }
        val base = language.lines.joinToString("").codePoints().toArray().map { String(Character.toChars(it)) }
        val values = (base + exemplars + KeyboardLanguages.extraLetters(id) + KeyboardLanguages.accents(id).values).distinct()
        return (values + values.map { it.uppercase(Locale.forLanguageTag(id)) }).distinct().map { item(it, language.title) }
    }
}

@Composable
fun SymbolPicker(dismiss: () -> Unit) {
    val context = LocalContext.current
    var letters by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf("ar") }
    var category by remember { mutableStateOf("All symbols") }
    var menu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf("") }
    var symbols by remember { mutableStateOf<List<SymbolItem>?>(SymbolLibrary.cache) }
    LaunchedEffect(Unit) { symbols = withContext(Dispatchers.Default) { SymbolLibrary.all() } }
    val alphabet = remember(language) { SymbolLibrary.letters(language) }
    val source = if (letters) alphabet else symbols.orEmpty()
    val shown by produceState(initialValue = emptyList<SymbolItem>(), source, query, category, letters) {
        value = withContext(Dispatchers.Default) {
            source.filter { (letters || category == "All symbols" || it.group == category) &&
                (query.isBlank() || it.text.contains(query) || it.name.contains(query, true) || it.code.contains(query, true)) }
        }
    }
    val height = (LocalConfiguration.current.screenHeightDp * .85f).dp
    Dialog(onDismissRequest = dismiss) {
        Surface(shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().height(height).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(letters, { letters = true; query = "" }, label = { UiText("Letters") })
                    FilterChip(!letters, { letters = false; query = "" }, label = { UiText("Symbols") })
                }
                UiText("Tap any character to copy it. Paste it into a key's text or swipe action.", style = MaterialTheme.typography.bodySmall)
                Box {
                    CompactButton({ menu = true }) { UiText(if (letters) KeyboardLanguages.get(language).title else category) }
                    DropdownMenu(menu, { menu = false }, Modifier.heightIn(max = 260.dp)) {
                        val choices = if (letters) KeyboardLanguages.all.map { it.id to it.title } else
                            listOf("All symbols", "Punctuation", "Math", "Currency", "Other symbols", "Marks", "Numbers", "Spaces").map { it to it }
                        choices.forEach { (id, title) -> DropdownMenuItem(text = { UiText(title) }, onClick = { if (letters) language = id else category = id; menu = false }) }
                    }
                }
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { UiText("Search character, English name or U+ code") })
                if (!letters && symbols == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                UiText("Some symbols need a compatible font in the receiving app.", style = MaterialTheme.typography.bodySmall)
                key(letters, language, category, query) {
                    LazyVerticalGrid(columns = GridCells.Adaptive(52.dp), modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(shown, key = { it.text }) { symbol ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.height(58.dp).clickable {
                                    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(symbol.name, symbol.text))
                                    copied = symbol.code
                                }) {
                                Column(Modifier.padding(3.dp), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(symbol.display, fontSize = 22.sp, maxLines = 1)
                                    Text(symbol.code, fontSize = 8.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (copied.isNotEmpty()) Row { UiText("Copied"); Text("  $copied") }
                CompactButton(dismiss, Modifier.fillMaxWidth()) { UiText("Close") }
            }
        }
    }
}
