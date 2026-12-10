package com.example.myapplication.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.myapplication.keyboard.KeyboardLanguages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun LayoutTransferControls(store: KeyboardPreferences, current: String, onImported: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingFile by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<List<SharedLayout>?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val path = pendingFile; pendingFile = null
        if (uri == null) { path?.let { File(it).delete() }; busy = false }
        else if (path != null) scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { output -> File(path).inputStream().use { it.copyTo(output) } }
            }.also { File(path).delete() } }
            busy = false; message = if (result.isSuccess) "Exported with language information" else "Could not save the file"
        } else { busy = false; message = "Please start the export again" }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)!!.use(LayoutTransfer::read) } }
                busy = false
                result.onSuccess { pending = it; message = "" }.onFailure { message = "Cannot import: " + (it.message ?: "invalid layout file").take(160) }
            }
        }
    }
    fun save(ids: List<String>) {
        exportMenu = false; busy = true
        val entries = ids.map(store::shareLayout)
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching {
                val encoded = LayoutTransfer.encode(entries)
                File.createTempFile("soul-layouts-", ".json", context.cacheDir).also { it.writeText(encoded, Charsets.UTF_8) }
            } }
            result.onSuccess { pendingFile = it.path; export.launch("Soul-Keyboard-layouts.json") }
                .onFailure { busy = false; message = it.message ?: "Export failed" }
        }
    }
    Row {
        Box {
            CompactButton({ exportMenu = true }, enabled = !busy) { UiText("Export ▾") }
            DropdownMenu(exportMenu, { exportMenu = false }) {
                DropdownMenuItem(text = { UiText("This layout") }, onClick = { save(listOf(current)) })
                DropdownMenuItem(text = { UiText("All layouts") }, onClick = { save(KeyboardLanguages.all.map { it.id } + listOf("numbers") + store.profiles().map { it.id }) })
            }
        }
        CompactButton({ import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !busy) { UiText("Import") }
    }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (message.isNotEmpty()) UiText(message, style = MaterialTheme.typography.bodySmall)
    pending?.let { entries ->
        AlertDialog(onDismissRequest = { pending = null }, title = { UiText("Import ${entries.size} layouts?") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                entries.forEach { UiText(it.title + " · " + (it.language?.let { id -> KeyboardLanguages.get(id).title } ?: it.kind)) }
                UiText("Letter layouts are added as new copies. Numbers and compact emoji replace those shared pages if included.")
            }
        }, confirmButton = { CompactButton({
            runCatching { store.importLayouts(entries) }.onSuccess { onImported(); message = "Imported. Choose Use this layout to activate a letter layout." }
                .onFailure { message = it.message ?: "Import failed" }
            pending = null
        }) { UiText("Import") } }, dismissButton = { CompactButton({ pending = null }) { UiText("Cancel") } })
    }
}
