package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import chesswatcher.core.Position

/** Camera preview that keeps the camera's shape (width : height). */
class PreviewView(context: Context) : TextureView(context) {
    var ratio = 9f / 16f
    override fun onMeasure(w: Int, h: Int) {
        var width = MeasureSpec.getSize(w)
        var height = (width / ratio).toInt()
        val max = MeasureSpec.getSize(h)
        if (max in 1 until height) { height = max; width = (height * ratio).toInt() }
        setMeasuredDimension(width, height)
    }
}

/** Corner taps and recognised pieces, drawn over the preview. */
class OverlayView(context: Context, private val onChange: () -> Unit) : View(context) {
    val corners = ArrayList<PointF>()
    var locked = false
    var seen: Map<Int, Char> = emptyMap()
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 36f; strokeWidth = 3f; textAlign = Paint.Align.CENTER }
    private val names = listOf("a1", "h1", "h8", "a8")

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
        paint.color = Color.YELLOW
        for ((square, piece) in seen) {
            val p = floatArrayOf(square % 8 + 0.5f, 7 - square / 8 + 0.5f)
            back.mapPoints(p)
            canvas.drawText(piece.toString(), p[0], p[1] + 12, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && !locked && corners.size < 4) {
            corners.add(PointF(event.x, event.y))
            invalidate()
            onChange()
        }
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
