package chesswatcher.app

import android.graphics.Bitmap
import android.graphics.PointF
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.calib3d.Calib3d
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.max

/**
 * Finds a1, h1, h8, a8 from the grid of square corners in the middle of the board.
 * With pieces in the starting position it also works out which side is White.
 */
object CornerFinder {
    val ready: Boolean by lazy { OpenCVLoader.initLocal() }

    fun find(picture: Bitmap): List<PointF>? {
        val rgba = Mat()
        Utils.bitmapToMat(picture, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        val scale = 960.0 / max(960, max(gray.width(), gray.height()))
        Imgproc.resize(gray, gray, Size(), scale, scale, Imgproc.INTER_AREA)
        val flags = Calib3d.CALIB_CB_EXHAUSTIVE or Calib3d.CALIB_CB_NORMALIZE_IMAGE
        for ((cols, rows) in listOf(7 to 7, 7 to 5, 7 to 3)) {
            val grid = MatOfPoint2f()
            if (!Calib3d.findChessboardCornersSB(gray, Size(cols.toDouble(), rows.toDouble()), grid, flags)) continue
            return orient(gray, grid, cols, rows)?.map { PointF((it.x / scale).toFloat(), (it.y / scale).toFloat()) }
        }
        return null
    }

    private fun orient(gray: Mat, grid: MatOfPoint2f, cols: Int, rows: Int): List<Point>? {
        var best: List<Point>? = null
        var bestScore = -Double.MAX_VALUE
        for (offset in 1..8 - rows) { // which grid line the first found row is on
            val board = MatOfPoint2f(*Array(cols * rows) { Point(1.0 + it % cols, (offset + it / cols).toDouble()) })
            val h = Calib3d.findHomography(board, grid)
            val outer = MatOfPoint2f()
            Core.perspectiveTransform(
                MatOfPoint2f(Point(0.0, 0.0), Point(8.0, 0.0), Point(8.0, 8.0), Point(0.0, 8.0)), outer, h,
            )
            val p = outer.toArray()
            var q = listOf(p[3], p[2], p[1], p[0])
            // a1-h1-h8-a8 must run the right way round, or the board is mirrored.
            val area = (0..3).sumOf { q[it].x * q[(it + 1) % 4].y - q[(it + 1) % 4].x * q[it].y }
            if (area > 0) q = listOf(q[1], q[0], q[3], q[2])
            for (turn in 0..3) {
                val corners = q.drop(turn) + q.take(turn)
                val flat = Mat()
                val transform = Imgproc.getPerspectiveTransform(
                    MatOfPoint2f(*corners.toTypedArray()),
                    MatOfPoint2f(Point(0.0, 256.0), Point(256.0, 256.0), Point(256.0, 0.0), Point(0.0, 0.0)),
                )
                Imgproc.warpPerspective(gray, flat, transform, Size(256.0, 256.0))
                val mean = DoubleArray(64)
                val spread = DoubleArray(64)
                for (i in 0 until 64) {
                    val m = MatOfDouble()
                    val s = MatOfDouble()
                    Core.meanStdDev(flat.submat(Rect(i % 8 * 32 + 8, i / 8 * 32 + 8, 16, 16)), m, s)
                    mean[i] = m.toArray()[0]
                    spread[i] = s.toArray()[0]
                }
                // Rows 0..7 run from rank 8 (top) to rank 1. White pieces are the lighter ones.
                if ((0..15).sumOf { mean[it] } > (48..63).sumOf { mean[it] }) continue
                val withPieces = ((0..15) + (48..63)).sumOf { spread[it] } / 32
                val middle = (16..47).sumOf { spread[it] } / 32
                if (withPieces - middle > bestScore) {
                    bestScore = withPieces - middle
                    best = corners
                }
            }
        }
        return best
    }
}
