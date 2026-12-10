package com.example.myapplication

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.widget.LinearLayout
import android.view.inputmethod.EditorInfo
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
import com.example.myapplication.suggestions.*
import com.example.myapplication.ime.SoulInputMethodService
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LayoutAndSuggestionsStabilityTest {
    private lateinit var activity: Activity
    @Before fun setup() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.getSharedPreferences("soul_keyboard", Context.MODE_PRIVATE).edit().clear().commit()
    }
    @Test fun everyLanguageHasThreeNaturalLetterRowsWithEveryPrimaryCharacter() {
        KeyboardLanguages.all.forEach { language ->
            val layout = DefaultKeyboardLayouts.get(language.id)
            assertNull(language.id, layout.validate()); assertEquals(4f, layout.rows)
            for (row in 0..3) {
                val keys = layout.keys.filter { it.y == row.toFloat() }.sortedBy { it.x }
                val grid = layout.row(row)
                assertEquals(grid.start(layout.columns), keys.first().x)
                assertEquals(grid.start(layout.columns) + grid.cells, keys.last().x + keys.last().width)
                if (keys.all { it.tap.type == ActionType.TEXT } && row < 3) assertTrue(keys.all { it.width == 1f })
                assertTrue(keys.zipWithNext().all { (left, right) -> left.x + left.width == right.x })
                assertTrue(keys.all { GridEditing.isQuarter(it.width) })
            }
            if (language.id != "ar") {
                val chars = layout.keys.filter { it.tap.type == ActionType.TEXT && it.tap.text.any(Char::isLetter) }.map { it.tap.text }.sorted()
                assertEquals(language.lines.joinToString("").map { it.toString() }.sorted(), chars)
            }
        }
        val arabic = DefaultKeyboardLayouts.get("ar")
        assertEquals("،", arabic.keys.single { it.tap.text == "ظ" }.down.text)
        assertEquals(1, arabic.keys.count { it.down.text == "،" || it.up.text == "،" })
    }
    @Test fun stockBottomGapUpdatesOnceButExplicitNewChoicesRemain() {
        val store = KeyboardPreferences(activity)
        store.prefs.edit().putInt("bottomGapQuarters", 4).commit()
        assertEquals(2, store.load().bottomGapQuarters)
        store.save(store.load().copy(bottomGapQuarters = 2))
        assertEquals(2, store.load().bottomGapQuarters)
        store.prefs.edit().remove("bottomGapDefaultVersion").putInt("bottomGapQuarters", 0).commit()
        assertEquals(0, store.load().bottomGapQuarters)
    }
    @Test fun unchangedStatusDoesNotRecreateViewsAndSuggestionCallbacksStayFresh() {
        val view = CandidatesView(activity)
        activity.setContentView(view)
        view.style(KeyboardTheme(), 18)
        view.show(emptyList(), "Download dictionary: English")
        shadowOf(Looper.getMainLooper()).idle()
        val row = view.getChildAt(0) as LinearLayout
        val original = row.getChildAt(0)
        repeat(20) { view.show(emptyList(), "Download dictionary: English"); shadowOf(Looper.getMainLooper()).idle() }
        assertSame(original, row.getChildAt(0))
        var selected = ""
        view.show(listOf("hello")) { selected = "old" }
        shadowOf(Looper.getMainLooper()).idle()
        val candidate = row.getChildAt(0)
        view.show(listOf("hello")) { selected = "new" }
        shadowOf(Looper.getMainLooper()).idle()
        assertSame(candidate, row.getChildAt(0)); candidate.performClick(); assertEquals("new", selected)
    }
    @Test fun missingDictionaryDoesNotQueueSearchesOrFlashStatusOnSelectionUpdates() {
        DictionaryRepository.get(activity).uninstall("en_US")
        val service = Robolectric.buildService(SoulInputMethodService::class.java).create().get()
        try {
            val info = EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT; initialSelStart = 0; initialSelEnd = 0 }
            ReflectionHelpers.setField(service, "mInputEditorInfo", info)
            service.onStartInput(info, false)
            val root = service.onCreateInputView() as android.widget.FrameLayout
            activity.setContentView(root); service.onStartInputView(info, false)
            shadowOf(Looper.getMainLooper()).idle()
            val body = root.getChildAt(0) as LinearLayout
            val row = (body.getChildAt(0) as CandidatesView).getChildAt(0) as LinearLayout
            val original = row.getChildAt(0)
            assertNotNull(original)
            repeat(8) {
                service.onUpdateSelection(it, it, it + 1, it + 1, -1, -1)
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(60))
                assertSame(original, row.getChildAt(0))
                assertNull(ReflectionHelpers.getField<Any?>(service, "query"))
            }
        } finally { service.onDestroy() }
    }
}
