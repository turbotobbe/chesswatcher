import chesswatcher.core.*
import java.io.File
import javax.imageio.ImageIO

/**
 * Tries the move finder on recorded games. The list has a "game <name> <moves>" line, then one
 * line per picture: a flattened board (500 x 500) and the model's 64 probabilities.
 */
fun main(args: Array<String>) {
    var moves = listOf<Move>()
    var game = Game()
    var last: Pair<IntArray, FloatArray>? = null
    var right = 0
    var total = 0
    var side = Side.NEAR
    fun square(t: String) = (t[1] - '1') * 8 + (t[0] - 'a')
    for (line in File(args[0]).readLines()) {
        val parts = line.split(" ")
        if (parts[0] == "game") {
            moves = parts.drop(2).map { Move(square(it.take(2)), square(it.substring(2, 4))) }
            game = Game()
            last = null
            continue
        }
        val flat = ImageIO.read(File(parts[0])).getRGB(0, 0, 500, 500, null, 0, 500)
        val probs = FloatArray(64) { parts[it + 1].toFloat() }
        val previous = last
        last = flat to probs
        if (previous == null) {
            side = Look.whiteSide(flat)
            println("${parts[0]}: White $side")
            continue
        }
        val truth = moves[game.moves.size]
        val change = Look.change(previous.first, flat)
        val found = game.rank(Look.evidence(change), previous.second, probs, side)[0]
        total++
        if (found.from == truth.from && found.to == truth.to && !Look.nothingMoved(change)) right++
        else println("${parts[0]}: read ${squareName(found.from)}${squareName(found.to)}, was ${squareName(truth.from)}${squareName(truth.to)}")
        game.play(truth)
    }
    println("$right of $total moves right")
}
