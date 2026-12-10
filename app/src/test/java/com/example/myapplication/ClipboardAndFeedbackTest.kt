package com.example.myapplication

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.os.PersistableBundle
import android.view.View
import android.widget.ListView
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.clipboard.*
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ClipboardAndFeedbackTest {
    private lateinit var activity: Activity
    @Before fun setup() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        listOf("soul_keyboard", "clipboard_history").forEach { activity.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }
    @Test fun historyPreservesFullMultilineUnicodeDeduplicatesAndPersistsDeletion() {
        val history = ClipboardHistory(activity)
        val text = "Arabic العربية\nSecond line\t\"quoted\" 😀".repeat(50)
        assertTrue(history.capture(ClipData.newPlainText("", text)))
        assertFalse(history.capture(ClipData.newPlainText("", text)))
        assertEquals(listOf(text), ClipboardHistory(activity).entries())
        assertFalse(ClipboardHistory.preview(text).contains('\n'))
        assertTrue(ClipboardHistory.preview(text).length <= 300)
        history.delete(text)
        val reloaded = ClipboardHistory(activity)
        assertFalse(reloaded.capture(ClipData.newPlainText("", text)))
        assertTrue(reloaded.entries().isEmpty())
    }
    @Test fun sensitiveUrisAndOversizedClipsAreNotStoredAndHistoryIsBounded() {
        val history = ClipboardHistory(activity)
        val sensitive = ClipData.newPlainText("", "secret").apply {
            description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        }
        assertFalse(history.capture(sensitive))
        assertFalse(history.capture(ClipData.newRawUri("", android.net.Uri.parse("content://private/item"))))
        assertFalse(history.capture(ClipData.newPlainText("", "x".repeat(20001))))
        repeat(60) { history.capture(ClipData.newPlainText("", "item $it")) }
        assertEquals(20, history.entries().size)
        assertEquals("item 59", history.entries().first())
    }
    @Test fun browserPastesOriginalAndRequiresConfirmationForDeletion() {
        val history = ClipboardHistory(activity)
        val original = "First\nSecond\n".repeat(50)
        history.capture(ClipData.newPlainText("", original))
        var pasted = ""
        val browser = ClipboardBrowserView(activity, history, KeyboardTheme(), { pasted = it }, {})
        activity.setContentView(browser)
        val list = browser.getChildAt(1) as ListView
        val row = (list.adapter.getView(0, null, list) as LinearLayout).getChildAt(0) as TextView
        assertEquals(android.text.TextUtils.TruncateAt.END, row.ellipsize)
        assertFalse(row.text.contains('\n'))
        list.performItemClick(row, 0, 0)
        assertEquals(original, pasted)
        list.onItemLongClickListener!!.onItemLongClick(list, row, 0, 0)
        assertEquals(1, history.entries().size)
        (browser.getChildAt(2) as LinearLayout).getChildAt(0).performClick()
        assertEquals(1, history.entries().size)
        list.onItemLongClickListener!!.onItemLongClick(list, row, 0, 0)
        (browser.getChildAt(2) as LinearLayout).getChildAt(1).performClick()
        assertTrue(history.entries().isEmpty())
    }
    @Test fun allDefaultsHaveClipboardLanguageCodeAndPunctuation() {
        KeyboardLanguages.all.forEach { language ->
            val layout = DefaultKeyboardLayouts.get(language.id)
            assertNull(layout.validate())
            assertEquals(ActionType.SELECT_ALL, layout.keys.single { it.tap.type == ActionType.ENTER }.up.type)
            assertEquals(language.id.uppercase(java.util.Locale.ROOT), layout.keys.single { it.tap.type == ActionType.LANGUAGE }.label)
            val hints = layout.keys.flatMap { listOf(it.up.text, it.down.text) }
            listOf(if (language.id in listOf("ar", "fa", "ur")) "،" else ",", "'", "\"", ":").forEach { assertTrue("${language.id}: $it", it in hints) }
        }
        val arabic = DefaultKeyboardLayouts.get("ar")
        assertEquals("چ", arabic.keys.single { it.label == "ج" }.up.text)
        assertEquals("گ", arabic.keys.single { it.label == "ك" }.up.text)
        val numbers = DefaultKeyboardLayouts.get("numbers")
        assertEquals("=", numbers.keys.single { it.x == 7f && it.y == 3f }.tap.text)
        assertEquals("_", numbers.keys.single { it.x == 2f && it.y == 3f }.tap.text)
    }
    @Test fun highlightPassesThroughSecondColorAndReturnsToBase() {
        val base = 0xFF101010.toInt(); val start = 0xFFFF0000.toInt(); val end = 0xFF0000FF.toInt()
        assertEquals(start, PressFade.keyColor(base, start, end, 1f))
        assertEquals(end, PressFade.keyColor(base, start, end, .6f))
        assertEquals(base, PressFade.keyColor(base, start, end, 0f))
    }
    @Test fun sameShiftGestureTogglesOffAndFeedbackPreferencesRoundTrip() {
        val shift = ShiftState()
        shift.once(); shift.once(); assertFalse(shift.active)
        shift.lock(); shift.lock(); assertFalse(shift.active)
        val prefs = KeyboardPreferences(activity)
        assertEquals(50, prefs.load().keyOpacity)
        assertEquals(prefs.load().colors.pressed, prefs.load().colors.fadeColor)
        val options = prefs.load().copy(soundVolume = 25, vibrationStrength = 30, colors = KeyboardTheme(fadeColor = 0xFF22FF55.toInt()))
        prefs.save(options)
        assertEquals(options, prefs.load())
    }
}
