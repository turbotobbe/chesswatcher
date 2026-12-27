package chesswatcher.core

import kotlin.math.abs
import kotlin.math.sqrt

const val SAMPLES = 8 // samples per square side

/**
 * One video frame reduced to 64 squares of SAMPLES x SAMPLES brightness values, brightness-normalised.
 * [mean] and [spread] are what was taken out, so that real brightness can be got back.
 */
class BoardFrame(val values: FloatArray, private val mean: Float = 0f, private val spread: Float = 1f) {
    init { require(values.size == 64 * SAMPLES * SAMPLES) }

    fun difference(other: BoardFrame): FloatArray = FloatArray(64) { sq ->
        val n = SAMPLES * SAMPLES
        var sum = 0f
        for (i in sq * n until (sq + 1) * n) sum += abs(values[i] - other.values[i])
        sum / n
    }

    /**
     * Like [difference], but a square that only got evenly darker or lighter, as under the shadow
     * of an arm, counts as hardly changed.
     */
    fun changeSince(other: BoardFrame): FloatArray {
        val plain = difference(other)
        val n = SAMPLES * SAMPLES
        return FloatArray(64) { sq ->
            var now = 0f
            var before = 0f
            for (i in sq * n until (sq + 1) * n) {
                now += values[i] * spread + mean
                before += other.values[i] * other.spread + other.mean
            }
            val gain = now / before.coerceAtLeast(1f)
            if (gain < DARKEST_SHADOW || gain > 1 / DARKEST_SHADOW) return@FloatArray plain[sq]
            var sum = 0f
            for (i in sq * n until (sq + 1) * n) {
                sum += abs(values[i] * spread + mean - gain * (other.values[i] * other.spread + other.mean))
            }
            minOf(plain[sq], sum / n / spread)
        }
    }

    companion object {
        fun normalised(raw: FloatArray): BoardFrame {
            val mean = raw.average().toFloat()
            var v = 0f
            for (x in raw) v += (x - mean) * (x - mean)
            val sd = sqrt(v / raw.size).coerceAtLeast(1f)
            return BoardFrame(FloatArray(raw.size) { (raw[it] - mean) / sd }, mean, sd)
        }
    }
}

