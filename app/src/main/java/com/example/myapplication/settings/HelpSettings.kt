package com.example.myapplication.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.myapplication.emoji.EmojiCatalog

@Composable
fun HelpSettings() {
    val context = LocalContext.current
    var license by remember { mutableStateOf<String?>(null) }
    fun open(url: String) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    HelpSection("Typing & shortcuts", listOf(
        "Tap to type. Swipe up for capitals; swipe down on the top row for digits and on the next row for symbols. Small labels show the available actions.",
        "Hold Space or Backspace to repeat. Tap ∧ for one capital; hold it for Caps Lock. Repeat the same Shift gesture to turn it off.",
        "Upper right: Undo / Redo (five local edits). Upper left: one-handed left / right. Portrait uses 85% width; landscape uses half width. Each orientation remembers its own side. Any hand gesture first returns an active one-handed keyboard to the center; swipe again to move to that side. Lower right: delete character / word. Lower left: swipe left for Emoji or right for Numbers. Tap an arrow in Gestures to change its action.",
        "Tap the Clipboard key beside Space to open Clipboard. Tap a row to paste its complete text. Hold a row, then choose Delete to remove it; Cancel keeps it.",
        "Swipe up on Enter for Select all or down for the keyboard picker. Swipe right or left on Space to cycle enabled layouts. On Clipboard, swipe down to Copy and up to Paste. Swipe down on 123 for Undo, and down on Backspace for Redo. These actions can be reassigned in Layouts or Gestures. Undo/Redo keeps up to five Soul edits in memory for the current field. Passwords and editors that do not expose bounded editable text are excluded.",
        "Swipe up on 123 for Settings. The right end of the suggestion bar shows the last typed character or horizontal swipe action."))
    HelpSection("Edit & share layouts", listOf(
        "Tap a key to edit. Drag onto another key to swap slots. Use the top and bottom buttons to add rows. Key width is freely adjustable with a slider or decimal value. Row settings control offset, width, order and deletion. Use + above or below to add a row. Undo reverses one edit.",
        "Create a layout with a name and language, then select Use this layout. Reset restores defaults. App updates preserve edited layouts. Hide Shift and Backspace in Layouts leaves their original spaces empty.",
        "Export stores language, keys, actions and row settings in a UTF-8 file. Import checks the whole file first. Letter layouts become new copies; shared number/emoji pages are replaced only after confirmation."))
    HelpSection("Appearance & feedback", listOf(
        "Appearance contains the live preview, color palette, the background gradient, sound, vibration and highlight duration. Set sound or vibration to zero to disable it.",
        "Pressed keys transition toward the fade-out color and gradually return to normal. Both highlight colors start the same. Key opacity defaults to 50%; press highlight opacity is independent. Each theme includes a gradient base color. Add custom opens a name and color editor. Confirm with OK to add its gradient tile beside the presets; the active tile has an outline. Use Edit custom to revise it, or export and import a theme file.",
        "Settings follow the phone language and system light/dark theme by default, with Black and Silver overrides; the custom theme only changes the keyboard and its preview. The preview appears under Pages, and the palette offers 104 swatches plus hex input. The theme gradient covers the keyboard, suggestions, emoji and the bottom gap. It can move gently as you type. All pages share the selected height. Assign One hand: left, One hand: right, or Full width to a zone swipe in Gestures."))
    HelpSection("Downloads & privacy", listOf(
        "Enable suggestions in Suggestions; adjust their font and height in Appearance. Dictionaries provide offline suggestions. Ordinary typing stays on the device. Soul Translate sends only explicitly requested translations when necessary. Clipboard history stores up to 20 text entries locally; password fields and clips marked sensitive are not captured. Capture works while Soul Keyboard is visible. Star an entry to keep it at the top until you unpin or delete it. Unpinned entries expire after four hours; background removal may be deferred by Android while idle. Pinned entries count toward the limit; if all 20 are pinned, new copies remain in the system clipboard but are not added to history.",
        "More on the emoji page opens download settings until the catalog is installed. Unicode emoji and all supported word dictionaries are bundled and available offline from installation. All features are included. The emoji browser remembers the last category and scroll position. Automatic updates check weekly when opened. Updates preserve your browsing position. Newer symbols may need a newer system font."))
    HelpSection("Sentence translation", listOf(
        "With Soul Translate enabled, choose IQ for light Iraqi Arabic or AR for Standard Arabic. Tap Translate to preview your sentence, hold the result to read the full translation or tap to insert. Only unmatched sentences are sent to Cloudflare after you request a translation. With Soul off, ML Kit translates on this device.",
        "Enable Sentence translation in Suggestions. Tap the translation icon in the suggestion bar, choose the two languages and use Download to get their models over Wi-Fi. No language downloads automatically.",
        "In ML Kit mode, type the original sentence in the rounded field inside the translation toolbar. Its translation updates directly in your message. The check icon finishes the sentence. Moving the message cursor stops translation. Common Arabic dialect expressions and a small set of typing errors are normalized locally; unfamiliar wording may still need editing."))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            UiText("Sources & licenses", style = MaterialTheme.typography.titleMedium)
            UiText("Word dictionaries, translation, icons and emoji sources.")
            listOf("AOSP Dictionaries · Helium314" to "https://codeberg.org/Helium314/aosp-dictionaries",
                "Compiled dictionary files · Julow" to "https://github.com/Julow/Unexpected-Keyboard-dictionaries",
                "cdict suggestion engine" to "https://github.com/Julow/cdict",
                "Google ML Kit offline translation" to "https://developers.google.com/ml-kit/language/translation",
                "Lucide interface icons · ISC / MIT" to "https://lucide.dev/license",
                "Unicode emoji data" to EmojiCatalog.SOURCE).forEach { (title, url) ->
                CompactButton({ open(url) }) { UiText(title) }
            }
            CompactButton({ license = "Dictionary-wordlist-sources.txt" }) { UiText("Word-list attributions") }
            CompactButton({ license = "Dictionary-license.txt" }) { UiText("Dictionary repository license") }
            CompactButton({ license = "Dictionary-source.txt" }) { UiText("Dictionary sources") }
            CompactButton({ license = "Lucide.txt" }) { UiText("Icon licenses") }
            Row {
                CompactButton({ license = "Unicode.txt" }) { UiText("Unicode license") }
                CompactButton({ license = "cdict-MIT.txt" }) { UiText("cdict license") }
            }
        }
    }
    license?.let { file ->
        val text = remember(file) { context.assets.open("licenses/" + file).bufferedReader().use { it.readText() } }
        AlertDialog(onDismissRequest = { license = null }, title = { UiText("License") },
            text = { UiText(text, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { CompactButton({ license = null }) { UiText("Close") } })
    }
}

@Composable
private fun HelpSection(title: String, points: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton({ expanded = !expanded }, Modifier.fillMaxWidth()) {
                UiText(title, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Start)
                UiText(if (expanded) "−" else "+")
            }
            if (expanded) points.forEach { UiText("•  " + it) }
        }
    }
}