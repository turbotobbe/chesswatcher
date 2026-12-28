package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import chesswatcher.core.Side
import chesswatcher.core.Squares
import chesswatcher.core.viewIndex
import kotlin.math.hypot

/** The camera picture is 16:9; fill the screen without stretching it. */
private fun cover(w: Int, h: Int, set: (Int, Int) -> Unit) {
    val width = maxOf(View.MeasureSpec.getSize(w), View.MeasureSpec.getSize(h) * 16 / 9)
    set(width, width * 9 / 16)
}

class PreviewView(context: Context) : TextureView(context) {
    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)
}

/** Over the preview: the tapped corners and grid, or the frozen photo with its result. */
class OverlayView(context: Context, private val onChange: () -> Unit) : View(context) {
    val corners = ArrayList<PointF>()
    var onFourth: () -> Unit = {}
    private var photo: Bitmap? = null
    /** View squares to light up: where the last move went from and to. */
    var marks: List<Int> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var dragged = -1
    private var placedFourth = false

    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)

    /** Freeze [photo] on screen while it is read. Null goes back to live. */
    fun show(photo: Bitmap?) {
        this.photo = photo
        invalidate()
    }

    /** Board units (x from the left, y from the far side, 0..8) to screen points, or back. */
    private fun boardMap(toScreen: Boolean): DoubleArray {
        val tapped = DoubleArray(8) { (if (it % 2 == 0) corners[it / 2].x else corners[it / 2].y).toDouble() }
        val screen = Squares.order(tapped)
        val board = doubleArrayOf(0.0, 8.0, 8.0, 8.0, 8.0, 0.0, 0.0, 0.0)
        return if (toScreen) Squares.homography(board, screen) else Squares.homography(screen, board)
    }

    private fun apply(map: DoubleArray, x: Float, y: Float): PointF {
        val w = map[6] * x + map[7] * y + 1
        return PointF(((map[0] * x + map[1] * y + map[2]) / w).toFloat(), ((map[3] * x + map[4] * y + map[5]) / w).toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        photo?.let { canvas.drawBitmap(it, null, Rect(0, 0, width, height), paint) }
        if (corners.size == 4) {
            val map = boardMap(true)
            fun point(x: Float, y: Float) = apply(map, x, y)
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(110, 255, 193, 7)
            for (n in marks) {
                val x = (n % 8).toFloat()
                val y = (n / 8).toFloat()
                val path = Path()
                listOf(point(x, y), point(x + 1, y), point(x + 1, y + 1), point(x, y + 1)).forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                canvas.drawPath(path, paint)
            }
            paint.color = Color.argb(190, 0, 230, 118)
            paint.strokeWidth = 1.5f * dp
            for (i in 0..8) {
                val a = point(i.toFloat(), 0f)
                val b = point(i.toFloat(), 8f)
                val c = point(0f, i.toFloat())
                val d = point(8f, i.toFloat())
                canvas.drawLine(a.x, a.y, b.x, b.y, paint)
                canvas.drawLine(c.x, c.y, d.x, d.y, paint)
            }
        }
        if (photo != null) return
        paint.style = Paint.Style.FILL
        paint.color = Color.RED
        for (p in corners) canvas.drawCircle(p.x, p.y, 7 * dp, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (photo != null) return true
        val reach = 32 * resources.displayMetrics.density
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                dragged = corners.indexOfFirst { hypot(it.x - event.x, it.y - event.y) < reach }
                if (dragged < 0 && corners.size < 4) {
                    corners.add(PointF(event.x, event.y))
                    dragged = corners.size - 1
                    placedFourth = corners.size == 4
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragged >= 0) corners[dragged].set(event.x, event.y)
            MotionEvent.ACTION_UP -> dragged = -1
        }
        invalidate()
        if (event.action == MotionEvent.ACTION_UP) {
            onChange()
            if (placedFourth) {
                placedFourth = false
                onFourth()
            }
        }
        return true
    }
}

/**
 * For putting a wrong reading right: the photo, and next to it a board as seen from the camera
 * with a white or black disc for each piece. Tapping a square goes from empty to white to
 * black.
 */
class BoardView(context: Context) : View(context) {
    private var photo: Bitmap? = null
    private var side = Side.NEAR
    private var original = CharArray(64) { '.' }
    /** 'w', 'b' or '.' for each chess square, with the user's changes. */
    var discs = CharArray(64) { '.' }
        private set
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val board = RectF()

    fun show(photo: Bitmap?, discs: CharArray, side: Side) {
        this.photo = photo
        this.side = side
        original = discs.copyOf()
        this.discs = discs.copyOf()
        invalidate()
    }

    /** The same board seen with White on another side. */
    fun turn(side: Side) {
        this.side = side
        invalidate()
    }

    private fun squareAt(view: Int) = (0 until 64).first { viewIndex(it, side) == view }

    override fun onDraw(canvas: Canvas) {
        val dp = resources.displayMetrics.density
        canvas.drawColor(Color.BLACK)
        // The buttons are on the right, the message at the top.
        val right = width - 118 * dp // clear of the camera button, which cancels
        val length = minOf(height - 72 * dp, right * 0.6f)
        board.set(right - length, 60 * dp, right, 60 * dp + length)

        photo?.let {
            val room = board.left - 24 * dp
            val scale = minOf(room / it.width, length / it.height)
            val w = it.width * scale
            val h = it.height * scale
            val x = 12 * dp + (room - w) / 2
            val y = board.centerY() - h / 2
            canvas.drawBitmap(it, null, RectF(x, y, x + w, y + h), paint)
        }

        val cell = length / 8
        for (view in 0 until 64) {
            val column = view % 8
            val row = view / 8
            val left = board.left + column * cell
            val top = board.top + row * cell
            val square = squareAt(view)
            paint.style = Paint.Style.FILL
            paint.color = if ((square % 8 + square / 8) % 2 == 1) Color.rgb(240, 217, 181) else Color.rgb(181, 136, 99)
            canvas.drawRect(left, top, left + cell, top + cell, paint)
            // A blue frame marks a square that has been changed.
            if (discs[square] != original[square]) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3 * dp
                paint.color = Color.rgb(41, 98, 255)
                canvas.drawRect(left + 2 * dp, top + 2 * dp, left + cell - 2 * dp, top + cell - 2 * dp, paint)
            }
            if (discs[square] != '.') {
                val white = discs[square] == 'w'
                paint.style = Paint.Style.FILL
                paint.color = if (white) Color.WHITE else Color.rgb(25, 25, 25)
                canvas.drawCircle(left + cell / 2, top + cell / 2, cell * 0.33f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.5f * dp
                paint.color = if (white) Color.rgb(25, 25, 25) else Color.WHITE
                canvas.drawCircle(left + cell / 2, top + cell / 2, cell * 0.33f, paint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP && board.contains(event.x, event.y)) {
            val column = ((event.x - board.left) * 8 / board.width()).toInt().coerceIn(0, 7)
            val row = ((event.y - board.top) * 8 / board.height()).toInt().coerceIn(0, 7)
            val square = squareAt(row * 8 + column)
            discs[square] = when (discs[square]) { '.' -> 'w'; 'w' -> 'b'; else -> '.' }
            invalidate()
        }
        return true
    }
}