private const val STILL_MS = 400L
private const val HOLD_MS = 600L
private const val HOLD_TWO_MS = 1300L // two moves at once explain almost anything, so be surer
private const val DARKEST_SHADOW = 0.7f
private const val GOOD_ENOUGH = 0.2
private const val MOST_UNEXPLAINED = 1.2
private const val FAINT = 0.75f
        const val SUSPICIOUS = 0.2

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
    private var pending: Pair<List<Move>, Long>? = null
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
        if (moving.size > 2) { pending = null; return }
        val ref = reference
        if (ref == null) { reference = frame; return }

        val diff = frame.changeSince(ref)
        val changed = (0..63).filter { diff[it] > changeThreshold && it !in moving }.toSet()
        // A square that is still moving may be flicker, but not if a change is on it too.
        if (moving.any { diff[it] > changeThreshold } && changed.size < 2) return
        if (changed.isEmpty()) { if (moving.isEmpty()) reference = frame; return } // follow slow light changes
        if (changed.size < 2 || changed.size > 20) return

        for (square in moving) diff[square] = 0f // flicker elsewhere is no evidence
        val found = explain(diff)
        if (found == null) { pending = null; return }
        // A shadow or a hand on its way can look like a move for a moment, so wait and see.
        val waiting = pending
        if (waiting == null || waiting.first != found.moves) { pending = found.moves to timeMs; return }
        val needed = if (found.moves.size > 1) HOLD_TWO_MS else HOLD_MS
        if (timeMs - waiting.second < needed) return
        pending = null
        if (found.amends) {
            moves.removeAt(moves.lastIndex)
            position = Position.start()
            for (d in moves) position = position.play(d.move)
        }
        for ((i, move) in found.moves.withIndex()) {
            val ply = moves.size
            val chosen = fixed[ply]?.takeIf { it in position.legalMoves() } ?: move
            val doubt = fixed[ply] == null && (found.uncertain || chosen.promotion != null || i > 0)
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
            pending = null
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

    /** What the picture says was played. With [amends], the move takes the place of the last one. */
    private data class Reading(val moves: List<Move>, val uncertain: Boolean, val amends: Boolean)

    /** A move, or two, with how well it explains the picture. */
    private class Choice(val moves: List<Move>, val score: Double, val unexplained: Double, val amends: Boolean = false)

    private fun isCastle(p: Position, m: Move) =
        p.board[m.from].uppercaseChar() == 'K' && (m.to - m.from == 2 || m.from - m.to == 2)

    /**
     * Castling is often played rook first, and the rook's part looks like a move of its own.
     * If the last move was such a rook move, this is the castle it may have been the start of.
     */
    private fun halfCastle(): Pair<Move, Position>? {
        val last = moves.lastOrNull()?.move ?: return null
        var before = Position.start()
        for (d in moves.dropLast(1)) before = before.play(d.move)
        val castle = before.legalMoves().firstOrNull { m ->
            val kingSide = m.to > m.from
            isCastle(before, m) &&
                last.from == (if (kingSide) m.to + 1 else m.to - 2) && last.to == (if (kingSide) m.to - 1 else m.to + 1)
        } ?: return null
        return castle to before.play(castle)
    }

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
        var faint = 0
        for (square in core) {
            val seenOn = covers(square, before[square]) + covers(square, after[square])
            lean.addAll(seenOn)
            val evidence = diff[square] - changeThreshold
            score += 2 * evidence.coerceIn(-0.2f, 0.4f)
            // Neither the square nor anything its piece leans over changed.
            if (seenOn.none { diff[it] > changeThreshold } && evidence <= 0) {
                // Some pieces hardly stand out from their square: just short of the threshold.
                if (diff[square] > FAINT * changeThreshold) faint++ else silent++
            }
        }
        val allowed = if (core.size > 2) 1 else 0
        if (silent > allowed) return null
        var outside = 0.0
        for (square in 0..63) {
            if (square in core) continue
            val extra = (diff[square] - changeThreshold).coerceAtLeast(0f)
            if (square in lean) score += 0.5 * extra.coerceAtMost(0.4f) else outside += extra
        }
        if (outside > MOST_UNEXPLAINED) return null
        // A faint square is only believed when the move explains everything else,
        // and the biggest change in the picture is on one of its own squares.
        if (silent + faint > allowed && (outside > SUSPICIOUS || core.maxOf { diff[it] } < diff.max())) return null
        // Squares compared per changed square, so that castling does not win just by being bigger.
        return Choice(moves, (score - outside) * 2 / maxOf(2, core.size), outside)
    }

    /** Returns the moves and whether another choice scored almost as well. */
    private fun explain(diff: FloatArray): Reading? {
        fun usual(m: Move) = m.promotion == null || m.promotion == 'Q'
        var choices = position.legalMoves().filter(::usual).mapNotNull { m ->
            rate(diff, position.board, position.play(m).board, listOf(m))
        }
        // Or the king now follows the rook: then the last move was really castling.
        val amendment = halfCastle()?.let { (castle, after) ->
            rate(diff, position.board, after.board, listOf(castle))?.let { Choice(it.moves, it.score, it.unexplained, true) }
        }
        choices = (choices + listOfNotNull(amendment)).sortedByDescending { it.score }
        // Seen all at once, castling covers more squares and can score below a move of its rook.
        // If the king's new square and both rook squares changed, no other single move does that.
        choices.firstOrNull { c ->
            val m = c.moves[0]
            if (c.amends || !isCastle(position, m)) return@firstOrNull false
            val kingSide = m.to > m.from
            val rookFrom = if (kingSide) m.to + 1 else m.to - 2
            val rookTo = if (kingSide) m.to - 1 else m.to + 1
            val leans = m.to in covers(rookTo, position.board[rookFrom])
            listOf(m.to, rookFrom, rookTo).all { diff[it] > changeThreshold } &&
                (!leans || diff[m.from] > changeThreshold)
        }?.let { castle -> choices = listOf(castle) }

        // No single move explains it all: maybe two were played before we could look.
        val single = choices.firstOrNull()
        val castled = single != null && single.moves.size == 1 && isCastle(position, single.moves[0])
        if (single == null || single.score < GOOD_ENOUGH || (single.unexplained > SUSPICIOUS && !castled)) {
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
        return Reading(best.moves, choices.size > 1 && best.score - choices[1].score < 0.1, best.amends)
    }
}
