package chesswatcher.core

import kotlin.math.abs
import kotlin.math.sqrt

const val SAMPLES = 8 // samples per square side

/** One video frame reduced to 64 squares of SAMPLES x SAMPLES brightness values, brightness-normalised. */
class BoardFrame(val values: FloatArray) {
    init { require(values.size == 64 * SAMPLES * SAMPLES) }

    fun difference(other: BoardFrame): FloatArray = FloatArray(64) { sq ->
        val n = SAMPLES * SAMPLES
        var sum = 0f
        for (i in sq * n until (sq + 1) * n) sum += abs(values[i] - other.values[i])
        sum / n
    }

    companion object {
        fun normalised(raw: FloatArray): BoardFrame {
            val mean = raw.average().toFloat()
            var v = 0f
            for (x in raw) v += (x - mean) * (x - mean)
            val sd = sqrt(v / raw.size).coerceAtLeast(1f)
            return BoardFrame(FloatArray(raw.size) { (raw[it] - mean) / sd })
        }
    }
}

private const val STILL_MS = 400L

data class Detected(val move: Move, val timeMs: Long, val uncertain: Boolean)

/**
 * Feed frames in time order. A move is read when the picture has been still for a moment
 * and the changed squares match a legal move (or two quick moves).
 * [fixed] maps a ply number (0 = White's first move) to a move the user has corrected.
 */
class Tracker(
    private val fixed: Map<Int, Move> = emptyMap(),
    private val changeThreshold: Float = 0.22f,
    private val motionThreshold: Float = 0.18f,
) {
    var position = Position.start()
        private set
    val moves = ArrayList<Detected>()

    private var reference: BoardFrame? = null
    private val recent = ArrayDeque<Pair<Long, BoardFrame>>() // the last moments, to judge stillness

    fun add(frame: BoardFrame, timeMs: Long) {
        // Compare with the frame just before and with one from at least STILL_MS ago,
        // so a slowly moving hand does not count as still however often we look.
        while (recent.size > 1 && recent[1].first <= timeMs - STILL_MS) recent.removeFirst()
        val older = recent.firstOrNull()?.second
        val newest = recent.lastOrNull()?.second
        recent.addLast(timeMs to frame)
        if (older == null || newest == null) return

        val moving = HashSet<Int>()
        for (earlier in listOf(older, newest)) {
            frame.difference(earlier).forEachIndexed { square, d -> if (d > motionThreshold) moving.add(square) }
        }
        if (moving.size > 2) return
        val ref = reference
        if (ref == null) { reference = frame; return }

        val diff = frame.difference(ref)
        val changed = (0..63).filter { diff[it] > changeThreshold && it !in moving }.toSet()
        // A square that is still moving may be flicker, but not if a change is on it too.
        if (moving.any { diff[it] > changeThreshold } && changed.size < 2) return
        if (changed.isEmpty()) { if (moving.isEmpty()) reference = frame; return } // follow slow light changes
        if (changed.size < 2 || changed.size > 9) return

        val found = explain(diff, changed) ?: return
        for ((i, move) in found.first.withIndex()) {
            val ply = moves.size
            val chosen = fixed[ply]?.takeIf { it in position.legalMoves() } ?: move
            val doubt = fixed[ply] == null && (found.second || chosen.promotion != null || i > 0)
            moves.add(Detected(chosen, timeMs, doubt))
            position = position.play(chosen)
        }
        reference = frame
    }

    /**
     * The user says what was really played at [ply]. Later moves are kept while they are still legal.
     * With null, the move and everything after it is removed, and the next still picture
     * is taken as the new starting point.
     */
    fun correct(ply: Int, move: Move?) {
        val later = moves.drop(ply + 1)
        while (moves.size > ply) moves.removeAt(moves.lastIndex)
        position = Position.start()
        for (d in moves) position = position.play(d.move)
        if (move == null) {
            reference = null
            recent.clear()
            return
        }
        val time = later.firstOrNull()?.timeMs ?: 0L
        moves.add(Detected(move, time, false))
        position = position.play(move)
        for (d in later) {
            if (d.move !in position.legalMoves()) break
            moves.add(d)
            position = position.play(d.move)
        }
    }

    /** Returns the moves and whether another choice scored almost as well. */
    private fun explain(diff: FloatArray, changed: Set<Int>): Pair<List<Move>, Boolean>? {
        fun score(squares: Collection<Int>) = squares.sumOf { (diff[it] - changeThreshold).toDouble() }
        fun fits(squares: Collection<Int>) =
            squares.count { it in changed } >= squares.size - (if (squares.size > 2) 1 else 0) &&
                changed.count { it !in squares } <= 1

        val single = position.legalMoves()
            .filter { it.promotion == null || it.promotion == 'Q' }
            .map { it to position.changedSquares(it) }
            .filter { fits(it.second) }
            .map { listOf(it.first) to score(it.second) }
            .sortedByDescending { it.second }
        var candidates = single

        if (candidates.isEmpty() && changed.size >= 3) {
            val pairs = ArrayList<Pair<List<Move>, Double>>()
            for (a in position.legalMoves()) {
                if (a.promotion != null && a.promotion != 'Q') continue
                val mid = position.play(a)
                for (b in mid.legalMoves()) {
                    if (b.promotion != null && b.promotion != 'Q') continue
                    val end = mid.play(b).board
                    val squares = (0..63).filter { position.board[it] != end[it] }
                    if (squares.size >= 3 && fits(squares)) pairs.add(listOf(a, b) to score(squares))
                }
            }
            candidates = pairs.sortedByDescending { it.second }
        }
        val best = candidates.firstOrNull() ?: return null
        val close = candidates.size > 1 && best.second - candidates[1].second < 0.1
        return best.first to close
    }
}
