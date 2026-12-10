package com.example.myapplication
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.activity.enableEdgeToEdge
import com.example.myapplication.settings.SoulSettingsScreen

class MainActivity : ComponentActivity() {
    private var pageRequest by mutableIntStateOf(0)
    private var requestedPage by mutableIntStateOf(0)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent); requestedPage = intent.getIntExtra("tab", 0); pageRequest++
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedPage = intent.getIntExtra("tab", 0)
        enableEdgeToEdge()
        setContent {
            SoulSettingsScreen(
                initialTab = requestedPage, pageRequest = pageRequest,
                onEnableKeyboard = { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
                onChooseKeyboard = { getSystemService(InputMethodManager::class.java).showInputMethodPicker() },
            )
        }
    }
}

