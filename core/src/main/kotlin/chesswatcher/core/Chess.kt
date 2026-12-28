package chesswatcher.core

import kotlin.math.abs

/** Squares are 0..63: a1 = 0, h1 = 7, a8 = 56. White pieces are uppercase, '.' is empty. */
data class Move(val from: Int, val to: Int, val promotion: Char? = null)

fun squareName(s: Int) = "${'a' + s % 8}${s / 8 + 1}"

class Position(
    val board: CharArray,
    val whiteToMove: Boolean,
    private val castling: String,
    private val enPassant: Int,
) {
    companion object {
        fun start() = fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -")

        fun fromFen(fen: String): Position {
            val p = fen.split(" ")
            val b = CharArray(64) { '.' }
            p[0].split("/").forEachIndexed { row, line ->
                var file = 0
                for (c in line) {
                    if (c.isDigit()) file += c - '0' else b[(7 - row) * 8 + file++] = c
                }
            }
            val ep = if (p[3] == "-") -1 else (p[3][1] - '1') * 8 + (p[3][0] - 'a')
            return Position(b, p[1] == "w", p[2], ep)
        }
    }

    private fun own(c: Char, white: Boolean) = c != '.' && c.isUpperCase() == white

    private fun at(s: Int, df: Int, dr: Int): Int {
        val f = s % 8 + df
        val r = s / 8 + dr
        return if (f in 0..7 && r in 0..7) r * 8 + f else -1
    }

    private val knight = listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2)
    private val straight = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val diagonal = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)

    fun attacked(s: Int, byWhite: Boolean): Boolean {
        fun piece(t: Int, type: Char) = t >= 0 && board[t] == (if (byWhite) type else type.lowercaseChar())
        val back = if (byWhite) -1 else 1
        if (piece(at(s, -1, back), 'P') || piece(at(s, 1, back), 'P')) return true
        if (knight.any { piece(at(s, it.first, it.second), 'N') }) return true
        if ((straight + diagonal).any { piece(at(s, it.first, it.second), 'K') }) return true
        fun ray(dirs: List<Pair<Int, Int>>, type: Char) = dirs.any { (df, dr) ->
            var t = at(s, df, dr)
            while (t >= 0 && board[t] == '.') t = at(t, df, dr)
            piece(t, type) || piece(t, 'Q')
        }
        return ray(straight, 'R') || ray(diagonal, 'B')
    }

    fun inCheck(white: Boolean = whiteToMove): Boolean {
        val k = board.indexOf(if (white) 'K' else 'k')
        return k >= 0 && attacked(k, !white)
    }

    private fun pseudoMoves(): List<Move> {
        val out = ArrayList<Move>(48)
        val w = whiteToMove
        for (s in 0..63) {
            val c = board[s]
            if (!own(c, w)) continue
            fun step(dirs: List<Pair<Int, Int>>, slide: Boolean) {
                for ((df, dr) in dirs) {
                    var t = at(s, df, dr)
                    while (t >= 0 && !own(board[t], w)) {
                        out.add(Move(s, t))
                        if (!slide || board[t] != '.') break
                        t = at(t, df, dr)
                    }
                }
            }
            when (c.uppercaseChar()) {
                'N' -> step(knight, false)
                'B' -> step(diagonal, true)
                'R' -> step(straight, true)
                'Q' -> step(straight + diagonal, true)
                'K' -> {
                    step(straight + diagonal, false)
                    val home = if (w) 4 else 60
                    if (s == home && !attacked(home, !w)) {
                        val rook = if (w) 'R' else 'r'
                        if (castling.contains(if (w) 'K' else 'k') && board[home + 3] == rook &&
                            board[home + 1] == '.' && board[home + 2] == '.' && !attacked(home + 1, !w)
                        ) out.add(Move(s, home + 2))
                        if (castling.contains(if (w) 'Q' else 'q') && board[home - 4] == rook &&
                            board[home - 1] == '.' && board[home - 2] == '.' && board[home - 3] == '.' &&
                            !attacked(home - 1, !w)
                        ) out.add(Move(s, home - 2))
                    }
                }
                'P' -> {
                    val dir = if (w) 1 else -1
                    fun add(t: Int) {
                        if (t / 8 == 0 || t / 8 == 7) "QRBN".forEach { out.add(Move(s, t, it)) } else out.add(Move(s, t))
                    }
                    val one = at(s, 0, dir)
                    if (one >= 0 && board[one] == '.') {
                        add(one)
                        val two = at(s, 0, 2 * dir)
                        if (s / 8 == (if (w) 1 else 6) && board[two] == '.') add(two)
                    }
                    for (df in listOf(-1, 1)) {
                        val t = at(s, df, dir)
                        if (t >= 0 && (own(board[t], !w) || t == enPassant)) add(t)
                    }
                }
            }
        }
        return out
    }

    fun legalMoves(): List<Move> = pseudoMoves().filter { !play(it).inCheck(whiteToMove) }

    private fun castles(m: Move) = m.from == (if (whiteToMove) 4 else 60) && abs(m.to - m.from) == 2

    fun play(m: Move): Position {
        val b = board.copyOf()
        val piece = b[m.from]
        val type = piece.uppercaseChar()
        if (type == 'P' && m.to == enPassant) b[m.to + if (whiteToMove) -8 else 8] = '.'
        if (type == 'K' && castles(m)) {
            val rookFrom = if (m.to > m.from) m.from + 3 else m.from - 4
            val rookTo = (m.from + m.to) / 2
            b[rookTo] = b[rookFrom]
            b[rookFrom] = '.'
        }
        b[m.to] = m.promotion?.let { if (whiteToMove) it else it.lowercaseChar() } ?: piece
        b[m.from] = '.'
        var rights = castling
        for ((sq, flags) in listOf(4 to "KQ", 60 to "kq", 0 to "Q", 7 to "K", 56 to "q", 63 to "k")) {
            if (m.from == sq || m.to == sq) rights = rights.filter { it !in flags }
        }
        val ep = if (type == 'P' && abs(m.to - m.from) == 16) (m.from + m.to) / 2 else -1
        return Position(b, !whiteToMove, rights, ep)
    }

    /** Squares whose contents differ after the move: what a camera can see. */
    fun changedSquares(m: Move): List<Int> {
        val after = play(m).board
        return (0..63).filter { board[it] != after[it] }
    }

    fun san(m: Move): String {
        val type = board[m.from].uppercaseChar()
        var text: String
        if (type == 'K' && castles(m)) {
            text = if (m.to > m.from) "O-O" else "O-O-O"
        } else {
            val capture = board[m.to] != '.' || (type == 'P' && m.from % 8 != m.to % 8)
            var prefix = ""
            if (type == 'P') {
                if (capture) prefix = squareName(m.from).take(1)
            } else {
                prefix = type.toString()
                val others = legalMoves().filter { it.to == m.to && it.from != m.from && board[it.from] == board[m.from] }
                if (others.isNotEmpty()) {
                    prefix += when {
                        others.none { it.from % 8 == m.from % 8 } -> squareName(m.from).take(1)
                        others.none { it.from / 8 == m.from / 8 } -> squareName(m.from).drop(1)
                        else -> squareName(m.from)
                    }
                }
            }
            text = prefix + (if (capture) "x" else "") + squareName(m.to) + (m.promotion?.let { "=$it" } ?: "")
        }
        val next = play(m)
        if (next.inCheck()) text += if (next.legalMoves().isEmpty()) "#" else "+"
        return text
    }
}
