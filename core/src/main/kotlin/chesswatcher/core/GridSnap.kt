package chesswatcher.core

import kotlin.math.hypot

/** Brightness picture, row by row. */
class Gray(val width: Int, val height: Int, val pixels: FloatArray) {
    fun at(x: Double, y: Double): Float {
        val cx = x.coerceIn(0.0, width - 1.001)
        val cy = y.coerceIn(0.0, height - 1.001)
        val i = cx.toInt()
        val j = cy.toInt()
        val fx = (cx - i).toFloat()
        val fy = (cy - j).toFloat()
        val p = j * width + i
        val top = pixels[p] * (1 - fx) + pixels[p + 1] * fx
        val bottom = pixels[p + width] * (1 - fx) + pixels[p + width + 1] * fx
        return top * (1 - fy) + bottom * fy
    }
}

/**
 * Moves roughly placed board corners onto the real edges between dark and light squares.
 * Corners are x,y pairs going around the board; [snap] assumes the first one is a dark square.
 */
object GridSnap {
    class Result(val corners: DoubleArray, val score: Double)

    private const val LIMIT = 45f // one edge cannot count for more than this, so glare and pieces cannot dominate
    const val GOOD_SCORE = 8.0

    /** Board units (u from the a-file, v from rank 1, 0..8) to picture points. */
    private class Mapping(c: DoubleArray) {
        private val a: Double
        private val b: Double
        private val d: Double
        private val e: Double
        private val g: Double
        private val h: Double
        private val x0 = c[0]
        private val y0 = c[1]

        init {
            val sx = c[0] - c[2] + c[4] - c[6]
            val sy = c[1] - c[3] + c[5] - c[7]
            val dx1 = c[2] - c[4]
            val dx2 = c[6] - c[4]
            val dy1 = c[3] - c[5]
            val dy2 = c[7] - c[5]
            val det = dx1 * dy2 - dx2 * dy1
            g = (sx * dy2 - dx2 * sy) / det
            h = (dx1 * sy - sx * dy1) / det
            a = c[2] - c[0] + g * c[2]
            b = c[6] - c[0] + h * c[6]
            d = c[3] - c[1] + g * c[3]
            e = c[7] - c[1] + h * c[7]
        }

        fun x(u: Double, v: Double) = (a * u / 8 + b * v / 8 + x0) / (g * u / 8 + h * v / 8 + 1)
        fun y(u: Double, v: Double) = (d * u / 8 + e * v / 8 + y0) / (g * u / 8 + h * v / 8 + 1)
    }

    /**
     * How well the inner grid lines match a chess pattern with a dark a1.
     * [offset] is how far to each side of a line (in squares) the two colours are read.
     */
    fun score(picture: Gray, corners: DoubleArray, offset: Double): Double {
        val m = Mapping(corners)
        val samples = FloatArray(5)
        var total = 0.0
        for (line in 1..7) for (square in 0..7) for (vertical in 0..1) {
            // The square after the line is dark when line + square is even.
            val sign = if ((line + square) % 2 == 0) -1f else 1f
            for (k in 0..4) {
                val along = square + 0.2 + 0.15 * k
                fun read(across: Double) =
                    if (vertical == 1) picture.at(m.x(across, along), m.y(across, along))
                    else picture.at(m.x(along, across), m.y(along, across))
                samples[k] = sign * (read(line + offset) - read(line - offset))
            }
            samples.sort()
            // The middle three of five: a piece crossing the edge is ignored.
            total += ((samples[1] + samples[2] + samples[3]) / 3).coerceIn(-LIMIT, LIMIT)
        }
        return total / (7 * 8 * 2)
    }

    /**
     * [snap] for a camera on any side of the board: tries both colourings, whichever corner is
     * dark. [start] goes around the board; the result keeps its order.
     */
    fun snapAnySide(picture: Gray, start: DoubleArray): Result {
        val asGiven = snap(picture, start)
        // Starting one corner later swaps which squares count as dark.
        val turned = snap(picture, DoubleArray(8) { start[(it + 2) % 8] })
        if (asGiven.score >= turned.score) return asGiven
        return Result(DoubleArray(8) { turned.corners[(it + 6) % 8] }, turned.score)
    }

    fun snap(picture: Gray, start: DoubleArray): Result {
        // Size of a square next to each corner, from the two sides that meet there.
        val cell = DoubleArray(4) { i ->
            fun side(j: Int) = hypot(start[2 * j] - start[2 * i], start[2 * j + 1] - start[2 * i + 1])
            (side((i + 1) % 4) + side((i + 3) % 4)) / 16
        }
        val average = cell.average()
        fun allowed(c: DoubleArray) = (0..3).all {
            hypot(c[2 * it] - start[2 * it], c[2 * it + 1] - start[2 * it + 1]) < 1.2 * cell[it]
        }

        // Single corners, whole sides, and the whole grid can each be moved.
        val groups = listOf(
            listOf(0), listOf(1), listOf(2), listOf(3),
            listOf(0, 1), listOf(1, 2), listOf(2, 3), listOf(3, 0), listOf(0, 1, 2, 3),
        )

        // Reading at several distances gives a sharp peak exactly on the edge.
        fun sharp(c: DoubleArray, offsets: DoubleArray) = offsets.sumOf { score(picture, c, it) } / offsets.size

        fun refine(from: DoubleArray, offsets: DoubleArray, first: Double, last: Double): DoubleArray {
            var best = from
            var bestScore = sharp(best, offsets)
            var step = first
            while (step >= last) {
                var improved = false
                for (group in groups) for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val trial = best.copyOf()
                    for (i in group) {
                        trial[2 * i] += dx * step * cell[i]
                        trial[2 * i + 1] += dy * step * cell[i]
                    }
                    if (!allowed(trial)) continue
                    val s = sharp(trial, offsets)
                    if (s > bestScore + 1e-6) {
                        best = trial
                        bestScore = s
                        improved = true
                    }
                }
                if (!improved) step /= 2
            }
            return best
        }

        val wide = doubleArrayOf(0.25, 0.12)
        val fine = doubleArrayOf(0.16, 0.08, 0.04)

        // Try the whole grid shifted a bit in every direction and keep the best few starting points.
        val shifts = ArrayList<Pair<Double, DoubleArray>>()
        for (i in -4..4) for (j in -4..4) {
            val c = DoubleArray(8) { start[it] + (if (it % 2 == 0) i else j) * 0.15 * average }
            shifts.add(sharp(c, wide) to c)
        }
        val candidates = (shifts.sortedByDescending { it.first }.take(6).map { it.second } + start)
            .map { refine(it, wide, 0.3, 0.05) }
        var best = refine(candidates.maxBy { sharp(it, fine) }, fine, 0.12, 0.01)
        var bestScore = sharp(best, fine)

        // Shake the result to get out of near misses. Fixed seed: the same picture gives the same grid.
        val random = java.util.Random(1)
        repeat(40) { round ->
            val size = if (round % 2 == 0) 0.3 else 0.12
            val moved = random.nextInt(4)
            val trial = best.copyOf()
            for (i in 0..3) {
                val share = if (i == moved) 1.0 else 0.25
                trial[2 * i] += (random.nextDouble() - 0.5) * 2 * size * share * cell[i]
                trial[2 * i + 1] += (random.nextDouble() - 0.5) * 2 * size * share * cell[i]
            }
            if (allowed(trial)) {
                val refined = refine(trial, fine, 0.08, 0.01)
                val s = sharp(refined, fine)
                if (s > bestScore) { best = refined; bestScore = s }
            }
        }
        return Result(best, score(picture, best, 0.1))
    }
}
