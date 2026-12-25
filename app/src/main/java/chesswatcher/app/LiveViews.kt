package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import kotlin.math.hypot
import chesswatcher.core.Position

/** Camera preview that fills the screen, keeping the camera's shape (width : height). */
class PreviewView(context: Context) : TextureView(context) {
    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)
}

private fun cover(w: Int, h: Int, set: (Int, Int) -> Unit) {
    val ratio = 9f / 16f
    val width = maxOf(View.MeasureSpec.getSize(w), (View.MeasureSpec.getSize(h) * ratio).toInt())
    set(width, (width / ratio).toInt())
}

/** Corner taps and recognised pieces, drawn over the preview. */
class OverlayView(context: Context, private val onChange: () -> Unit) : View(context) {
    val corners = ArrayList<PointF>()
    var locked = false
    var seen: Map<Int, Char> = emptyMap()
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; strokeWidth = 3f; textAlign = Paint.Align.CENTER }
    private val names = listOf("a1", "h1", "h8", "a8")
    private var dragged = -1

    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)

    fun setCorners(points: List<PointF>) {
        corners.clear()
        corners.addAll(points)
        invalidate()
        onChange()
    }

    /** Picture points to board units (x from the a-file, y from rank 8). */
    fun toBoard(): Matrix? {
        if (corners.size < 4) return null
        val src = corners.flatMap { listOf(it.x, it.y) }.toFloatArray()
        return Matrix().apply { setPolyToPoly(src, 0, floatArrayOf(0f, 8f, 8f, 8f, 8f, 0f, 0f, 0f), 0, 4) }
    }

    override fun onDraw(canvas: Canvas) {
        paint.color = Color.RED
        corners.forEachIndexed { i, p ->
            canvas.drawCircle(p.x, p.y, 8f, paint)
            canvas.drawText(names[i], p.x, p.y - 12, paint)
            val next = corners.getOrNull(i + 1) ?: if (i == 3) corners[0] else null
            if (next != null) canvas.drawLine(p.x, p.y, next.x, next.y, paint)
        }
        val back = Matrix()
        if (toBoard()?.invert(back) != true) return
        paint.color = Color.GREEN
        for (i in 1..7) {
            val line = floatArrayOf(i.toFloat(), 0f, i.toFloat(), 8f, 0f, i.toFloat(), 8f, i.toFloat())
            back.mapPoints(line)
            canvas.drawLines(line, paint)
        }
        paint.color = Color.YELLOW
        for ((square, piece) in seen) {
            val p = floatArrayOf(square % 8 + 0.5f, 7 - square / 8 + 0.5f)
            back.mapPoints(p)
            canvas.drawText(piece.toString(), p[0], p[1] + 12, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (locked) return false
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragged = corners.indexOfFirst { hypot(it.x - event.x, it.y - event.y) < 80f }
                if (dragged < 0 && corners.size < 4) {
                    corners.add(PointF(event.x, event.y))
                    dragged = corners.size - 1
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragged >= 0) corners[dragged].set(event.x, event.y)
            MotionEvent.ACTION_UP -> dragged = -1
        }
        invalidate()
        if (event.action != MotionEvent.ACTION_MOVE) onChange()
        return true
    }
}

/** Diagram of the current position. */
class DiagramView(context: Context) : View(context) {
    var position = Position.start()
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val glyphs = mapOf('k' to "♚", 'q' to "♛", 'r' to "♜", 'b' to "♝", 'n' to "♞", 'p' to "♟\uFE0E")

    override fun onDraw(canvas: Canvas) {
        val cell = minOf(width, height) / 8f
        for (s in 0..63) {
            val x = s % 8 * cell
            val y = (7 - s / 8) * cell
            paint.color = if ((s % 8 + s / 8) % 2 == 0) Color.rgb(150, 115, 85) else Color.rgb(230, 210, 180)
            canvas.drawRect(x, y, x + cell, y + cell, paint)
            val piece = position.board[s]
            if (piece == '.') continue
            paint.color = if (piece.isUpperCase()) Color.WHITE else Color.BLACK
            paint.textSize = cell * 0.85f
            canvas.drawText(glyphs.getValue(piece.lowercaseChar()), x + cell / 2, y + cell * 0.8f, paint)
        }
    }
}
