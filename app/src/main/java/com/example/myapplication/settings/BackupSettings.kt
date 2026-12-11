package com.example.myapplication.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BackupSettings(onRestored: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var includeClipboard by rememberSaveable { mutableStateOf(false) }
    var exportClipboard by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<SettingsBackup.Snapshot?>(null) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val exportWithClipboard = exportClipboard
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val data = SettingsBackup.encode(context, exportWithClipboard)
                        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(data) }
                    }
                }
                busy = false
                message = if (result.isSuccess) "Backup saved." else "Could not save the backup."
            }
        }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { checkNotNull(context.contentResolver.openInputStream(uri)).use(SettingsBackup::read) }
                }
                busy = false
                pending = result.getOrNull()
                message = if (result.isSuccess) "" else "This file is not a valid Soul Keyboard backup."
            }
        }
    }

    HorizontalDivider()
    UiText("Backup & restore", style = MaterialTheme.typography.titleMedium)
    UiText("Save layouts, drafts, appearance and preferences to a JSON file.")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(includeClipboard, { includeClipboard = it }, enabled = !busy)
        UiText("Include clipboard history as readable text")
    }
    Row {
        CompactButton({
            exportClipboard = includeClipboard
            saveFile.launch("Soul-Keyboard-backup.json")
        }, enabled = !busy) { UiText("Save backup") }
        CompactButton({
            openFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        }, enabled = !busy) { UiText("Restore backup") }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (message.isNotEmpty()) UiText(message)

    pending?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { UiText("Restore this backup?") },
            text = {
                UiText(if (snapshot.includesClipboard) {
                    "This replaces your saved layouts, appearance, preferences and clipboard history."
                } else {
                    "This replaces your saved layouts, appearance and preferences."
                })
            },
            confirmButton = {
                CompactButton({
                    pending = null
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { SettingsBackup.restore(context, snapshot) } }
                        busy = false
                        message = if (result.isSuccess) "Backup restored." else "Could not restore the backup."
                        if (result.isSuccess) onRestored()
                    }
                }) { UiText("Restore") }
            },
            dismissButton = { CompactButton({ pending = null }) { UiText("Cancel") } },
        )
    }
}
