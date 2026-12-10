package com.example.myapplication

import android.content.Context
import android.app.Activity
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class DayTwoRegressionTest {
    private lateinit var store: KeyboardPreferences
    @Before fun setup() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE).edit().clear().commit()
        store = KeyboardPreferences(activity)
    }
    @Test fun fadingIsContinuousMonotonicAndEndsAtRequestedTime() {
        val values = (0..1500 step 100).map { PressFade.level(100L + it, 100L, 1500) }
        assertEquals(1f, values.first()); assertEquals(0f, values.last())
        assertTrue(values.zipWithNext().all { (a, b) -> a > b })
        assertEquals(.5f, PressFade.level(850, 100, 1500), .0001f)
        assertEquals(0f, PressFade.level(100, 100, 0))
    }
    @Test fun newDefaultsUseRightForDeletionAndLeftForShiftModes() {
        val zones = defaultZones(2, false)
        assertEquals(ActionType.CAPS_LOCK, zones[0].left.type)
        assertEquals(ActionType.SHIFT_ONCE, zones[0].right.type)
        assertEquals(ActionType.BACKSPACE, zones[1].left.type)
        assertEquals(ActionType.DELETE_WORD, zones[1].right.type)
        val state = ShiftState(); state.lock(); state.once(); state.typed("a")
        assertFalse(state.active)
    }
    @Test fun customGestureAssignmentsArePreservedOnUpgrade() {
        val custom = store.load().copy(splitZones = false, zones = listOf(ZoneActions(KeyAction(ActionType.SETTINGS)), ZoneActions(KeyAction(ActionType.ENTER))))
        store.save(custom)
        assertEquals(custom.zones, store.load().zones)
    }
    @Test fun topLettersSwipeUpForCapitalsAndDownForDigits() {
        KeyboardLanguages.all.forEach { language ->
            val layout = DefaultKeyboardLayouts.get(language.id)
            val top = layout.keys.filter { it.y == 0f && it.tap.type == ActionType.TEXT }.sortedBy { it.x }
            top.take(10).forEachIndexed { index, key ->
                assertEquals(((index + 1) % 10).toString(), key.down.text)
                val upper = key.tap.text.uppercase(java.util.Locale.forLanguageTag(language.id))
                if (upper != key.tap.text && language.id != "ar") assertEquals(upper, key.up.text)
                assertFalse(key.up.text.matches(Regex("[0-9]+")))
            }
            assertTrue(layout.keys.filter { it.y == layout.rows - 1 }.none { it.tap.text == "/" })
        }
    }
    @Test fun numpadHasEightColumnsOneEnterAndNoUnusedMainCells() {
        val layout = DefaultKeyboardLayouts.get("numbers")
        assertEquals(8f, layout.columns); assertEquals(5f, layout.rows)
        assertEquals(1, layout.keys.count { it.tap.type == ActionType.ENTER })
        for (row in 0..3) {
            val keys = layout.keys.filter { it.y == row.toFloat() }
            assertEquals(8.0, keys.sumOf { it.width.toDouble() }, .0001)
            assertTrue(keys.all { it.up.type != ActionType.NONE && (it.up.type != ActionType.TEXT || it.up.text.isNotEmpty()) })
        }
        assertEquals("789", layout.keys.filter { it.y == 0f && it.x in 4f..6f }.sortedBy { it.x }.joinToString("") { it.label })
    }
    @Test fun actualImeHeightStaysFixedAcrossLettersNumbersAndDownloadedEmoji() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val emoji = com.example.myapplication.emoji.EmojiRepository.get(activity)
        emoji.update { javaClass.getResource("/emoji-test.txt")!!.readBytes() }
        val service = Robolectric.buildService(com.example.myapplication.ime.SoulInputMethodService::class.java).create().get()
        try {
            val info = android.view.inputmethod.EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT }
            service.onStartInput(info, false)
            val root = service.onCreateInputView() as android.widget.FrameLayout
            activity.setContentView(root)
            service.onStartInputView(info, false)
            val body = root.getChildAt(0) as android.widget.LinearLayout
            val keyboard = body.getChildAt(1) as SoulKeyboardView
            fun height(): Int {
                root.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(2000, android.view.View.MeasureSpec.AT_MOST))
                root.layout(0, 0, root.measuredWidth, root.measuredHeight)
                return root.measuredHeight
            }
            val letters = height()
            keyboard.onAction(KeyAction(ActionType.NUMPAD))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(letters, height())
            keyboard.onAction(KeyAction(ActionType.EMOJI))
            val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5)
            while (keyboard.visibility != android.view.View.GONE && System.nanoTime() < deadline) {
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(10)
            }
            assertEquals(android.view.View.GONE, keyboard.visibility)
            assertEquals(letters, height())
            keyboard.onAction(KeyAction(ActionType.CLIPBOARD))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(android.view.View.GONE, keyboard.visibility)
            assertTrue(body.getChildAt(2) is com.example.myapplication.clipboard.ClipboardBrowserView)
            assertEquals(letters, height())
            (body.getChildAt(2) as android.widget.LinearLayout).getChildAt(0).performClick()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(android.view.View.VISIBLE, keyboard.visibility)
            assertEquals(letters, height())
        } finally { service.onDestroy(); emoji.delete() }
    }

    @Test fun zoneShadesAndAppearancePreferencesPersist() {
        val options = store.load().copy(keyOpacity = 35, showZones = true, zoneColor = 0xFF336699.toInt(), feedbackMillis = 700, columns = 4, splitZones = true, zones = defaultZones(4, true))
        store.save(options)
        assertEquals(options.keyOpacity, store.load().keyOpacity)
        assertTrue(store.load().showZones); assertEquals(options.zoneColor, store.load().zoneColor)
        val shades = ZoneBackdrop.colors(options.zoneColor, 8)
        assertEquals(8, shades.distinct().size)
        assertTrue(shades.map { android.graphics.Color.red(it) }.zipWithNext().all { (a, b) -> b >= a })
    }
    @Test fun multiLanguageExportImportKeepsLanguageKeysAndSwipeActions() {
        val source = listOf(store.shareLayout("ar"), store.shareLayout("tr"), store.shareLayout("numbers"))
        val decoded = LayoutTransfer.read(LayoutTransfer.encode(source).byteInputStream(Charsets.UTF_8))
        assertEquals(source, decoded)
        val beforeArabic = store.layout("ar")
        val added = store.importLayouts(decoded)
        assertEquals(listOf("ar", "tr"), added.map { it.language })
        assertEquals(source[0].layout, store.layout(added[0].id))
        assertEquals(source[1].layout, store.layout(added[1].id))
        assertEquals(beforeArabic, store.layout("ar"))
        assertEquals("ar", store.activeLayout("ar"))
        store.useLayout(added[1].id)
        assertEquals(added[1].id, store.activeLayout("tr"))
    }
    @Test fun badLanguageVersionAndOverlappingKeysRejectWholeFile() {
        val base = LayoutTransfer.encode(listOf(store.shareLayout("ar"), store.shareLayout("en")))
        val badLanguage = JSONObject(base).apply { getJSONArray("layouts").getJSONObject(1).put("language", "unknown") }.toString()
        val badVersion = JSONObject(base).put("version", 99).toString()
        val badKeys = JSONObject(base).apply {
            val keys = getJSONArray("layouts").getJSONObject(1).getJSONObject("layout").getJSONArray("keys")
            keys.getJSONObject(1).put("x", keys.getJSONObject(0).getDouble("x"))
        }.toString()
        listOf(badLanguage, badVersion, badKeys).forEach { assertTrue(runCatching { LayoutTransfer.decode(it) }.isFailure) }
        assertTrue(store.profiles().isEmpty())
    }
    @Test fun importNeverPartiallyWritesInvalidPackage() {
        val valid = store.shareLayout("ar")
        val invalid = valid.copy(language = "xx")
        assertTrue(runCatching { store.importLayouts(listOf(valid, invalid)) }.isFailure)
        assertTrue(store.profiles().isEmpty())
        assertFalse(store.prefs.contains("layout_ar"))
    }
}
