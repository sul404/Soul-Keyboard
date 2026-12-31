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
import com.example.myapplication.translation.TranslationOptions
import com.example.myapplication.translation.SoulAccess
import com.example.myapplication.translation.SoulService
import com.example.myapplication.translation.TranslationFailure
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions as FieldOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

@Composable
fun TranslationSettings(store: KeyboardPreferences) {
    var enabled by remember { mutableStateOf(TranslationOptions.enabled(store.prefs)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_translate), localized("Sentence translation"), Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp)); UiText("Sentence translation", Modifier.weight(1f))
        Switch(enabled, { enabled = it; TranslationOptions.setEnabled(store.prefs, it) })
    }
    if (!enabled) return
    var soul by remember { mutableStateOf(TranslationOptions.usesSoul(store.prefs)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiText("Soul Translate", Modifier.weight(1f))
        Switch(soul, {
            soul = it
            store.prefs.edit().putBoolean("soulTranslation",it).apply()
        })
    }
    if (soul) {
        SoulConnection()
        return
    }
    var downloaded by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("ar") }
    var menu by remember { mutableStateOf(false) }
    var alive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { TranslationModels.installed { values, error -> if (alive) { downloaded = values.orEmpty(); message = error.orEmpty() } }; onDispose { alive = false } }
    UiText("Offline translation. Download languages yourself over Wi-Fi; enabling this does not download anything.", style = MaterialTheme.typography.bodySmall)
    Column {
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

@Composable
private fun SoulConnection() {
    val context = LocalContext.current.applicationContext
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var linked by remember { mutableStateOf(SoulAccess.linked(context)) }
    var token by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(!linked) }
    UiText("Common phrases work offline. Tap Translate to send only this sentence to Soul on Cloudflare when needed. Tap the result to insert it.", style = MaterialTheme.typography.bodySmall)
    UiText("IQ uses everyday Arabic with a few Iraqi words. AR uses Standard Arabic.", style = MaterialTheme.typography.bodySmall)
    if (linked) {
        UiText("Device connected", color = MaterialTheme.colorScheme.primary)
        Row {
            TextButton({ editing = !editing; token = ""; message = "" }, enabled = !busy) {
                UiText(if (editing) "Cancel" else "Change key")
            }
            TextButton({
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SoulAccess.remove(context) }
                        token = ""; linked = false; editing = true
                        message = "Key removed from this phone. You can revoke it on the Soul website."
                    } finally { busy = false }
                }
            }, enabled = !busy) { UiText("Disconnect device") }
        }
    }
    if (editing) {
        UiText("Open Soul in your activated browser, then choose Link device and Issue key. Paste the device key here.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton({ runCatching { uri.openUri(SoulService.SITE) }.onFailure { message = SoulService.SITE } }) { UiText("Open Soul Translate") }
        OutlinedTextField(
            value = token, onValueChange = { token = it.trim().take(128); message = "" },
            enabled = !busy, singleLine = true, label = { UiText("Device key") },
            keyboardOptions = FieldOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Button(enabled = !busy && SoulAccess.valid(token), onClick = {
            val pending = token
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { SoulService().verify(pending) }
                    withContext(Dispatchers.IO) { SoulAccess.save(context,pending) }
                    linked = true; token = ""; editing = false; message = ""
                } catch (e: CancellationException) { throw e }
                catch (e: TranslationFailure) { message = e.reason }
                catch (_: Exception) { message = "Could not link this device. Check your connection and try again." }
                finally { busy = false }
            }
        }) { UiText("Verify and link") }
        if (token.isNotEmpty() && !SoulAccess.valid(token)) UiText("Use the 64-character device key, not the activation code.", style = MaterialTheme.typography.bodySmall)
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (message.isNotEmpty()) UiText(message,style = MaterialTheme.typography.bodySmall)
}
