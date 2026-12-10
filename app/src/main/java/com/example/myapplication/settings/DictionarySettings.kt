package com.example.myapplication.settings

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import com.example.myapplication.suggestions.DictionaryFiles

@Composable
fun DictionarySettings() {
    UiText("Word dictionaries are included and work automatically offline.", style = MaterialTheme.typography.bodySmall)
    DictionaryFiles.entries.forEach { entry -> UiText(entry.title) }
}
