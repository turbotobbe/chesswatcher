package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import chesswatcher.core.Squares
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
    private var occupied: BooleanArray? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var dragged = -1
    private var placedFourth = false

    val showingPhoto get() = photo != null

    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)

    /** Freeze [photo] on screen; [occupied] is added when it is ready. Null goes back to live. */
    fun show(photo: Bitmap?, occupied: BooleanArray? = null) {
        this.photo = photo
        this.occupied = occupied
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
            occupied?.forEachIndexed { n, full ->
                if (!full) return@forEachIndexed
                val x = (n % 8).toFloat()
                val y = (n / 8).toFloat()
                val path = Path()
                listOf(point(x, y), point(x + 1, y), point(x + 1, y + 1), point(x, y + 1)).forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(110, 255, 193, 7)
                canvas.drawPath(path, paint)
                val middle = point(x + 0.5f, y + 0.5f)
                paint.color = Color.rgb(255, 111, 0)
                canvas.drawCircle(middle.x, middle.y, 6 * dp, paint)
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
 * For reporting a wrong reading: the photo, and next to it a board as seen from the camera with
 * a disc on each occupied square. Tapping a square changes it.
 */
class BoardView(context: Context) : View(context) {
    private var photo: Bitmap? = null
    /** What the model said. */
    var read: BooleanArray? = null
        private set
    /** The reading with the corrections made by tapping. */
    var truth: BooleanArray? = null
        private set
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val board = RectF()

    fun show(photo: Bitmap, read: BooleanArray) {
        this.photo = photo
        this.read = read
        truth = read.copyOf()
        invalidate()
    }

    fun clear() {
        photo = null
        read = null
        truth = null
    }

    override fun onDraw(canvas: Canvas) {
        val picture = photo ?: return
        val dp = resources.displayMetrics.density
        canvas.drawColor(Color.BLACK)
        // The buttons are on the right, the message at the top.
        val right = width - 118 * dp // clear of the camera button, which cancels
        val side = minOf(height - 72 * dp, right * 0.6f)
        board.set(right - side, 60 * dp, right, 60 * dp + side)

        val room = board.left - 24 * dp
        val scale = minOf(room / picture.width, side / picture.height)
        val w = picture.width * scale
        val h = picture.height * scale
        val x = 12 * dp + (room - w) / 2
        val y = board.centerY() - h / 2
        canvas.drawBitmap(picture, null, RectF(x, y, x + w, y + h), paint)

        val cell = side / 8
        paint.style = Paint.Style.FILL
        for (n in 0 until 64) {
            val column = n % 8
            val row = n / 8
            val left = board.left + column * cell
            val top = board.top + row * cell
            paint.color = if ((column + row) % 2 == 0) Color.rgb(240, 217, 181) else Color.rgb(181, 136, 99)
            canvas.drawRect(left, top, left + cell, top + cell, paint)
            val full = truth?.get(n) == true
            // A blue frame marks a square that has been changed.
            if (full != (read?.get(n) == true)) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3 * dp
                paint.color = Color.rgb(41, 98, 255)
                canvas.drawRect(left + 2 * dp, top + 2 * dp, left + cell - 2 * dp, top + cell - 2 * dp, paint)
                paint.style = Paint.Style.FILL
            }
            if (full) {
                paint.color = Color.rgb(33, 33, 33)
                canvas.drawCircle(left + cell / 2, top + cell / 2, cell * 0.32f, paint)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val squares = truth ?: return true
        if (event.action == MotionEvent.ACTION_UP && board.contains(event.x, event.y)) {
            val column = ((event.x - board.left) * 8 / board.width()).toInt().coerceIn(0, 7)
            val row = ((event.y - board.top) * 8 / board.height()).toInt().coerceIn(0, 7)
            squares[row * 8 + column] = !squares[row * 8 + column]
            invalidate()
        }
        return true
    }
}
