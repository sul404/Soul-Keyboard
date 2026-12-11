package com.example.myapplication

import android.app.Activity
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import com.example.myapplication.ime.SoulInputMethodService
import com.example.myapplication.ime.TextOperations
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.settings.KeyboardPreferences
import com.example.myapplication.suggestions.CandidatesView
import com.example.myapplication.suggestions.SuggestionEngine
import com.example.myapplication.suggestions.WordLookup
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class Release37Test {
    @Test fun numericKeypadOwnsFiveRowsAndLetterRowUsesTheFreedWidth() {
        val numbers = DefaultKeyboardLayouts.get("numbers")
        assertNull(numbers.validate())
        assertEquals(5f, numbers.rows)
        val digitsAndDecimal = numbers.keys.filter { it.tap.text in ('0'..'9').map(Char::toString) + "." }
        assertEquals(11, digitsAndDecimal.size)
        assertEquals(setOf(0f, 1.25f, 2.5f, 3.75f), digitsAndDecimal.map { it.y }.toSet())
        assertTrue(digitsAndDecimal.all { it.height == 1.25f })
        val space = numbers.keys.single { it.tap.text == " " }
        assertEquals(2f, space.width)
        assertEquals(2f, space.x)
        assertEquals(4f, space.y)
        val lettersKey = numbers.keys.single { it.tap.type == ActionType.LETTERS }
        assertEquals(2f, lettersKey.width)
        assertEquals(0f, lettersKey.x)
        assertEquals(space.y, lettersKey.y)
        val enter = numbers.keys.single { it.tap.type == ActionType.ENTER }
        val delete = numbers.keys.single { it.tap.type == ActionType.BACKSPACE }
        assertEquals(delete.x, enter.x)
        assertEquals(delete.width, enter.width)
        assertEquals(delete.y + 1, enter.y)
        assertEquals(listOf("+", "-", "="), numbers.keys.filter { it.x == enter.x && it.y < delete.y }
            .sortedBy { it.y }.map { it.tap.text })
        assertEquals(":", DefaultKeyboardLayouts.get("ar").keys.single { it.tap.text == "د" }.down.text)
        assertEquals(ActionType.SYSTEM_KEYBOARD, enter.down.type)
        assertFalse(numbers.keys.any { it.tap.type in setOf(ActionType.CLIPBOARD, ActionType.LANGUAGE) })
        for (id in listOf("ar", "en", "fr")) {
            val letters = DefaultKeyboardLayouts.get(id)
            assertNull(letters.validate())
            assertFalse(letters.keys.any { it.tap.type == ActionType.LANGUAGE })
            assertEquals(2.5f, letters.keys.single { it.tap.type == ActionType.NUMPAD }.width)
            assertEquals(ActionType.SYSTEM_KEYBOARD, letters.keys.single { it.tap.type == ActionType.ENTER }.down.type)
        }
    }

    @Test fun spaceHasItsOwnHorizontalActionsAndVerticalCueStaysAtTheKey() {
        val layout = DefaultKeyboardLayouts.get("en")
        val options = KeyboardOptions()
        val tracker = TouchTracker()
        fun swipe(id: Int, x: Float, y: Float, dx: Float, dy: Float): Pair<SwipeCue?, ActionType?> {
            tracker.down(id, x, y, 500f, 400f, layout, options)
            tracker.move(id, x + dx, y + dy, 24f)
            return tracker.swipe(id) to tracker.up(id, x + dx, y + dy, 24f)?.type
        }
        val space = layout.keys.single { it.tap.text == " " }
        val spaceCenter = (space.x + space.width / 2) * 50
        assertEquals(SwipeCue(spaceCenter, 350f, SwipeDirection.LEFT) to ActionType.PREVIOUS_LANGUAGE,
            swipe(1, 235f, 350f, -40f, 0f))
        assertEquals(SwipeCue(spaceCenter, 350f, SwipeDirection.RIGHT) to ActionType.LANGUAGE,
            swipe(2, 330f, 365f, 55f, 0f))
        assertEquals(ActionType.EMOJI, swipe(3, 150f, 220f, -45f, 0f).second)
        assertEquals(ActionType.NUMPAD, swipe(4, 150f, 220f, 45f, 0f).second)
        val (vertical, result) = swipe(5, 155f, 345f, 3f, -49f)
        assertEquals(SwipeCue(spaceCenter, 350f, SwipeDirection.UP), vertical)
        assertEquals(ActionType.TEXT, result)
    }

    @Test fun previousLayoutWrapsAndNewZonePreservesCustomBindings() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val store = KeyboardPreferences(activity)
        val layouts = store.enabledLayouts()
        store.useLayout(layouts.first())
        assertEquals(store.layoutLanguage(layouts.last()), store.nextLanguage(store.language(), forward = false))
        assertEquals(layouts.last(), store.activeLayout(store.language()))
        assertEquals(store.layoutLanguage(layouts.first()), store.nextLanguage(store.language()))

        val custom = ZoneActions(KeyAction(ActionType.UNDO), KeyAction(ActionType.COPY))
        store.save(store.load().copy(zones = defaultZones(2, true).toMutableList().apply { this[2] = custom }))
        store.prefs.edit().remove("spaceSwipeDefaults37").commit()
        assertEquals(custom, store.load().zones[2])
        store.save(store.load().copy(zones = defaultZones(2, true).toMutableList().apply { this[2] = oldLowerLeftZone }))
        store.prefs.edit().remove("spaceSwipeDefaults37").commit()
        assertEquals(lowerLeftZone, store.load().zones[2])
    }

    @Test fun localizedContextAndSwappedLettersImproveLocalCandidates() {
        val lookup = object : WordLookup {
            override fun exact(word: String) = word.takeIf { it in setOf("the", "اسلام") }
            override fun prefixes(word: String, count: Int) = if (word == "مو") listOf("موضوع") else emptyList()
            override fun corrections(word: String, count: Int) = emptyList<String>()
        }
        assertEquals("the", SuggestionEngine.suggest("teh", lookup, locale = Locale.ENGLISH).first())
        val ar = Locale.forLanguageTag("ar-IQ")
        assertEquals("موجود", SuggestionEngine.suggest("مو", lookup, locale = ar, previous = "اني").first())
        assertEquals("اسلام", SuggestionEngine.suggest("إسلام", lookup, locale = ar).first())
        assertEquals("أجي", SuggestionEngine.suggest("", lookup, locale = ar, previous = "هسه").first())
        assertEquals("شلون", TextOperations.previousContextWord("شلون أك", "أك"))
        assertNull(TextOperations.previousContextWord("شلون. أك", "أك"))
        assertNull(TextOperations.previousContextWord("شلون\nأك", "أك"))
    }

    @Test fun actionScreenRetainsLastKeyAndDoesNotEchoPasswords() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val service = Robolectric.buildService(SoulInputMethodService::class.java).create().get()
        try {
            val root = service.onCreateInputView() as ViewGroup
            activity.setContentView(root)
            val body = root.getChildAt(0) as ViewGroup
            val strip = body.getChildAt(0) as CandidatesView
            val keyboard = body.getChildAt(1) as SoulKeyboardView
            fun start(type: Int) {
                val info = EditorInfo().apply { inputType = type }
                ReflectionHelpers.setField(service, "mInputEditorInfo", info)
                service.onStartInput(info, false)
                service.onStartInputView(info, false)
            }
            fun recent() = (strip.getChildAt(1) as TextView).text.toString()
            start(InputType.TYPE_CLASS_TEXT)
            keyboard.onAction(KeyAction.text("x"))
            assertEquals("x", recent())
            keyboard.onAction(KeyAction(ActionType.DELETE_WORD))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("Del word", recent())
            val right = SwipeCue(10f, 10f, SwipeDirection.RIGHT)
            val left = right.copy(direction = SwipeDirection.LEFT)
            fun swipe(cue: SwipeCue, action: ActionType, expectedPage: String) {
                keyboard.onSwipe?.invoke(cue, KeyAction(action))
                assertEquals(expectedPage, ReflectionHelpers.getField<String>(service, "page"))
            }
            swipe(right, ActionType.NUMPAD, "numbers")
            swipe(left, ActionType.EMOJI, "emoji")
            swipe(left, ActionType.EMOJI, "letters")
            assertEquals("ABC", recent())
            swipe(left, ActionType.EMOJI, "emoji")
            swipe(right, ActionType.NUMPAD, "numbers")
            swipe(right, ActionType.NUMPAD, "letters")
            start(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            keyboard.onAction(KeyAction.text("s"))
            assertEquals("—", recent())
        } finally { service.onDestroy() }
    }
}
