package com.example.myapplication

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.myapplication.keyboard.KeyboardBackdrop
import com.example.myapplication.settings.KeyboardOptions
import com.example.myapplication.settings.KeyboardPreferences
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipeAppearanceTest {
    @Test fun gradientMovesOnlyWhenEnabledAndDoesNotFollowZoneGeometry() {
        val backdrop = KeyboardBackdrop()
        val options = KeyboardOptions(zoneColor = 0xff315b8a.toInt())
        fun frame(now: Long): Pair<Bitmap, Boolean> {
            val bitmap = Bitmap.createBitmap(240, 110, Bitmap.Config.ARGB_8888)
            return bitmap to backdrop.draw(Canvas(bitmap), bitmap.width, bitmap.height, now)
        }

        backdrop.configure(options)
        val original = frame(4000).first
        assertFalse(backdrop.typed(4000))
        backdrop.configure(options.copy(columns = 4, splitZones = false))
        assertTrue(original.sameAs(frame(4250).first))

        backdrop.configure(options.copy(animateGradient = true))
        assertTrue(backdrop.typed(4500))
        val middle = frame(4650)
        assertTrue(middle.second)
        assertFalse(original.sameAs(middle.first))
        val settled = frame(4900)
        assertFalse(settled.second)
        assertTrue(settled.first.sameAs(frame(5300).first))
    }

    @Test fun freshHighlightDefaultsTo200MillisAndStoredDurationWins() {
        val store = KeyboardPreferences(RuntimeEnvironment.getApplication())
        val initial = store.load()
        assertEquals(200, initial.feedbackMillis)
        store.prefs.edit().remove("feedbackDefault36").putInt("feedbackMillis", 500).commit()
        assertEquals(200, store.load().feedbackMillis)
        store.save(initial.copy(feedbackMillis = 500, animateGradient = true))
        assertEquals(500, store.load().feedbackMillis)
        assertTrue(store.load().animateGradient)
    }
}
