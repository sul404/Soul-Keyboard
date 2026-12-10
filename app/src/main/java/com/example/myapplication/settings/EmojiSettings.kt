package com.example.myapplication.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.myapplication.emoji.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EmojiSettings() {
    val context = LocalContext.current
    val repository = remember { EmojiRepository.get(context) }
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(repository.installed()) }
    var version by remember { mutableStateOf(repository.version()) }
    var automatic by remember { mutableStateOf(repository.automatic()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    UiText(if (installed) "Unicode $version · Installed" else "Full emoji pack · Not installed")
    UiText("Only emoji supported by this device are shown. Other apps and recipients may have different emoji support.")
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    Row {
        Button({
            busy = true; message = ""
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { if (installed) repository.update() else { repository.restoreBundled(); requireNotNull(repository.load()) } } }
                installed = repository.installed(); version = repository.version(); busy = false
                message = result.fold({ "Up to date · ${it.entries.size} emoji" }, { "Download failed. Your previous pack is preserved." })
            }
        }, enabled = !busy) { UiText(if (installed) "Check for updates" else "Enable full emoji") }

    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        UiText("Automatic updates", Modifier.weight(1f))
        Switch(automatic, { automatic = it; repository.setAutomatic(it) })
    }
    if (message.isNotEmpty()) UiText(message, color = MaterialTheme.colorScheme.primary)
}
