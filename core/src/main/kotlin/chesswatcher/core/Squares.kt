package chesswatcher.core

/**
 * Cuts the 64 squares out of a photo the way chesscog does for its occupancy classifier:
 * the board is flattened to 50 pixels per square with one square of margin, and each
 * square is cut out with half a square of surroundings (100 x 100 pixels).
 */
object Squares {
    const val SIDE = 100
    private const val CELL = 50
    private const val FLAT = 10 * CELL
    private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
    private val DEVIATION = floatArrayOf(0.229f, 0.224f, 0.225f)

    /**
     * Puts tapped corners (x,y pairs, any order) in the order near-left, near-right,
     * far-right, far-left, as seen by someone behind the camera.
     */
    fun order(points: DoubleArray): DoubleArray {
        val byHeight = (0..3).sortedBy { points[2 * it + 1] }
        val far = byHeight.take(2).sortedBy { points[2 * it] }
        val near = byHeight.drop(2).sortedBy { points[2 * it] }
        val order = listOf(near[0], near[1], far[1], far[0])
        return DoubleArray(8) { points[2 * order[it / 2] + it % 2] }
    }

    /**
     * The network input: 64 pictures of 3 x 100 x 100 numbers, row by row from the far left
     * square. [pixels] is the photo as ARGB, [corners] as returned by [order].
     */
    fun cut(pixels: IntArray, width: Int, height: Int, corners: DoubleArray) =
        cut(flatten(pixels, width, height, corners))

    /** The same, from a board already flattened by [flatten]. */
    fun cut(flat: IntArray): FloatArray {
        val out = FloatArray(64 * 3 * SIDE * SIDE)
        var i = 0
        for (row in 0..7) for (column in 0..7) for (channel in 0..2) {
            val left = column * CELL + CELL / 2
            val top = row * CELL + CELL / 2
            for (y in top until top + SIDE) for (x in left until left + SIDE) {
                val value = (flat[y * FLAT + x] shr (16 - 8 * channel)) and 255
                out[i++] = (value / 255f - MEAN[channel]) / DEVIATION[channel]
            }
        }
        return out
    }

    /** The board seen from straight above; black where it falls outside the photo. */
    fun flatten(pixels: IntArray, width: Int, height: Int, corners: DoubleArray): IntArray {
        // Flat picture to photo: the corners land on (50,450), (450,450), (450,50), (50,50).
        val map = homography(
            doubleArrayOf(50.0, 450.0, 450.0, 450.0, 450.0, 50.0, 50.0, 50.0), corners
        )
        fun pixel(x: Int, y: Int) = if (x in 0 until width && y in 0 until height) pixels[y * width + x] else 0
        return IntArray(FLAT * FLAT) { n ->
            val u = (n % FLAT).toDouble()
            val v = (n / FLAT).toDouble()
            val w = map[6] * u + map[7] * v + 1
            val x = (map[0] * u + map[1] * v + map[2]) / w
            val y = (map[3] * u + map[4] * v + map[5]) / w
            val i = Math.floor(x).toInt()
            val j = Math.floor(y).toInt()
            val fx = x - i
            val fy = y - j
            val a = pixel(i, j)
            val b = pixel(i + 1, j)
            val c = pixel(i, j + 1)
            val d = pixel(i + 1, j + 1)
            var result = 0
            for (shift in intArrayOf(16, 8, 0)) {
                val top = ((a shr shift) and 255) * (1 - fx) + ((b shr shift) and 255) * fx
                val bottom = ((c shr shift) and 255) * (1 - fx) + ((d shr shift) and 255) * fx
                result = result or ((top * (1 - fy) + bottom * fy + 0.5).toInt() shl shift)
            }
            result
        }
    }

    /** The 8 numbers of the perspective map that takes four points [from] onto four points [to]. */
    fun homography(from: DoubleArray, to: DoubleArray): DoubleArray {
        val rows = Array(8) { DoubleArray(9) }
        for (p in 0..3) {
            val u = from[2 * p]
            val v = from[2 * p + 1]
            val x = to[2 * p]
            val y = to[2 * p + 1]
            rows[2 * p] = doubleArrayOf(u, v, 1.0, 0.0, 0.0, 0.0, -u * x, -v * x, x)
            rows[2 * p + 1] = doubleArrayOf(0.0, 0.0, 0.0, u, v, 1.0, -u * y, -v * y, y)
        }
        for (column in 0..7) {
            val pivot = (column..7).maxBy { Math.abs(rows[it][column]) }
            rows[column] = rows[pivot].also { rows[pivot] = rows[column] }
            for (r in 0..7) if (r != column) {
                val factor = rows[r][column] / rows[column][column]
                for (k in column..8) rows[r][k] -= factor * rows[column][k]
            }
        }
        return DoubleArray(8) { rows[it][8] / rows[it][it] }
    }
}
