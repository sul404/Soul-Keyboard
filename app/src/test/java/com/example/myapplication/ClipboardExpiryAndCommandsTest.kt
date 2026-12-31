package com.example.myapplication

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ImageButton
import com.example.myapplication.clipboard.*
import com.example.myapplication.keyboard.*
import com.example.myapplication.ime.EditorCommands
import com.example.myapplication.settings.KeyboardPreferences
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ClipboardExpiryAndCommandsTest {
    private lateinit var activity: Activity
    @Before fun setup() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        listOf("clipboard_history", "soul_keyboard").forEach { activity.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }
    @Test fun expiryRemovesOnlyUnpinnedEntriesAndPinSurvivesRestart() {
        var time = System.currentTimeMillis()
        val history = ClipboardHistory(activity) { time }
        history.capture(ClipData.newPlainText("", "keep")); history.togglePin("keep")
        history.capture(ClipData.newPlainText("", "expire"))
        time += ClipboardHistory.TTL - 1
        assertEquals(2, history.entries().size)
        time++
        assertEquals(listOf("keep"), history.entries())
        val reload = ClipboardHistory(activity) { time }
        assertTrue(reload.records().single().pinned)
        reload.togglePin("keep")
        time += ClipboardHistory.TTL
        assertTrue(reload.entries().isEmpty())
    }
    @Test fun allTwentyPinsAreProtectedAndUnpinnedOldestIsEvicted() {
        val history = ClipboardHistory(activity)
        repeat(20) { history.capture(ClipData.newPlainText("", "pin $it")); history.togglePin("pin $it") }
        assertFalse(history.capture(ClipData.newPlainText("", "overflow")))
        assertEquals(20, history.entries().size)
        assertTrue(history.records().all { it.pinned })
        history.togglePin("pin 0")
        assertTrue(history.capture(ClipData.newPlainText("", "new copy")))
        assertEquals(20, history.entries().size)
        assertFalse("pin 0" in history.entries())
        assertEquals("new copy", history.entries().last())
        assertTrue(history.records().take(19).all { it.pinned })
    }
    @Test fun previousVersionHistoryMigratesOnceAndExpires() {
        var time = System.currentTimeMillis()
        val values = JSONArray((0 until 50).map { "old $it" })
        activity.getSharedPreferences("clipboard_history", Context.MODE_PRIVATE).edit().putString("items", values.toString()).commit()
        val history = ClipboardHistory(activity) { time }
        assertEquals(20, history.entries().size)
        time += ClipboardHistory.TTL
        assertTrue(ClipboardHistory(activity) { time }.entries().isEmpty())
    }
    @Test fun clipboardHasArrowOnlyAndStarPinsWithoutPasting() {
        val history = ClipboardHistory(activity)
        history.capture(ClipData.newPlainText("", "first")); history.capture(ClipData.newPlainText("", "second"))
        var pasted = false; var returned = false
        val browser = ClipboardBrowserView(activity, history, KeyboardTheme(), { pasted = true }, { returned = true })
        assertTrue(browser.getChildAt(0) is ImageButton)
        browser.getChildAt(0).performClick(); assertTrue(returned)
        val list = browser.getChildAt(1) as ListView
        val row = list.adapter.getView(1, null, list) as LinearLayout
        row.getChildAt(1).performClick()
        assertFalse(pasted)
        assertEquals("first", history.records().first().text)
        assertTrue(history.records().first().pinned)
    }
    @Test fun editorNativeActionsArePreferredAndFallbackUsesCorrectShortcuts() {
        val events = mutableListOf<KeyEvent>(); val ids = mutableListOf<Int>()
        var supported = true
        val connection = object : BaseInputConnection(View(activity), true) {
            override fun performContextMenuAction(id: Int): Boolean { ids += id; return supported }
            override fun sendKeyEvent(event: KeyEvent): Boolean { events += event; return true }
        }
        assertTrue(EditorCommands.perform(connection, ActionType.UNDO))
        assertEquals(listOf(android.R.id.undo), ids); assertTrue(events.isEmpty())
        supported = false
        assertTrue(EditorCommands.perform(connection, ActionType.REDO))
        assertEquals(listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP), events.map { it.action })
        assertTrue(events.all { it.keyCode == KeyEvent.KEYCODE_Z && it.isCtrlPressed && it.isShiftPressed })
        supported = true
        listOf(ActionType.SELECT_ALL, ActionType.COPY, ActionType.PASTE).forEach { EditorCommands.perform(connection, it) }
        assertEquals(listOf(android.R.id.selectAll, android.R.id.copy, android.R.id.paste), ids.takeLast(3))
    }
    @Test fun defaultShortcutsAndNumpadSymbolsAreCompleteAndEditable() {
        KeyboardLanguages.all.forEach { language ->
            val keys = DefaultKeyboardLayouts.get(language.id).keys
            assertEquals(ActionType.SELECT_ALL, keys.single { it.tap.type == ActionType.ENTER }.up.type)
            val period = keys.single { it.tap.type == ActionType.CLIPBOARD }
            assertEquals(ActionType.COPY, period.down.type); assertEquals(ActionType.PASTE, period.up.type)
            assertEquals(ActionType.UNDO, keys.single { it.tap.type == ActionType.NUMPAD }.down.type)
            assertEquals(ActionType.REDO, keys.single { it.tap.type == ActionType.BACKSPACE }.down.type)
        }
        val numberKeys = DefaultKeyboardLayouts.get("numbers").keys.filter { it.y < 4 && it.tap.type == ActionType.TEXT }
        val existing = numberKeys.flatMap { listOf(it.tap.text, it.up.text) }
        val down = numberKeys.map { it.down.text }
        assertTrue(listOf("↑", "↓", "←", "→").all { it in down })
        assertTrue(down.all { it.isNotEmpty() && it !in existing }); assertEquals(down.size, down.distinct().size)
        val prefs = KeyboardPreferences(activity)
        val copyId = prefs.createLayout("Shortcuts", "en").id
        val layout = prefs.layout(copyId)
        val enter = layout.keys.single { it.tap.type == ActionType.ENTER }
        prefs.saveLayout(copyId, layout.copy(keys = layout.keys.map { if (it.id == enter.id) it.copy(down = KeyAction()) else it }))
        assertEquals(ActionType.NONE, prefs.layout(copyId).keys.single { it.id == enter.id }.down.type)
        assertEquals(enter.down, prefs.layout("en").keys.single { it.id == enter.id }.down)
    }
    @Test fun vectorIconsLoadForEveryFunctionalAction() {
        ActionType.entries.forEach { action ->
            val id = KeyboardIcons.resource(action)
            if (id != 0) assertNotNull(KeyboardIcons.drawable(activity, id))
        }
    }
}
