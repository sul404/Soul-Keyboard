package com.example.myapplication

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import com.example.myapplication.keyboard.KeyboardTheme
import com.example.myapplication.translation.TranslationOptions
import com.example.myapplication.translation.TranslationPanel
import com.example.myapplication.translation.TranslationToolbar
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TranslationLoadingTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val prefs = activity.getSharedPreferences("soul_keyboard", 0)
    private val main = shadowOf(Looper.getMainLooper())

    @Test fun shortcutRespectsExistingSettingsAndSensitiveEditors() {
        val editor = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
        assertTrue(TranslationOptions.usesSoul(prefs))
        assertTrue(TranslationOptions.available(prefs, editor))
        editor.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        assertFalse(TranslationOptions.available(prefs, editor))
        editor.imeOptions = 0
        for (variation in listOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) {
            editor.inputType = InputType.TYPE_CLASS_TEXT or variation
            assertFalse(TranslationOptions.available(prefs, editor))
        }
        editor.inputType = InputType.TYPE_CLASS_TEXT
        TranslationOptions.setEnabled(prefs, false)
        assertFalse(TranslationOptions.available(prefs, editor))
        TranslationOptions.setEnabled(prefs, true)
        assertTrue(TranslationOptions.usesSoul(prefs))
        prefs.edit().clear().putBoolean("sentenceTranslation", true).commit()
        assertFalse(TranslationOptions.usesSoul(prefs))
        assertTrue(TranslationOptions.available(prefs, editor))
        prefs.edit().putBoolean("sentenceTranslation", false).commit()
        assertFalse(TranslationOptions.available(prefs, editor))
    }

    private inner class Handle {
        val panel = TranslationPanel(activity, KeyboardTheme(), "en",
            { throw AssertionError("Do not publish automatically") }, {}, {}, {}, {})
        val bar = panel.getChildAt(0) as TranslationToolbar
        val field = bar.getChildAt(2) as EditText
        val button = bar.getChildAt(bar.childCount - 1) as ImageButton
        val original = button.contentDescription
        val preview = panel.getChildAt(1) as LinearLayout
        private val executor = panel.javaClass.getDeclaredField("session").apply { isAccessible = true }
            .get(panel) as ExecutorService
        private val gate = CountDownLatch(1)

        init {
            activity.setContentView(panel)
            field.setText("Can we meet tomorrow?")
            main.idle()
        }
        fun slowRequest() {
            assertEquals(View.VISIBLE, bar.windowVisibility)
            executor.submit { gate.await(20, TimeUnit.SECONDS) }
            button.performClick()
            assertFalse(button.isEnabled)
            assertNotEquals(original, button.contentDescription)
            main.idleFor(100, TimeUnit.MILLISECONDS)
            assertEquals(255, button.imageAlpha)
            main.idleFor(90, TimeUnit.MILLISECONDS)
            assertEquals(0, button.imageAlpha)
        }
        fun complete() {
            gate.countDown()
            executor.submit {}.get(5, TimeUnit.SECONDS)
            main.idle()
        }
        fun assertIdle() {
            assertEquals(255, button.imageAlpha)
            assertEquals(original, button.contentDescription)
        }
        fun cleanup() {
            gate.countDown()
            panel.dispose()
        }
    }

    @Test fun quickAnswerDoesNotFlashOrDelayPreview() {
        val h = Handle()
        try {
            h.button.performClick()
            h.complete()
            assertEquals(View.VISIBLE, h.preview.visibility)
            main.idleFor(250, TimeUnit.MILLISECONDS)
            h.assertIdle()
        } finally { h.cleanup() }
    }

    @Test fun delayedResultRestoresButtonAndPreviewsOnlyOnce() {
        val h = Handle()
        try {
            h.slowRequest()
            h.button.performClick()
            h.complete()
            h.assertIdle()
            assertEquals(View.VISIBLE, h.preview.visibility)
            assertEquals("ممكن نلتقي باچر؟", (h.preview.getChildAt(1) as TextView).text.toString())
        } finally { h.cleanup() }
    }

    @Test fun editCancelsPendingRequestAndAllowsAnother() {
        val h = Handle()
        try {
            h.slowRequest()
            h.field.setText("I need the file now.")
            h.assertIdle()
            assertTrue(h.button.isEnabled)
            h.button.performClick()
            h.complete()
            h.assertIdle()
            assertEquals("أحتاج الملف هسه.", (h.preview.getChildAt(1) as TextView).text.toString())
        } finally { h.cleanup() }
    }

    @Test fun missingDeviceKeyStopsLoadingWithoutLosingText() {
        val h = Handle()
        try {
            val text = "This is not in the local dictionary 999"
            h.field.setText(text)
            h.slowRequest()
            h.complete()
            h.assertIdle()
            assertEquals(text, h.field.text.toString())
            assertTrue(h.button.isEnabled)
            assertEquals(View.GONE, h.preview.visibility)
        } finally { h.cleanup() }
    }

    @Test fun indicatorIsPaintedInsideActionBoundsWithoutMovingInput() {
        val h = Handle()
        try {
            fun layout() {
                h.panel.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(80, View.MeasureSpec.EXACTLY))
                h.panel.layout(0, 0, 720, 80)
            }
            layout()
            val start = h.field.left
            val width = h.field.width
            h.slowRequest()
            layout()
            assertEquals(start, h.field.left)
            assertEquals(width, h.field.width)
            val bitmap = Bitmap.createBitmap(h.bar.width, h.bar.height, Bitmap.Config.ARGB_8888)
            try {
                h.bar.draw(Canvas(bitmap))
                val b = h.button
                assertTrue((b.left until b.right).any { x ->
                    (b.top until b.bottom).any { y -> bitmap.getPixel(x, y) != 0 }
                })
            } finally { bitmap.recycle() }
        } finally { h.cleanup() }
    }

    @Test fun hiddenAndDisposedPanelStopsPainting() {
        val h = Handle()
        try {
            h.slowRequest()
            h.panel.visibility = View.GONE
            main.idle()
            assertEquals(255, h.button.imageAlpha)
            h.panel.visibility = View.VISIBLE
            main.idleFor(200, TimeUnit.MILLISECONDS)
            assertEquals(0, h.button.imageAlpha)
        } finally { h.cleanup() }
        main.idleFor(250, TimeUnit.MILLISECONDS)
        h.assertIdle()
        assertFalse(h.button.isEnabled)
        assertEquals(View.GONE, h.preview.visibility)
    }
}
