package com.example.myapplication.settings

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun GestureTutorials() {
    UiText("Swipe guide", style = MaterialTheme.typography.titleMedium)
    val phase = run {
        val transition = rememberInfiniteTransition(label = "Keyboard guide")
        val value by transition.animateFloat(0f, 10f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "Sequential gestures")
        value
    }
    val captions = listOf("Undo", "Redo", "Left hand / center", "Right hand / center", "Delete character", "Delete word", "Caps lock", "Shift once", "Upper character", "Symbol").map { localized(it) }
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val spaceLabel = localized("Space")
    Card(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(200.dp).padding(12.dp)) {
            val w = size.width; val h = size.height
            val cw = w / 10; val ch = h / 4
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = ink.toArgb(); textAlign = android.graphics.Paint.Align.CENTER; textSize = 13.dp.toPx()
            }
            listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").forEachIndexed { row, letters ->
                val offset = (10 - letters.length) * cw / 2
                letters.forEachIndexed { col, char ->
                    val x = offset + col * cw
                    drawRoundRect(ink.copy(alpha = .09f), Offset(x + 2, row * ch + 2), Size(cw - 4, ch - 4), CornerRadius(6.dp.toPx()))
                    drawContext.canvas.nativeCanvas.drawText(char.toString(), x + cw / 2, row * ch + ch * .62f, paint)
                }
            }
            drawRoundRect(ink.copy(alpha = .12f), Offset(w * .25f, h * .77f), Size(w * .5f, h * .2f), CornerRadius(8.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(spaceLabel, w / 2, h * .91f, paint)
            for (r in 0..1) for (c in 0..1) {
                val top = if (r == 0) 0f else h * .32f
                val height = h * if (r == 0) .32f else .68f
                drawRoundRect(accent.copy(alpha = .2f), Offset(c * w / 2 + 2, top + 2), Size(w / 2 - 4, height - 4), CornerRadius(8.dp.toPx()), style = Stroke(1.dp.toPx()))
            }
            run {
                val step = phase.toInt().coerceIn(0, 9); val t = phase - step
                val right = step in listOf(0, 1, 4, 5)
                val top = step < 4
                val horizontal = step < 8
                val leftwards = step % 2 == 0
                val start = if (horizontal) Offset(w * (if (right) { if (leftwards) .9f else .6f } else { if (leftwards) .4f else .1f }), h * if (top) .16f else .65f)
                    else Offset(w * .4f, h * .375f)
                val vector = if (horizontal) Offset(w * if (leftwards) -.28f else .28f, 0f) else Offset(0f, h * if (step == 8) -.28f else .28f)
                val progress = (t / .55f).coerceIn(0f, 1f)
                val fade = if (t < .65f) 1f else ((1f - t) / .35f).coerceIn(0f, 1f)
                val end = start + vector * progress
                drawLine(accent.copy(alpha = fade * .7f), start, end, 3.dp.toPx(), StrokeCap.Round)
                drawCircle(accent.copy(alpha = fade * .25f), 12.dp.toPx(), end)
                drawCircle(accent.copy(alpha = fade), 7.dp.toPx(), end, style = Stroke(2.dp.toPx()))
                if (progress > .6f) {
                    val label = captions[step]
                    paint.color = ink.copy(alpha = fade).toArgb(); paint.textSize = 17.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(label, w / 2, h * .55f, paint)
                }
            }
        }
        UiText("Everything is customizable: keys, swipe actions, zones, layouts and colors.", Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}
