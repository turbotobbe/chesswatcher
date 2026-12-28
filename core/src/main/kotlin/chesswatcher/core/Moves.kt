package chesswatcher.core

import kotlin.math.abs

/*
 * Finds the move made between two pictures of the board. Two things are weighed: how much
 * each square's look changed, and how the occupancy model's opinion of it changed. The model
 * alone is often wrong, but mostly in the same way in both pictures.
 *
 * "View" squares count row by row from the far left square as the camera sees the board.
 * Chess squares are a1 = 0 ... h8 = 63.
 */

/** The side of the picture where White sits. */
enum class Side { NEAR, LEFT, FAR, RIGHT }

fun viewIndex(square: Int, white: Side): Int {
    val file = square % 8
    val rank = square / 8
    return when (white) {
        Side.NEAR -> (7 - rank) * 8 + file
        Side.LEFT -> file * 8 + rank
        Side.FAR -> rank * 8 + (7 - file)
        Side.RIGHT -> (7 - file) * 8 + (7 - rank)
    }
}

object Look {
    private const val FLAT = 500
    private const val CELL = 50
    private const val SHIFT = 4

    /** Below this, the second most changed square is only noise: nothing was moved. */
    const val NOTHING = 0.035

    /**
     * How much each view square changed between two flattened boards (see [Squares.flatten]).
     * Only the lower middle of a square is compared: that is where its own piece stands.
     */
    fun change(before: IntArray, after: IntArray): DoubleArray {
        val (dx, dy) = shift(before, after)
        val a = medians(before)
        val b = medians(after)
        return DoubleArray(64) { n ->
            val left = CELL + n % 8 * CELL
            val top = CELL + n / 8 * CELL
            var sum = 0.0
            var count = 0
            for (y in top + 20 until top + 47) for (x in left + 7 until left + 42) {
                val p = before[y * FLAT + x]
                val q = after[(y + dy) * FLAT + x + dx]
                for (c in 0..2) {
                    val s = 16 - 8 * c
                    sum += abs(((p shr s) and 255) / a[c] - ((q shr s) and 255) / b[c])
                }
                count += 3
            }
            sum / count
        }
    }

    /** The typical red, green and blue of a board, to even out changes in light. */
    private fun medians(flat: IntArray) = DoubleArray(3) { c ->
        val counts = IntArray(256)
        for (y in CELL until FLAT - CELL) for (x in CELL until FLAT - CELL) {
            counts[(flat[y * FLAT + x] shr (16 - 8 * c)) and 255]++
        }
        var seen = 0
        var value = 0
        while (seen + counts[value] < 80_000) seen += counts[value++]
        maxOf(value, 1).toDouble()
    }

    /** How far the second picture has moved, if the camera was nudged. */
    private fun shift(before: IntArray, after: IntArray): Pair<Int, Int> {
        fun grey(p: Int) = ((p shr 16) and 255) + ((p shr 8) and 255) + (p and 255)
        var best = 0 to 0
        var bestError = Int.MAX_VALUE
        val errors = IntArray(80 * 80)
        for (dy in -SHIFT..SHIFT) for (dx in -SHIFT..SHIFT) {
            var i = 0
            for (y in CELL until FLAT - CELL step 5) for (x in CELL until FLAT - CELL step 5) {
                errors[i++] = abs(grey(before[y * FLAT + x]) - grey(after[(y + dy) * FLAT + x + dx]))
            }
            errors.sort()
            val error = errors[errors.size / 2]
            if (error < bestError || (error == bestError && abs(dx) + abs(dy) < abs(best.first) + abs(best.second))) {
                best = dx to dy
                bestError = error
            }
        }
        return best
    }

    fun nothingMoved(change: DoubleArray): Boolean {
        val sorted = change.sortedArray()
        return sorted[62] - (sorted[31] + sorted[32]) / 2 < NOTHING
    }

    /** [change] on a scale from 0 (still) to about 1 (moved). */
    fun evidence(change: DoubleArray): DoubleArray {
        val sorted = change.sortedArray()
        val median = (sorted[31] + sorted[32]) / 2
        val scale = maxOf(sorted[61] - median, 1e-6)
        val e = DoubleArray(64) { ((change[it] - median) / scale).coerceIn(0.0, 1.2) }
        // A piece leans away from the camera, into the squares above its own.
        return DoubleArray(64) { if (it < 56) e[it] - 0.3 * e[it + 8] else e[it] }
    }

    /**
     * Guesses where White sits from a picture of the starting position: Black's end of the
     * board is the darkest.
     */
    fun whiteSide(flat: IntArray): Side {
        fun brightness(row: Int, column: Int): Double {
            var sum = 0L
            for (y in 0 until 30) for (x in 0 until 30) {
                val p = flat[(CELL + row * CELL + 17 + y) * FLAT + CELL + column * CELL + 10 + x]
                sum += ((p shr 16) and 255) + ((p shr 8) and 255) + (p and 255)
            }
            return sum / 2700.0
        }
        // The middle of the board is empty, whichever way it is turned.
        val empty = DoubleArray(2) { colour ->
            (2..5).flatMap { r -> (2..5).filter { (r + it) % 2 == colour }.map { brightness(r, it) } }.average()
        }
        fun end(rows: IntRange, columns: IntRange) =
            rows.flatMap { r -> columns.map { brightness(r, it) - empty[(r + it) % 2] } }.average()
        val ends = listOf(end(0..1, 0..7), end(0..7, 6..7), end(6..7, 0..7), end(0..7, 0..1))
        // Black far, right, near or left puts White near, left, far or right.
        return Side.values()[ends.indices.minBy { ends[it] }]
    }
}

