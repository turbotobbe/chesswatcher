package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View

/** Shows a video frame and collects taps on the corners a1, h1, h8, a8 in that order. */
class CornerView(context: Context, private val onChange: () -> Unit) : View(context) {
    val corners = ArrayList<PointF>() // in bitmap pixels
    var onFourth: () -> Unit = {}
    var bitmap: Bitmap? = null
        set(value) { field = value; invalidate() }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; textSize = 42f; strokeWidth = 4f }
    private val names = listOf("a1", "h1", "h8", "a8")

    private fun fit(b: Bitmap): Matrix = Matrix().apply {
        setRectToRect(
            RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()),
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            Matrix.ScaleToFit.CENTER,
        )
    }

    fun reset() { corners.clear(); invalidate(); onChange() }

    override fun onDraw(canvas: Canvas) {
        val b = bitmap ?: return
        val m = fit(b)
        canvas.drawBitmap(b, m, null)
        val pts = corners.map { val p = floatArrayOf(it.x, it.y); m.mapPoints(p); p }
        pts.forEachIndexed { i, p ->
            canvas.drawCircle(p[0], p[1], 10f, paint)
            canvas.drawText(names[i], p[0] + 12, p[1] - 12, paint)
            if (i > 0) canvas.drawLine(pts[i - 1][0], pts[i - 1][1], p[0], p[1], paint)
        }
        if (pts.size == 4) canvas.drawLine(pts[3][0], pts[3][1], pts[0][0], pts[0][1], paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val b = bitmap ?: return false
        if (event.action != MotionEvent.ACTION_UP) return true
        if (corners.size < 4) {
            val inverse = Matrix()
            fit(b).invert(inverse)
            val p = floatArrayOf(event.x, event.y)
            inverse.mapPoints(p)
            corners.add(PointF(p[0], p[1]))
            invalidate()
            onChange()
            if (corners.size == 4) onFourth()
        }
        return true
    }
}
