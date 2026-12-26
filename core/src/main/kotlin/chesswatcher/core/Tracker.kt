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
private const val GOOD_ENOUGH = 0.2
private const val MOST_UNEXPLAINED = 1.2
private const val SUSPICIOUS = 0.2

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
    private val camera: Camera? = null, // without it, pieces are taken not to lean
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
        if (changed.size < 2 || changed.size > 20) return

        for (square in moving) diff[square] = 0f // flicker elsewhere is no evidence
        val found = explain(diff) ?: return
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

    /** A move, or two, with how well it explains the picture. */
    private class Choice(val moves: List<Move>, val score: Double, val unexplained: Double)

    /** How tall each piece is, in squares. */
    private fun tall(piece: Char) = when (piece.uppercaseChar()) {
        'P' -> 0.9
        'R' -> 1.0
        'N' -> 1.1
        'B' -> 1.3
        'Q' -> 1.6
        'K' -> 1.8
        else -> 0.0
    }

    private val footprints = HashMap<Int, Set<Int>>()

    private fun covers(square: Int, piece: Char): Set<Int> {
        if (piece == '.') return emptySet()
        val camera = camera ?: return setOf(square)
        return footprints.getOrPut(square * 128 + piece.code) { camera.covers(square, tall(piece)) }
    }

    /**
     * Scores the change from [before] to [after] against the picture. The squares that really
     * change count most, squares a piece leans over may change, and any other change counts against.
     * Null if one of the squares shows no sign of having changed.
     */
    private fun rate(diff: FloatArray, before: CharArray, after: CharArray, moves: List<Move>): Choice? {
        val core = (0..63).filter { before[it] != after[it] }
        val lean = HashSet<Int>()
        var score = 0.0
        var silent = 0
        for (square in core) {
            val seenOn = covers(square, before[square]) + covers(square, after[square])
            lean.addAll(seenOn)
            val evidence = diff[square] - changeThreshold
            score += 2 * evidence.coerceIn(-0.2f, 0.4f)
            // Neither the square nor anything its piece leans over changed.
            if (seenOn.none { diff[it] > changeThreshold } && evidence <= 0) silent++
        }
        if (silent > (if (core.size > 2) 1 else 0)) return null
        var outside = 0.0
        for (square in 0..63) {
            if (square in core) continue
            val extra = (diff[square] - changeThreshold).coerceAtLeast(0f)
            if (square in lean) score += 0.5 * extra.coerceAtMost(0.4f) else outside += extra
        }
        if (outside > MOST_UNEXPLAINED) return null
        // Squares compared per changed square, so that castling does not win just by being bigger.
        return Choice(moves, (score - outside) * 2 / maxOf(2, core.size), outside)
    }

    /** Returns the moves and whether another choice scored almost as well. */
    private fun explain(diff: FloatArray): Pair<List<Move>, Boolean>? {
        fun usual(m: Move) = m.promotion == null || m.promotion == 'Q'
        var choices = position.legalMoves().filter(::usual).mapNotNull { m ->
            rate(diff, position.board, position.play(m).board, listOf(m))
        }.sortedByDescending { it.score }

        // No single move explains it all: maybe two were played before we could look.
        val single = choices.firstOrNull()
        if (single == null || single.score < GOOD_ENOUGH || single.unexplained > SUSPICIOUS) {
            val pairs = ArrayList<Choice>()
            for (a in position.legalMoves().filter(::usual)) {
                val middle = position.play(a)
                for (b in middle.legalMoves().filter(::usual)) {
                    val end = middle.play(b).board
                    if ((0..63).count { position.board[it] != end[it] } < 3) continue
                    rate(diff, position.board, end, listOf(a, b))?.let { pairs.add(it) }
                }
            }
            val best = pairs.maxByOrNull { it.score }
            // Two moves can explain almost anything, so they have to do clearly better.
            if (best != null && best.score > maxOf(GOOD_ENOUGH, (choices.firstOrNull()?.score ?: 0.0) + 0.15)) {
                choices = pairs.sortedByDescending { it.score }
            }
        }
        val best = choices.firstOrNull() ?: return null
        if (best.score < GOOD_ENOUGH) return null
        return best.moves to (choices.size > 1 && best.score - choices[1].score < 0.1)
    }
}
