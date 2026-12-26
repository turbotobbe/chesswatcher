package chesswatcher.core

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Where the camera is, in board units (u from the a-file, v from rank 1), worked out from the
 * four corners (a1, h1, h8, a8 as x,y pairs) of a square board in a picture of [width] x [height].
 */
class Camera(val u: Double, val v: Double, val height: Double) {
    /**
     * Which squares a piece standing on [square] shows up on when the board is seen "from above"
     * after straightening: its own, plus the ones it leans over. [tall] is in squares.
     */
    fun covers(square: Int, tall: Double): Set<Int> {
        val x = square % 8 + 0.5
        val y = square / 8 + 0.5
        val stretch = tall / (height - tall).coerceAtLeast(1.0)
        val out = HashSet<Int>()
        for (step in 0..10) {
            val px = x + (x - u) * stretch * step / 10
            val py = y + (y - v) * stretch * step / 10
            // A piece has some width, so look a little to each side too.
            for (dx in listOf(-0.3, 0.0, 0.3)) for (dy in listOf(-0.3, 0.0, 0.3)) {
                val f = kotlin.math.floor(px + dx).toInt()
                val r = kotlin.math.floor(py + dy).toInt()
                if (f in 0..7 && r in 0..7) out.add(r * 8 + f)
            }
        }
        out.add(square)
        return out
    }

    companion object {
        fun from(corners: DoubleArray, width: Int, height: Int): Camera {
            // Homography from the board to the picture, with the picture centre as origin.
            val c = DoubleArray(8) { corners[it] - if (it % 2 == 0) width / 2.0 else height / 2.0 }
            val sx = c[0] - c[2] + c[4] - c[6]
            val sy = c[1] - c[3] + c[5] - c[7]
            val dx1 = c[2] - c[4]
            val dx2 = c[6] - c[4]
            val dy1 = c[3] - c[5]
            val dy2 = c[7] - c[5]
            val det = dx1 * dy2 - dx2 * dy1
            val g = (sx * dy2 - dx2 * sy) / det
            val h = (dx1 * sy - sx * dy1) / det
            val h1 = doubleArrayOf((c[2] - c[0] + g * c[2]) / 8, (c[3] - c[1] + g * c[3]) / 8, g / 8)
            val h2 = doubleArrayOf((c[6] - c[0] + h * c[6]) / 8, (c[7] - c[1] + h * c[7]) / 8, h / 8)
            val h3 = doubleArrayOf(c[0], c[1], 1.0)

            // Focal length: the two board directions must be at right angles and equally long.
            val a1 = h1[0] * h2[0] + h1[1] * h2[1]
            val b1 = h1[2] * h2[2]
            val a2 = h1[0] * h1[0] + h1[1] * h1[1] - h2[0] * h2[0] - h2[1] * h2[1]
            val b2 = h1[2] * h1[2] - h2[2] * h2[2]
            val inverse = -(a1 * b1 + a2 * b2) / (a1 * a1 + a2 * a2) // 1 / focal^2
            val usual = maxOf(width, height) * 0.8
            var focal = if (inverse > 0) sqrt(1 / inverse) else usual
            if (focal < usual * 0.5 || focal > usual * 2) focal = usual // looking straight down tells nothing

            fun ray(p: DoubleArray) = doubleArrayOf(p[0] / focal, p[1] / focal, p[2])
            fun dot(p: DoubleArray, q: DoubleArray) = p[0] * q[0] + p[1] * q[1] + p[2] * q[2]
            var r1 = ray(h1)
            var r2 = ray(h2)
            val scale = (sqrt(dot(r1, r1)) + sqrt(dot(r2, r2))) / 2
            r1 = DoubleArray(3) { r1[it] / scale }
            r2 = DoubleArray(3) { r2[it] / scale }
            val r3 = doubleArrayOf(
                r1[1] * r2[2] - r1[2] * r2[1], r1[2] * r2[0] - r1[0] * r2[2], r1[0] * r2[1] - r1[1] * r2[0],
            )
            val t = ray(h3).let { p -> DoubleArray(3) { p[it] / scale } }
            return Camera(-dot(r1, t), -dot(r2, t), abs(dot(r3, t)))
        }
    }
}
