package com.example.myapplication.settings

import android.content.Context
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import org.json.JSONObject

object SettingsStrings {
    private var arabic: Map<String, String>? = null
    @Synchronized fun text(context: Context, value: String, language: String): String {
        if (language != "ar") return value
        val map = arabic ?: run {
            val json = JSONObject(context.assets.open("ui-ar.json").bufferedReader().use { it.readText() })
            json.keys().asSequence().associateWith { json.getString(it) }.also { arabic = it }
        }
        map[value]?.let { return it }
        if (value.startsWith("• ")) return "• " + text(context, value.substring(2), language)
        if (value.contains("  ·  ")) return value.split("  ·  ").joinToString("  ·  ") { text(context, it, language) }
        if (value.endsWith(" ▾")) return text(context, value.removeSuffix(" ▾"), language) + " ▾"
        val prefixes = mapOf("Columns: " to "الأعمدة: ", "Language: " to "اللغة: ", "Installed: " to "تم التثبيت: ", "Imported " to "تم استيراد ", "Selected for " to "تم اختياره للغة ", "Cannot import: " to "تعذّر الاستيراد: ", "Row options " to "خيارات السطر ")
        prefixes.forEach { (prefix, translated) -> if (value.startsWith(prefix)) return translated + text(context, value.removePrefix(prefix), language) }
        if (value.startsWith("Delete row ") && value.endsWith(" and its keys?")) return "حذف السطر " + value.removePrefix("Delete row ").removeSuffix(" and its keys?") + " وأزراره؟"
        if (value.startsWith("Import ") && value.endsWith(" layouts?")) return "استيراد " + value.removePrefix("Import ").removeSuffix(" layouts?") + " تخطيطات؟"
        if (value.startsWith("Width in cells (0.1 to ")) return value.replace("Width in cells (0.1 to ", "العرض بالخانات (0.1 إلى ")
        if (value.startsWith("Unicode ")) return value.replace("Installed", "مضمّن وجاهز").replace("Bundled Unicode", "Unicode")
        if (value.startsWith("Up to date · ")) return value.replace("Up to date", "محدّث").replace("emoji", "إيموجي")
        return value
    }
}
@Composable
fun localized(value: String): String {
    val context = LocalContext.current
    val language = LocalConfiguration.current.locales[0].language
    return remember(value, language) { SettingsStrings.text(context, value, language) }
}
@Composable
fun UiText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null, style: TextStyle = LocalTextStyle.current) {
    androidx.compose.material3.Text(localized(text), modifier, color = color, fontSize = fontSize,
        fontWeight = fontWeight, textAlign = textAlign, style = style)
}
