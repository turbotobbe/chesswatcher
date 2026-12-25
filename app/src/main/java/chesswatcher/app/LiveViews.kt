package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import kotlin.math.hypot
import chesswatcher.core.Move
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

/** Corners, grid and a letter badge for every piece, drawn over the preview. */
class OverlayView(context: Context, private val onChange: () -> Unit) : View(context) {
    val corners = ArrayList<PointF>()
    var locked = false // true while a game is running
        set(value) { field = value; invalidate() }
    var position = Position.start()
        set(value) { field = value; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    private val names = listOf("a1", "h1", "h8", "a8")
    private var dragged = -1

    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)

    /** Picture points to board units (x from the a-file, y from rank 8). */
    private fun toBoard(): Matrix? {
        if (corners.size < 4) return null
        val src = corners.flatMap { listOf(it.x, it.y) }.toFloatArray()
        return Matrix().apply { setPolyToPoly(src, 0, floatArrayOf(0f, 8f, 8f, 8f, 8f, 0f, 0f, 0f), 0, 4) }
    }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        val back = Matrix()
        val complete = toBoard()?.invert(back) == true
        paint.style = Paint.Style.FILL
        paint.strokeWidth = 1.5f * dp
        if (complete) {
            paint.color = Color.argb(150, 0, 230, 118)
            for (i in 0..8) {
                val line = floatArrayOf(i.toFloat(), 0f, i.toFloat(), 8f, 0f, i.toFloat(), 8f, i.toFloat())
                back.mapPoints(line)
                canvas.drawLines(line, paint)
            }
            for (square in 0..63) {
                val piece = position.board[square]
                if (piece == '.') continue
                val x = square % 8 + 0.5f
                val y = 7 - square / 8 + 0.5f
                val p = floatArrayOf(x, y, x - 0.5f, y, x + 0.5f, y)
                back.mapPoints(p)
                badge(canvas, piece, p[0], p[1], hypot(p[4] - p[2], p[5] - p[3]) * 0.3f)
            }
        }
        if (locked) return
        paint.textSize = 18 * dp
        corners.forEachIndexed { i, p ->
            paint.color = Color.RED
            canvas.drawCircle(p.x, p.y, 7 * dp, paint)
            label(canvas, names[i], p.x, p.y - 12 * dp)
        }
    }

    /** White pieces: white disc, black letter. Black pieces: black disc, white letter. */
    private fun badge(canvas: Canvas, piece: Char, x: Float, y: Float, radius: Float) {
        val white = piece.isUpperCase()
        paint.style = Paint.Style.FILL
        paint.color = if (white) Color.WHITE else Color.BLACK
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.color = if (white) Color.BLACK else Color.WHITE
        canvas.drawCircle(x, y, radius, paint)
        paint.style = Paint.Style.FILL
        paint.textSize = radius * 1.5f
        canvas.drawText(piece.uppercaseChar().toString(), x, y + radius * 0.53f, paint)
    }

    /** Red text with a white edge, readable on any background. */
    private fun label(canvas: Canvas, text: String, x: Float, y: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4 * resources.displayMetrics.density
        paint.color = Color.WHITE
        canvas.drawText(text, x, y, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.RED
        canvas.drawText(text, x, y, paint)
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

/** Diagram of the current position, with the last move marked. */
class DiagramView(context: Context) : View(context) {
    private var position = Position.start()
    private var last: Move? = null
    private var mark = ""
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val pieces: Map<Char, Bitmap> = "KQRBNPkqrbnp".associateWith {
        val colour = if (it.isUpperCase()) 'l' else 'd'
        val id = resources.getIdentifier("piece_${it.lowercaseChar()}$colour", "drawable", context.packageName)
        BitmapFactory.decodeResource(resources, id)
    }

    /** [san] of the last move decides which icon is shown; [doubt] means the app is not sure. */
    fun show(position: Position, last: Move?, san: String, doubt: Boolean) {
        this.position = position
        this.last = last
        mark = when {
            last == null -> ""
            doubt -> "⚠"
            '#' in san -> "#"
            '+' in san -> "+"
            '=' in san -> "★"
            'x' in san -> "×"
            san.startsWith("O-O") -> "⇄"
            else -> ""
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cell = minOf(width, height) / 8f
        val king = if (position.inCheck()) position.board.indexOf(if (position.whiteToMove) 'K' else 'k') else -1
        for (s in 0..63) {
            val x = s % 8 * cell
            val y = (7 - s / 8) * cell
            val dark = (s % 8 + s / 8) % 2 == 0
            paint.color = when {
                s == king -> Color.rgb(229, 80, 70)
                s == last?.from || s == last?.to -> if (dark) Color.rgb(186, 170, 60) else Color.rgb(240, 225, 110)
                dark -> Color.rgb(150, 115, 85)
                else -> Color.rgb(230, 210, 180)
            }
            canvas.drawRect(x, y, x + cell, y + cell, paint)
            val bitmap = pieces[position.board[s]] ?: continue
            canvas.drawBitmap(bitmap, null, RectF(x, y, x + cell, y + cell), paint)
        }
        val to = last?.to ?: return
        if (mark.isEmpty()) return
        val radius = cell * 0.3f
        val x = (to % 8 * cell + cell).coerceAtMost(8 * cell - radius)
        val y = ((7 - to / 8) * cell).coerceAtLeast(radius)
        paint.color = Color.parseColor(
            when (mark) { "#", "+" -> "#C62828"; "×" -> "#EF6C00"; "⚠" -> "#6A1B9A"; else -> "#1565C0" },
        )
        canvas.drawCircle(x, y, radius, paint)
        paint.color = Color.WHITE
        paint.textSize = radius * 1.5f
        canvas.drawText(mark, x, y + radius * 0.52f, paint)
    }
}
