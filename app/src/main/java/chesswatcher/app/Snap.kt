package chesswatcher.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import chesswatcher.core.Gray
import chesswatcher.core.GridSnap

/** Snaps tapped corners to the board in [picture]. Null if no convincing board is found there. */
fun snapCorners(picture: Bitmap, corners: List<PointF>): List<PointF>? {
    // Work on a smaller copy; it is faster and less noisy.
    val scale = (1280f / maxOf(picture.width, picture.height)).coerceAtMost(1f)
    val width = (picture.width * scale).toInt()
    val height = (picture.height * scale).toInt()
    val small = Bitmap.createScaledBitmap(picture, width, height, true)
    val pixels = IntArray(width * height)
    small.getPixels(pixels, 0, width, 0, 0, width, height)
    val gray = Gray(width, height, FloatArray(pixels.size) {
        val c = pixels[it]
        0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
    })
    val start = DoubleArray(8) { i -> (if (i % 2 == 0) corners[i / 2].x else corners[i / 2].y).toDouble() * scale }
    val found = GridSnap.snapAnySide(gray, start)
    if (found.score < GridSnap.GOOD_SCORE) return null
    return List(4) { PointF((found.corners[2 * it] / scale).toFloat(), (found.corners[2 * it + 1] / scale).toFloat()) }
}
