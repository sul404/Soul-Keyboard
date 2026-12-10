package com.example.myapplication.settings

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.example.myapplication.keyboard.*
import kotlin.math.round

/** A single touch surface owns both the board and its unplaced-piece tray. */
class LayoutStudioView(context: Context) : View(context) {
    var draft: LayoutDraft? = null
    var page = 0
    var dark = true
    var rejected: String? = null
    var onEdit: (String) -> Unit = {}
    var onDrop: (String, Float, Float) -> Unit = { _, _, _ -> }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val density = resources.displayMetrics.density
    var boardHeightDp = 176f
    private val rowHeight get() = boardHeightDp * density / (draft?.layout?.rows ?: 4f)
    private val boardHeight get() = (draft?.layout?.rows ?: 4f) * rowHeight
    private val cell get() = width / (draft?.layout?.columns ?: 10f)
    private val trayTop get() = boardHeight + 32 * density
    private var picked: KeySpec? = null
    private var dragging = false
    private var startX = 0f; private var startY = 0f
    private var x = 0f; private var y = 0f
    private var grabX = 0f; private var grabY = 0f
    private fun trayPieces() = draft?.let { TrayPacking.pack(it.tray.drop(page*9).take(9), it.layout.columns) }.orEmpty()
    private fun trayRect(key: KeySpec) = RectF(key.x*cell, trayTop+key.y*rowHeight, (key.x+key.width)*cell, trayTop+(key.y+key.height)*rowHeight)
    private fun rect(key: KeySpec) = RectF(key.x * cell, key.y * rowHeight, (key.x + key.width) * cell, (key.y + key.height) * rowHeight)
    private fun ghost(key: KeySpec): KeySpec {
        val value = draft ?: return key
        val raw = key.copy(x=x/cell-grabX, y=y/rowHeight-grabY)
        if(x<0 || x>width || y<0 || y>=boardHeight) return raw
        val others = value.placed.filterNot { it.id == key.id }
        val xs = listOf(raw.x, 0f, value.layout.columns-key.width, round(raw.x), round(raw.x+key.width)-key.width) +
            others.flatMap { listOf(it.x, it.x+it.width, it.x-key.width, it.x+it.width-key.width) } + listOfNotNull(key.x.takeIf { it>=0 })
        val ys = listOf(raw.y, 0f, value.layout.rows-key.height, round(raw.y), round(raw.y+key.height)-key.height) +
            others.flatMap { listOf(it.y, it.y+it.height, it.y-key.height, it.y+it.height-key.height) } + listOfNotNull(key.y.takeIf { it>=0 })
        val nearX=xs.distinct().filter { kotlin.math.abs(it-raw.x)*cell <= 12*density }
        val nearY=ys.distinct().filter { kotlin.math.abs(it-raw.y)*rowHeight <= 12*density }
        val candidates=nearX.flatMap { px -> nearY.map { py -> raw.copy(x=px,y=py) } }.filter(value::fits)
        // Prefer aligned candidates inside the capture radius, including exact fractional edges.
        return candidates.minByOrNull {
            val distance=kotlin.math.hypot((it.x-raw.x)*cell,(it.y-raw.y)*rowHeight)
            distance + (if(it.x==raw.x) 8*density else 0f) + (if(it.y==raw.y) 8*density else 0f)
        } ?: raw
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val value = draft ?: return
        paint.color = if (dark) 0xff151719.toInt() else 0xffe4e7eb.toInt()
        canvas.drawRoundRect(0f, 0f, width.toFloat(), boardHeight, 10*density, 10*density, paint)
        paint.color = if (dark) 0xff35383d.toInt() else 0xffbcc1c8.toInt()
        for (i in 0..value.layout.columns.toInt()) canvas.drawLine(i*cell, 0f, i*cell, boardHeight, paint)
        for (i in 0..value.layout.rows.toInt()) canvas.drawLine(0f, i*rowHeight, width.toFloat(), i*rowHeight, paint)
        paint.textSize = 12*density; paint.textAlign = Paint.Align.LEFT
        paint.color = if (dark) 0xffdddddd.toInt() else 0xff303030.toInt()
        canvas.drawText("Unplaced keys: ${value.tray.size}  |  Drag onto the grid", 4*density, boardHeight + 22*density, paint)
        fun draw(key: KeySpec, box: RectF, red: Boolean, tray: Boolean = false) {
            val r = RectF(box); r.inset(2*density, 2*density)
            paint.color = if (red) 0xffb33b43.toInt() else if (dark) 0xff444a53.toInt() else 0xfffafafa.toInt()
            canvas.drawRoundRect(r, 6*density, 6*density, paint)
            paint.color = if (red || dark) 0xfff5f5f5.toInt() else 0xff222222.toInt()
            paint.textAlign = Paint.Align.CENTER; paint.textSize = 16*density
            val text = key.label
            val available = (r.width() - 6*density).coerceAtLeast(1f)
            if (paint.measureText(text) > available) paint.textSize *= available / paint.measureText(text)
            canvas.drawText(text, r.centerX(), r.centerY() - (paint.ascent()+paint.descent())/2, paint)
        }
        value.placed.filterNot { dragging && it.id == picked?.id }.forEach { draw(it, rect(it), false) }
        trayPieces().forEach { key ->
            if (!dragging || key.id != picked?.id) draw(key, trayRect(key), key.id == rejected, true)
        }
        if (dragging) picked?.let {
            val key = ghost(it)
            val invalid = !value.fits(key) || x < 0 || x > width || y < 0 || y >= boardHeight
            draw(key, rect(key), invalid)
            if (invalid) {
                paint.color = 0xffe45b65.toInt(); paint.style = Paint.Style.STROKE; paint.strokeWidth = 3*density
                canvas.drawRect(2*density, 2*density, width-2*density, boardHeight-2*density, paint)
                paint.style = Paint.Style.FILL
            }
        }
    }
    override fun performClick(): Boolean { super.performClick(); return true }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val value = draft ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX=event.x; startY=event.y; x=event.x; y=event.y
                picked = value.placed.lastOrNull { rect(it).contains(x,y) }
                if (picked != null) { grabX=x/cell-picked!!.x; grabY=y/rowHeight-picked!!.y }
                else {
                    val piece=trayPieces().firstOrNull { trayRect(it).contains(x,y) }
                    picked=value.tray.firstOrNull { it.id==piece?.id }
                    if(piece!=null) { grabX=(x-trayRect(piece).left)/cell; grabY=(y-trayRect(piece).top)/rowHeight }
                }
                dragging=false
                if (picked == null) return false
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_MOVE -> {
                x=event.x; y=event.y
                if (kotlin.math.hypot(x-startX,y-startY)>ViewConfiguration.get(context).scaledTouchSlop) dragging=true
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                picked?.let {
                    if (dragging) { x=event.x; y=event.y; val target=ghost(it)
                        if (x<0 || x>width || y<0 || y>=boardHeight || !value.fits(target)) onDrop(it.id,-1f,-1f) else onDrop(it.id,target.x,target.y)
                    } else { performClick(); onEdit(it.id) }
                }
                picked=null; dragging=false; parent?.requestDisallowInterceptTouchEvent(false); invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { picked=null; dragging=false; parent?.requestDisallowInterceptTouchEvent(false); invalidate() }
        }
        return true
    }
}

/** Shelf packing preserves each piece's board dimensions; no thumbnail scaling. */
internal object TrayPacking {
    fun pack(keys: List<KeySpec>, columns: Float): List<KeySpec> {
        var x=0f; var y=0f; var shelf=0f
        return keys.map { key ->
            if(x>0 && x+key.width>columns) { x=0f; y+=shelf+.12f; shelf=0f }
            key.copy(x=x,y=y).also { x+=key.width+.12f; shelf=maxOf(shelf,key.height) }
        }
    }
}