/** The position reached by the moves so far. */
class Game(moves: List<Move> = emptyList()) {
    private val positions = arrayListOf(Position.start())
    val moves = ArrayList<Move>()

    init {
        moves.forEach { play(it) }
    }

    val position get() = positions.last()

    fun play(move: Move) {
        positions.add(position.play(move))
        moves.add(move)
    }

    fun takeBack() {
        if (moves.isEmpty()) return
        positions.removeAt(positions.lastIndex)
        moves.removeAt(moves.lastIndex)
    }

    /** Whether move number [ply] (from 0) follows the rules of chess. */
    fun legal(ply: Int) = positions[ply].legalMoves().any { it.from == moves[ply].from && it.to == moves[ply].to }

    /**
     * Every way to move one piece (or castle) from [position]. How pieces are allowed to move
     * is deliberately not considered.
     */
    fun candidates(position: Position = this.position): List<Move> {
        val board = position.board
        val white = position.whiteToMove
        fun own(c: Char) = c != '.' && c.isUpperCase() == white
        val out = ArrayList<Move>()
        for (from in 0..63) {
            val piece = board[from]
            if (!own(piece)) continue
            val king = piece.uppercaseChar() == 'K'
            for (to in 0..63) {
                if (own(board[to]) || board[to].uppercaseChar() == 'K') continue
                // Two squares along the home row is how castling is written, handled below.
                if (king && from % 8 == 4 && from / 8 == to / 8 && abs(to - from) == 2) continue
                val last = to / 8 == (if (white) 7 else 0)
                out.add(Move(from, to, if (piece.uppercaseChar() == 'P' && last) 'Q' else null))
            }
        }
        val home = if (white) 4 else 60
        val king = if (white) 'K' else 'k'
        val rook = if (white) 'R' else 'r'
        if (board[home] == king) {
            if (board[home + 3] == rook && board[home + 1] == '.' && board[home + 2] == '.') out.add(Move(home, home + 2))
            if (board[home - 4] == rook && (1..3).all { board[home - it] == '.' }) out.add(Move(home, home - 2))
        }
        return out
    }

    /**
     * The candidate moves, the most likely first. [evidence] is from [Look.evidence];
     * [before] and [after] are the model's probability of "occupied" for each view square.
     */
    fun rank(evidence: DoubleArray, before: FloatArray, after: FloatArray, white: Side,
             position: Position = this.position): List<Move> {
        fun score(move: Move): Double {
            val next = position.play(move).board
            var total = 0.0
            for (square in position.changedSquares(move)) {
                val v = viewIndex(square, white)
                total += evidence[v] - 0.5
                val was = position.board[square] != '.'
                val now = next[square] != '.'
                total += when {
                    was && !now -> (before[v] - after[v]).toDouble()
                    !was && now -> (after[v] - before[v]).toDouble()
                    else -> -0.3 * abs(before[v] - after[v])
                }
            }
            return total
        }
        return candidates(position).map { it to score(it) }.sortedByDescending { it.second }.map { it.first }
    }

    /**
     * Makes the game agree with [discs], the board as the user says it is now: 'w', 'b' or
     * '.' for each chess square. The last move is redone to fit, or taken back, or one more
     * move is added after it. Returns false, changing nothing, if none of that fits.
     * The other arguments are those of [rank], for the pictures around the last move.
     */
    fun correct(discs: CharArray, evidence: DoubleArray, before: FloatArray, after: FloatArray, white: Side): Boolean {
        if (discs.contentEquals(discs(position))) return true
        if (moves.isNotEmpty()) {
            val previous = positions[positions.size - 2]
            val ranked = rank(evidence, before, after, white, previous)
            // The same colours if possible; otherwise the same occupied squares.
            val fit = ranked.firstOrNull { discs(previous.play(it)).contentEquals(discs) }
            if (fit != null) {
                takeBack()
                play(fit)
                return true
            }
            if (discs(previous).contentEquals(discs)) {
                takeBack()
                return true
            }
        }
        // One more move, for a press that saw nothing.
        candidates().firstOrNull { discs(position.play(it)).contentEquals(discs) }?.let {
            play(it)
            return true
        }
        if (moves.isNotEmpty()) {
            val previous = positions[positions.size - 2]
            // Two moves since the last picture but one: a press of the button was missed.
            for (first in rank(evidence, before, after, white, previous)) {
                val middle = previous.play(first)
                val second = candidates(middle).firstOrNull { discs(middle.play(it)).contentEquals(discs) } ?: continue
                takeBack()
                play(first)
                play(second)
                return true
            }
        }
        return false
    }

    companion object {
        fun discs(position: Position) = CharArray(64) {
            val c = position.board[it]
            if (c == '.') '.' else if (c.isUpperCase()) 'w' else 'b'
        }
    }
}
