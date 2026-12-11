package com.example.myapplication

import android.app.Activity
import android.os.Looper
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.GridView
import com.example.myapplication.emoji.*
import com.example.myapplication.ime.SoulInputMethodService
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
class PageSwipeTest {
    private val zones = listOf(ZoneActions(), ZoneActions(), ZoneActions(
        left = KeyAction(ActionType.NUMPAD), right = KeyAction(ActionType.EMOJI)
    ), ZoneActions())

    private fun layout(view: View) {
        view.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, 600, 400)
    }

    private fun gesture(view: View, x: Float, y: Float, dx: Float, dy: Float = 0f, cancel: Boolean = false) {
        fun send(time: Long, type: Int, x: Float, y: Float) {
            val event = MotionEvent.obtain(0, time, type, x, y, 0)
            try { view.dispatchTouchEvent(event) } finally { event.recycle() }
        }
        send(0, MotionEvent.ACTION_DOWN, x, y)
        send(5, MotionEvent.ACTION_MOVE, x + dx / 2, y + dy / 2)
        send(10, MotionEvent.ACTION_MOVE, x + dx, y + dy)
        send(20, if (cancel) MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP, x + dx, y + dy)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun repeatingZoneSwipeReturnsToActiveLettersFromEitherPage() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val prefs = KeyboardPreferences(activity)
        prefs.save(prefs.load().copy(zones = zones))
        val service = Robolectric.buildService(SoulInputMethodService::class.java).create().get()
        try {
            val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            service.onStartInput(info, false)
            val root = service.onCreateInputView() as ViewGroup
            activity.setContentView(root)
            service.onStartInputView(info, false)
            val body = root.getChildAt(0) as ViewGroup
            val keyboard = body.getChildAt(1) as SoulKeyboardView
            fun swipe(view: View, dx: Float) {
                layout(view)
                gesture(view, 200f, 220f, dx)
            }
            val firstLetter = keyboard.getChildAt(0).contentDescription
            swipe(keyboard, -120f)
            assertNotEquals(firstLetter, keyboard.getChildAt(0).contentDescription)
            swipe(keyboard, -120f)
            assertEquals(firstLetter, keyboard.getChildAt(0).contentDescription)
            swipe(keyboard, 160f)
            assertEquals(View.GONE, keyboard.visibility)
            swipe(body.getChildAt(2), 160f)
            assertEquals(View.VISIBLE, keyboard.visibility)
            assertEquals(firstLetter, keyboard.getChildAt(0).contentDescription)
        } finally { service.onDestroy() }
    }

    @Test fun emojiGridCommitsOnlyCompletedHorizontalZoneSwipes() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val actions = mutableListOf<KeyAction>()
        val options = KeyboardOptions(zones = listOf(zones[2], zones[1], zones[2], zones[3]))
        val cues = mutableListOf<SwipeCue>()
        val panel = EmojiSwipePanel(activity, options) { cue, action ->
            cues += cue
            actions += action
        }
        val catalog = EmojiCatalog("1", List(400) { EmojiEntry("😀", "Smile", "Group ${it % 20}") })
        val browser = EmojiBrowserView(activity, catalog, EmojiRepository.get(activity), KeyboardTheme(), actions::add)
        panel.addView(browser)
        activity.setContentView(panel, ViewGroup.LayoutParams(600, 400))
        layout(panel)
        val grid = browser.getChildAt(1) as GridView
        gesture(panel, 16f, grid.top + 16f, 0f)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(150))
        assertEquals(listOf(KeyAction.text("😀")), actions)
        actions.clear()
        gesture(panel, 200f, 220f, 160f, cancel = true)
        gesture(panel, 200f, 220f, 5f, -120f)
        assertTrue(grid.firstVisiblePosition > 0 || grid.getChildAt(0).top < 0)
        gesture(panel, 20f, 8f, 160f)
        gesture(panel, 200f, 220f, 160f)
        assertEquals(listOf(KeyAction(ActionType.EMOJI)), actions)
        assertEquals(listOf(SwipeCue(280f, 220f, SwipeDirection.RIGHT)), cues)
    }
}
