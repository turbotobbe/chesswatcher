package chesswatcher.core

object Pgn {
    fun sanList(moves: List<Move>): List<String> {
        var p = Position.start()
        return moves.map { m -> p.san(m).also { p = p.play(m) } }
    }

    fun write(
        moves: List<Move>,
        white: String = "?",
        black: String = "?",
        date: String = "????.??.??",
        result: String = "*",
    ): String {
        fun clean(s: String) = s.replace("\\", "").replace("\"", "'").ifBlank { "?" }
        val tags = listOf(
            "Event" to "Casual game", "Site" to "?", "Date" to date, "Round" to "-",
            "White" to clean(white), "Black" to clean(black), "Result" to result,
        ).joinToString("") { "[${it.first} \"${it.second}\"]\n" }
        val tokens = sanList(moves).mapIndexed { i, s -> if (i % 2 == 0) "${i / 2 + 1}. $s" else s } + result
        val body = StringBuilder()
        var width = 0
        for (t in tokens) {
            if (width > 0 && width + t.length + 1 > 79) {
                body.append('\n'); width = 0
            } else if (width > 0) {
                body.append(' '); width++
            }
            body.append(t); width += t.length
        }
        return "$tags\n$body\n"
    }
}
