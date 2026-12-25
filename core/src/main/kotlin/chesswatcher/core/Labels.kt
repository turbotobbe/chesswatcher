package chesswatcher.core

/** Turns a model's class name ("white-knight", "b_pawn", "N") into a piece letter, or null. */
fun pieceLetter(name: String): Char? {
    val n = name.trim()
    if (n.length == 1) return n[0].takeIf { it.uppercaseChar() in "PNBRQK" }
    val words = n.lowercase().split('-', '_', ' ')
    val white = when {
        "white" in words || "w" in words -> true
        "black" in words || "b" in words -> false
        else -> return null
    }
    val letter = mapOf("pawn" to 'P', "knight" to 'N', "bishop" to 'B', "rook" to 'R', "queen" to 'Q', "king" to 'K')
        .entries.firstOrNull { it.key in words }?.value ?: return null
    return if (white) letter else letter.lowercaseChar()
}
