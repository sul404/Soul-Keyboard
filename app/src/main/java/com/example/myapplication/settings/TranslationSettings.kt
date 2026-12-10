package com.example.myapplication.settings

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.myapplication.R
import com.example.myapplication.translation.TranslationModels

@Composable
fun TranslationSettings(store: KeyboardPreferences) {
    var enabled by remember { mutableStateOf(store.prefs.getBoolean("sentenceTranslation", false)) }
    var downloaded by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("ar") }
    var menu by remember { mutableStateOf(false) }
    var alive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { TranslationModels.installed { values, error -> if (alive) { downloaded = values.orEmpty(); message = error.orEmpty() } }; onDispose { alive = false } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_translate), localized("Sentence translation"), Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp)); UiText("Sentence translation", Modifier.weight(1f))
        Switch(enabled, { enabled = it; store.prefs.edit().putBoolean("sentenceTranslation", it).apply() })
    }
    UiText("Offline translation. Download languages yourself over Wi-Fi; enabling this does not download anything.", style = MaterialTheme.typography.bodySmall)
    if (enabled) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                OutlinedButton({ menu = true }) { UiText(TranslationModels.name(language) + " ▾") }
                DropdownMenu(menu, { menu = false }, Modifier.heightIn(max = 280.dp)) {
                    TranslationModels.languages.filter { it != "en" }.forEach { code -> DropdownMenuItem(text = { UiText(TranslationModels.name(code)) }, onClick = { language = code; menu = false }) }
                }
            }
            IconButton({ val selected = language; busy = selected; message = "Downloading over Wi-Fi…"; TranslationModels.download(selected) { ok -> if (alive) { busy = null; if (ok) downloaded = downloaded + selected; message = if (ok) "Ready" else "Download failed. Check Wi-Fi and try again." } } }, enabled = busy == null && language !in downloaded) {
                Icon(painterResource(R.drawable.ic_download), localized("Download language"))
            }
        }
        if (busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        downloaded.filter { it != "en" }.sorted().forEach { code -> Row(verticalAlignment = Alignment.CenterVertically) {
            UiText(TranslationModels.name(code), Modifier.weight(1f))
            IconButton({ busy = code; TranslationModels.delete(code) { ok -> if (alive) { busy = null; if (ok) downloaded = downloaded - code; message = if (ok) "Removed" else "Could not remove language" } } }, enabled = busy == null) { Icon(painterResource(R.drawable.ic_delete), localized("Remove language")) }
        } }
        if (message.isNotEmpty()) UiText(message, style = MaterialTheme.typography.bodySmall)
        UiText("Powered by Google ML Kit. Translation stays on this device after the models are downloaded.", style = MaterialTheme.typography.bodySmall)
    }
}
