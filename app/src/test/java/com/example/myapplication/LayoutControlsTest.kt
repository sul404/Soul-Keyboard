package com.example.myapplication

import android.app.Activity
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class LayoutControlsTest {
    @Test fun freeWidthsSurviveSaveImportAndDragging() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val store = KeyboardPreferences(activity)
        val layout = KeyboardLayout(4f, 1f, listOf(KeySpec("a", "a", KeyAction.text("a"), x = .17f, y = 0f, width = 1.2f),
            KeySpec("b", "b", KeyAction.text("b"), x = 2f, y = 0f, width = .63f)), mapOf(0 to RowGrid(4)))
        assertNull(layout.validate()); store.saveLayout("en", layout); assertEquals(layout, store.layout("en"))
        val shared = SharedLayout("Decimal", "en", "letters", layout)
        assertEquals(shared, LayoutTransfer.decode(LayoutTransfer.encode(listOf(shared))).single())
        val moved = GridEditing.drop(layout, "a", 2.2f, .2f)!!
        assertNull(moved.validate()); assertEquals(1.2f, moved.keys.single { it.id == "a" }.width)
    }
    @Test fun hidingControlsReflowsOnlyTheirRowsAndKeepsAllLetters() {
        KeyboardLanguages.all.forEach { language ->
            val original = DefaultKeyboardLayouts.get(language.id)
            val hidden = LetterControls.hide(original)
            assertNull(language.id, hidden.validate())
            assertFalse(hidden.keys.any { it.tap.type in setOf(ActionType.SHIFT, ActionType.BACKSPACE) })
            assertEquals(original.keys.filter { it.tap.type == ActionType.TEXT }.map { it.id }.toSet(), hidden.keys.filter { it.tap.type == ActionType.TEXT }.map { it.id }.toSet())
            assertEquals(original.keys.filter { it.y == 0f }, hidden.keys.filter { it.y == 0f })
            val row = hidden.keys.filter { it.y == 2f }.sortedBy { it.x }
            assertEquals(0f, row.first().x); assertEquals(hidden.columns, row.last().x + row.last().width, .001f)
            assertTrue(row.zipWithNext().all { (a, b) -> kotlin.math.abs(a.x + a.width - b.x) < .001f })
        }
    }
    @Test fun newTopZonesAreSmallerAndCarryUndoAndHandModes() {
        val zones = defaultZones(2, true)
        assertEquals(ActionType.UNDO, zones[1].left.type); assertEquals(ActionType.REDO, zones[1].right.type)
        assertEquals(ActionType.ONE_HAND_LEFT, zones[0].left.type); assertEquals(ActionType.ONE_HAND_RIGHT, zones[0].right.type)
        assertEquals(ActionType.CAPS_LOCK, zones[2].left.type); assertEquals(ActionType.BACKSPACE, zones[3].left.type)
        assertEquals(1, Gestures.zone(90f, 31f, 100f, 100f, 2, true))
        assertEquals(3, Gestures.zone(90f, 32f, 100f, 100f, 2, true))
    }
}
