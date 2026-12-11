package com.example.myapplication

import android.app.Activity
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import com.example.myapplication.keyboard.*
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.settings.KeyboardPreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class KeyboardViewRegressionTest {
    private fun createView(): SoulKeyboardView {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = SoulKeyboardView(activity)
        activity.setContentView(FrameLayout(activity).apply { addView(view) })
        view.renderLayout(DefaultKeyboardLayouts.get("en"), KeyboardOptions())
        view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 1000, 400)
        return view
    }
    private var time = 0L
    private fun send(view: SoulKeyboardView, action: Int, vararg points: Triple<Int, Float, Float>) {
        val properties = points.map { MotionEvent.PointerProperties().apply { id = it.first; toolType = MotionEvent.TOOL_TYPE_FINGER } }.toTypedArray()
        val coords = points.map { MotionEvent.PointerCoords().apply { x = it.second; y = it.third; pressure = 1f; size = 1f } }.toTypedArray()
        val event = MotionEvent.obtain(0, ++time, action, points.size, properties, coords, 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_TOUCHSCREEN, 0)
        view.dispatchTouchEvent(event)
        event.recycle()
    }
    @Test fun swipeFeedbackFollowsFingerPathAndReportsExecutedAction() {
        val view = createView()
        val deleteWord = KeyAction(ActionType.DELETE_WORD)
        val options = KeyboardOptions()
        val zones = options.zones.toMutableList().apply { this[2] = ZoneActions(right = deleteWord) }
        view.renderLayout(DefaultKeyboardLayouts.get("en"), options.copy(zones = zones))
        val seen = mutableListOf<Pair<SwipeCue, KeyAction>>()
        view.onSwipe = { cue, action -> seen += cue to action }
        for (x in listOf(220f, 410f)) {
            send(view, MotionEvent.ACTION_DOWN, Triple(0, x, 201f))
            send(view, MotionEvent.ACTION_MOVE, Triple(0, x + 50, 206f))
            send(view, MotionEvent.ACTION_UP, Triple(0, x + 100, 211f))
        }
        assertEquals(listOf(
            SwipeCue(270f, 206f, SwipeDirection.RIGHT) to deleteWord,
            SwipeCue(460f, 206f, SwipeDirection.RIGHT) to deleteWord,
        ), seen)
    }

    @Test fun physicalMultiPointerEventsProduceBothLetters() {
        val view = createView()
        val output = mutableListOf<String>()
        view.onAction = { if (it.type == ActionType.TEXT) output += it.text }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 50f, 50f))
        send(view, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            Triple(0, 50f, 50f), Triple(1, 150f, 50f))
        send(view, MotionEvent.ACTION_POINTER_UP, Triple(0, 50f, 50f), Triple(1, 150f, 50f))
        send(view, MotionEvent.ACTION_UP, Triple(1, 150f, 50f))
        assertEquals(listOf("q", "w"), output)
    }
    @Test fun numbersToLettersSwitchSurvivesReleaseThenTypesNormally() {
        val view = createView()
        view.renderLayout(DefaultKeyboardLayouts.get("numbers"), KeyboardOptions())
        view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 1000, 600)
        val output = mutableListOf<String>()
        view.onAction = { action ->
            if (action.type == ActionType.LETTERS) view.post {
                view.renderLayout(DefaultKeyboardLayouts.get("en"), KeyboardOptions())
                view.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, 1000, 400)
            }
            if (action.type == ActionType.TEXT) output += action.text
        }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 50f, 550f))
        send(view, MotionEvent.ACTION_UP, Triple(0, 50f, 550f))
        shadowOf(Looper.getMainLooper()).idle()
        val q = Triple(0, view.width / 20f, view.height / 8f)
        send(view, MotionEvent.ACTION_DOWN, q)
        send(view, MotionEvent.ACTION_UP, q)
        assertEquals(listOf("q"), output)
        assertEquals(View.VISIBLE, view.visibility)
    }
    @Test fun persistedCustomLayoutsKeepOptionalKeyDeletion() {
        val view = createView()
        val preferences = KeyboardPreferences(view.context)
        val original = DefaultKeyboardLayouts.get("en")
        val customized = original.copy(keys = original.keys.filterNot { it.tap.type == ActionType.BACKSPACE })
        preferences.saveLayout("en", customized)
        assertFalse(preferences.layout("en").keys.any { it.tap.type == ActionType.BACKSPACE })
        preferences.resetLayout("en")
        assertTrue(preferences.layout("en").keys.any { it.tap.type == ActionType.BACKSPACE })
    }
    @Test fun oldDoubleSwipePreferencesAreIgnored() {
        val view = createView()
        val preferences = KeyboardPreferences(view.context)
        preferences.prefs.edit().putInt("doubleSwipeMs", 500).putString("zones",
            """[{"left":{"type":"SHIFT"},"right":{"type":"NONE"},"doubleRight":{"type":"DELETE_WORD"}},
                {"left":{"type":"ENTER"},"right":{"type":"BACKSPACE"},"doubleRight":{"type":"DELETE_WORD"}}]""").commit()
        val options = preferences.load()
        assertEquals(ActionType.DELETE_WORD, options.zones[3].right.type)
        val tracker = TouchTracker()
        tracker.down(0, 700f, 200f, 1000f, 400f, DefaultKeyboardLayouts.get("en"), options)
        assertEquals(ActionType.DELETE_WORD, tracker.up(0, 800f, 200f, 24f)?.type)
    }
    @Test fun heldBackspaceRepeatsAndStopsWithoutAnExtraReleaseDelete() {
        val view = createView()
        val actions = mutableListOf<ActionType>()
        view.onAction = { actions += it.type }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 925f, 250f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout() + 140L))
        assertTrue(actions.size >= 2)
        assertTrue(actions.all { it == ActionType.BACKSPACE })
        val count = actions.size
        send(view, MotionEvent.ACTION_UP, Triple(0, 925f, 250f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertEquals(count, actions.size)
    }
    @Test fun heldSpaceRepeatsAndCancellationStopsIt() {
        val view = createView()
        val actions = mutableListOf<String>()
        view.onAction = { actions += it.text }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 550f, 350f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout() + 140L))
        assertTrue(actions.size >= 2); assertTrue(actions.all { it == " " })
        send(view, MotionEvent.ACTION_CANCEL, Triple(0, 550f, 350f))
        val count = actions.size
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertEquals(count, actions.size)
    }
    @Test fun heldShiftEmitsOneLockAndNoTapOnRelease() {
        val view = createView()
        val actions = mutableListOf<ActionType>()
        view.onAction = { actions += it.type }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 75f, 250f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(android.view.ViewConfiguration.getLongPressTimeout() + 500L))
        send(view, MotionEvent.ACTION_UP, Triple(0, 75f, 250f))
        assertEquals(listOf(ActionType.CAPS_LOCK), actions)
    }
    @Test fun swipeCancelsBackspaceHoldBeforeRepeating() {
        val view = createView()
        val actions = mutableListOf<ActionType>()
        view.onAction = { actions += it.type }
        send(view, MotionEvent.ACTION_DOWN, Triple(0, 925f, 250f))
        send(view, MotionEvent.ACTION_MOVE, Triple(0, 925f, 190f))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        assertTrue(actions.isEmpty())
        send(view, MotionEvent.ACTION_UP, Triple(0, 925f, 190f))
        assertEquals(listOf(ActionType.DELETE_WORD), actions)
    }
    @Test fun editorDragActuallyPersistsSwapAndTapStillEdits() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val grid = com.example.myapplication.settings.LayoutGridView(activity)
        val store = KeyboardPreferences(activity)
        var layout = DefaultKeyboardLayouts.get("en")
        var edited = ""
        grid.bind(layout)
        grid.onEdit = { edited = it.label }
        grid.onDrop = { id, x, y -> layout = GridEditing.drop(layout, id, x, y)!!; store.saveLayout("en", layout); grid.bind(layout) }
        activity.setContentView(grid)
        grid.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
        grid.layout(0, 0, 1000, 400)
        fun event(action: Int, x: Float, y: Float) {
            val event = MotionEvent.obtain(0, ++time, action, x, y, 0)
            grid.dispatchTouchEvent(event); event.recycle()
        }
        event(MotionEvent.ACTION_DOWN, 50f, 50f)
        event(MotionEvent.ACTION_MOVE, 150f, 50f)
        event(MotionEvent.ACTION_UP, 150f, 50f)
        assertEquals("w", store.layout("en").keys.first { it.x == 0f && it.y == 0f }.label)
        event(MotionEvent.ACTION_DOWN, 50f, 50f); event(MotionEvent.ACTION_UP, 50f, 50f)
        assertEquals("w", edited)
    }

}

