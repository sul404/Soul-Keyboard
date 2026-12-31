package com.example.myapplication

import android.app.Activity
import android.content.ClipData
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.clipboard.ClipboardHistory
import com.example.myapplication.keyboard.ActionType
import com.example.myapplication.keyboard.KeyAction
import com.example.myapplication.keyboard.KeyboardTheme
import com.example.myapplication.settings.SettingsBackup
import com.example.myapplication.translation.*
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class SoulTranslateTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val prefs = activity.getSharedPreferences("soul_keyboard",0)

    @Test fun allEnglishPhrasesMatchBothRegisters() {
        val dictionary = SoulPhrases.load(activity)
        val rows = JSONArray(activity.assets.open("soul-phrases.json").bufferedReader().use { it.readText() })
        assertEquals(402,rows.length())
        repeat(rows.length()) {
            val r = rows.getJSONArray(it)
            assertEquals(r.getString(1), dictionary.lookup(r.getString(0),"en","ar"))
            assertEquals(r.getString(2), dictionary.lookup(r.getString(0),"en","ar-IQ"))
        }
    }
    @Test fun inputAliasesQuestionsAndMixedMessages() {
        val d = SoulPhrases.load(activity)
        assertEquals("أحتاج الملف هسه.",d.lookup("I need the file now.","auto","ar-IQ"))
        assertEquals("أحتاج إلى الملف الآن.",d.lookup("I need the file now.","en","ar"))
        assertEquals("ممكن نلتقي باچر؟",d.lookup("Can we meet tomorrow?","en","ar-IQ"))
        assertEquals("Have you arrived?",d.lookup("وصلت؟","ar-IQ","en"))
        assertEquals("I've arrived",d.lookup("وصلت","auto","en"))
        assertEquals("Hello, how are you?", d.lookup("هلا، شلونچ؟","auto","en"))
        assertEquals("Send me your location 📍", d.lookup("دزلي اللوكيشن 📍","auto","en"))
        assertNull(d.lookup("Hello, please book a new ticket for me","auto","ar-IQ"))
        assertNull(d.lookup("No","es","ar-IQ"))
    }
    @Test fun bengaliAndIndonesianRoundTripInBothDirections() {
        val d = SoulPhrases.load(activity)
        val rows = JSONArray(activity.assets.open("soul-phrases.json").bufferedReader().use { it.readText() })
        var extended = 0
        repeat(rows.length()) {
            val row = rows.getJSONArray(it)
            if (row.getString(3).isNotEmpty()) {
                extended++
                for ((idx, code) in listOf(3 to "bn", 4 to "id")) {
                    val local = row.getString(idx)
                    assertEquals(local, d.lookup(row.getString(0),"en",code))
                    assertEquals(local, d.lookup(row.getString(2),"ar-IQ",code))
                    assertEquals(row.getString(0),d.lookup(local,code,"en"))
                    assertEquals(row.getString(1),d.lookup(local,"auto","ar"))
                    assertEquals(code, SoulService.payload(SoulRequest(local, "auto", code)).getString("target"))
                }
            }
        }
        assertEquals(64, extended)
        assertEquals("আপনি কেমন আছেন?", d.lookup("شلونچ؟","auto","bn"))
        assertEquals("Good morning. Thank you!", d.lookup("সুপ্রভাত। ধন্যবাদ!", "bn","en"))
        assertEquals("Selamat pagi, apa kabar?", d.lookup("صباح الخير، شلونك؟", "auto","id"))
        assertNull(d.lookup("Halo", "bn","ar"))
        assertNull(d.lookup("I have a meeting", "en","id"))
    }
    @Test fun memoryNeverCrossesLanguageTimeOrCapacity() {
        var time = 0L
        val memory = TranslationMemory { time }
        val r = SoulRequest("Same","en","ar-IQ")
        memory.remember(r,"a")
        assertNull(memory.find(r.copy(target="ar")))
        assertNull(memory.find(r.copy(source="auto")))
        assertEquals("a",memory.find(r))
        time = 600_000L
        assertNull(memory.find(r))
        repeat(33) { memory.remember(r.copy(text = it.toString()),"sample") }
        assertNull(memory.find(r.copy(text="0")))
        assertEquals("sample",memory.find(r.copy(text="32")))
        memory.clear()
        assertNull(memory.find(r.copy(text="32")))
    }
    @Test fun credentialsStayOutOfHistoryBackupAndPayload() {
        val fake = "1a".repeat(32)
        assertTrue(SoulAccess.valid(fake))
        assertFalse(SoulAccess.valid("b".repeat(32)))
        assertFalse(ClipboardHistory(activity).capture(ClipData.newPlainText("",fake)))
        prefs.edit().putBoolean("soulTranslation",true).putString("soulSource","auto").putString("soulTarget","ar-IQ").commit()
        val backup = SettingsBackup.encode(activity,true).toString(Charsets.UTF_8)
        assertFalse(backup.contains(fake))
        assertTrue(backup.contains("soulTarget"))
        val data = SoulService.payload(SoulRequest("Only this sentence","auto","ar-IQ"))
        assertEquals(4,data.length())
        assertEquals("Only this sentence",data.getString("text"))
        assertThrows(TranslationFailure::class.java) { SoulService.payload(SoulRequest("x".repeat(1201),"auto","ar")) }
        assertThrows(TranslationFailure::class.java) { SoulService.payload(SoulRequest("hi","auto","unknown")) }
    }
    private val published = mutableListOf<String>()
    private fun panel(): TranslationPanel {
        prefs.edit().putBoolean("soulTranslation",true).putString("soulTarget","ar-IQ").commit()
        lateinit var panel: TranslationPanel
        panel = TranslationPanel(activity, KeyboardTheme(),"en",{published.add(it)}, {}, { fail("Must never press Send") }, {panel.dispose()}, {})
        activity.setContentView(panel)
        return panel
    }
    private fun TranslationPanel.type(s:String) = consume(KeyAction.text(s),false,Locale.ENGLISH)
    private fun TranslationPanel.action() = consume(KeyAction(ActionType.ENTER),false,Locale.ENGLISH)
    private fun TranslationPanel.drain() {
        val field = javaClass.getDeclaredField("session").apply { isAccessible=true }
        (field.get(this) as ExecutorService).submit {}.get(5,TimeUnit.SECONDS)
        shadowOf(Looper.getMainLooper()).idle()
    }
    @Test fun previewRequiresAnExplicitActionAndATapBeforeInsertion() {
        val p = panel()
        p.type("Can we meet tomorrow?")
        p.drain()
        val preview = p.getChildAt(1) as LinearLayout
        assertEquals(View.GONE,preview.visibility)
        assertTrue(published.isEmpty())
        p.action()
        p.drain()
        assertEquals(View.VISIBLE,preview.visibility)
        val result = preview.getChildAt(1) as TextView
        assertEquals("ممكن نلتقي باچر؟",result.text.toString())
        assertTrue(published.isEmpty())
        result.performClick()
        assertEquals(listOf("ممكن نلتقي باچر؟"),published)
    }
    @Test fun abandoningOrEditingRequestCannotInsertStaleTranslation() {
        val p = panel()
        p.type("Can we meet tomorrow?")
        p.action()
        p.type(" Later")
        p.drain()
        assertEquals(View.GONE,p.getChildAt(1).visibility)
        assertTrue(published.isEmpty())
        p.dispose()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(published.isEmpty())
    }

    @Test fun overlongPasteDoesNotInsertAPartialSentenceOrEraseSelection() {
        val p = panel()
        try {
            p.type("Send me your location")
            p.consume(KeyAction(ActionType.SELECT_ALL),false,Locale.ENGLISH)
            val clipboard = activity.getSystemService(android.content.ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText("", "q".repeat(2401)))
            p.consume(KeyAction(ActionType.PASTE),false,Locale.ENGLISH)
            val field = (p.getChildAt(0) as LinearLayout).getChildAt(2) as EditText
            assertEquals("Send me your location",field.text.toString())
            assertEquals(0,field.selectionStart)
            assertEquals(field.length(),field.selectionEnd)
            assertTrue(published.isEmpty())
        } finally { p.dispose() }
    }

    @Test fun previewBackRetainsOriginalAndEnterInsertsOnlyOnce() {
        val p = panel()
        p.type("I need the file now.")
        p.action()
        p.drain()
        val result = p.getChildAt(1) as LinearLayout
        result.getChildAt(0).performClick()
        val field = (p.getChildAt(0) as LinearLayout).getChildAt(2) as EditText
        assertEquals("I need the file now.",field.text.toString())
        assertEquals(View.GONE,result.visibility)
        assertTrue(published.isEmpty())
        p.action()
        p.drain()
        p.action()
        result.getChildAt(1).performClick()
        assertEquals(listOf("أحتاج الملف هسه."),published)
    }

    @Test fun cursorMovementBetweenPreviewAndInsertionLeavesHostUnchanged() {
        val editor = EditText(activity).apply { setText("draft"); setSelection(5) }
        activity.setContentView(editor)
        val connection = editor.onCreateInputConnection(EditorInfo())!!
        val bridge = DirectTranslation { connection }
        bridge.begin()
        editor.setSelection(0)
        assertFalse(bridge.publish("Hello"))
        bridge.finish()
        assertEquals("draft",editor.text.toString())
        editor.setSelection(5)
        bridge.begin()
        assertTrue(bridge.publish(" Hello"))
        bridge.finish()
        assertEquals("draft Hello",editor.text.toString())
    }
}
