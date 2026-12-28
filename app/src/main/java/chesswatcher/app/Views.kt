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
    var occupied: BooleanArray? = null
        private set
    /** What the model said, before any corrections by hand. */
    var read: BooleanArray? = null
        private set
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var dragged = -1
    private var placedFourth = false

    val showingPhoto get() = photo != null

    override fun onMeasure(w: Int, h: Int) = cover(w, h, ::setMeasuredDimension)

    /** Freeze [photo] on screen; [occupied] is added when it is ready. Null goes back to live. */
    fun show(photo: Bitmap?, occupied: BooleanArray? = null) {
        this.photo = photo
        this.occupied = occupied?.copyOf()
        read = occupied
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
                val corrected = full != read?.get(n)
                if (!full && !corrected) return@forEachIndexed
                val x = (n % 8).toFloat()
                val y = (n / 8).toFloat()
                val path = Path()
                listOf(point(x, y), point(x + 1, y), point(x + 1, y + 1), point(x, y + 1)).forEachIndexed { i, p ->
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                paint.style = Paint.Style.FILL
                // Blue marks a square corrected by hand.
                paint.color = if (corrected) Color.argb(130, 41, 121, 255) else Color.argb(110, 255, 193, 7)
                canvas.drawPath(path, paint)
                val middle = point(x + 0.5f, y + 0.5f)
                paint.color = if (corrected) Color.rgb(41, 98, 255) else Color.rgb(255, 111, 0)
                if (full) canvas.drawCircle(middle.x, middle.y, 6 * dp, paint)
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
        if (photo != null) {
            // Tapping a square of the result corrects it.
            val full = occupied ?: return true
            if (event.action == MotionEvent.ACTION_UP) {
                val p = apply(boardMap(false), event.x, event.y)
                if (p.x >= 0 && p.x < 8 && p.y >= 0 && p.y < 8) {
                    val n = p.y.toInt() * 8 + p.x.toInt()
                    full[n] = !full[n]
                    invalidate()
                }
            }
            return true
        }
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
