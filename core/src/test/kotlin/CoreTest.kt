import chesswatcher.core.*

fun check(name: String, ok: Boolean) {
    println((if (ok) "PASS " else "FAIL ") + name)
    if (!ok) kotlin.system.exitProcess(1)
}

fun main() {
    val tapped = doubleArrayOf(90.0, 80.0, 500.0, 390.0, 100.0, 400.0, 480.0, 70.0)
    check("corners in any order", Squares.order(tapped).contentEquals(
        doubleArrayOf(100.0, 400.0, 500.0, 390.0, 480.0, 70.0, 90.0, 80.0)))

    // A top-down board of 50 pixel squares flattens onto itself.
    val size = 500
    val picture = IntArray(size * size) { if ((it % size / 50 + it / size / 50) % 2 == 0) 0xC8C8C8 else 0x323232 }
    val corners = doubleArrayOf(50.0, 450.0, 450.0, 450.0, 450.0, 50.0, 50.0, 50.0)
    check("flattening keeps a flat board", Squares.flatten(picture, size, size, corners).contentEquals(picture))
    check("input size", Squares.cut(picture, size, size, corners).size == 64 * 3 * 100 * 100)

    // Snapping finds the board whichever colour the first corner is.
    for (dark in 0..1) {
        val board = Gray(640, 640, FloatArray(640 * 640) {
            val x = it % 640 - 120
            val y = it / 640 - 120
            if (x in 0 until 400 && y in 0 until 400) { if ((x / 50 + y / 50) % 2 == dark) 60f else 200f } else 130f
        })
        val true4 = doubleArrayOf(120.0, 520.0, 520.0, 520.0, 520.0, 120.0, 120.0, 120.0)
        val rough = DoubleArray(8) { true4[it] + doubleArrayOf(14.0, -11.0, -13.0, 9.0, 12.0, 15.0, -10.0, -14.0)[it] }
        val found = GridSnap.snapAnySide(board, rough)
        check("snap, colouring $dark", found.score > GridSnap.GOOD_SCORE &&
            (0..7).all { Math.abs(found.corners[it] - true4[it]) < 7 })
    }

    fun sq(name: String) = (name[1] - '1') * 8 + (name[0] - 'a')
    fun move(text: String) = Move(sq(text.take(2)), sq(text.drop(2)))
    check("each side maps all squares", Side.values().all { side -> (0..63).map { viewIndex(it, side) }.toSet().size == 64 })
    check("a1 from the four sides", Side.values().map { viewIndex(0, it) } == listOf(56, 0, 7, 63))

    // A move is found from the changed squares alone, even when the model sees nothing.
    val game = Game(listOf(move("e2e4"), move("d7d5")))
    val blind = FloatArray(64)
    fun changed(side: Side, vararg names: String) = Look.evidence(DoubleArray(64) { v ->
        if (names.any { viewIndex(sq(it), side) == v }) 0.3 else 0.005
    })
    for (side in Side.values()) {
        check("capture seen with White $side", game.rank(changed(side, "e4", "d5"), blind, blind, side)[0] == move("e4d5"))
    }
    val castle = Game("e2e4 e7e5 g1f3 b8c6 f1c4 f8c5".split(" ").map { move(it) })
    check("castling", castle.rank(changed(Side.LEFT, "e1", "g1", "h1", "f1"), blind, blind, Side.LEFT)[0] == move("e1g1"))

    // Correcting the board changes the last move.
    val wrong = Game(listOf(move("e2e4"), move("d7d5"), move("e4e5")))
    val right = Game.discs(Game(listOf(move("e2e4"), move("d7d5"), move("e4d5"))).position)
    check("correction", wrong.correct(right, DoubleArray(64), blind, blind, Side.NEAR) && wrong.moves.last() == move("e4d5"))
    val back = Game(listOf(move("e2e4")))
    check("correction takes back", back.correct(Game.discs(Position.start()), DoubleArray(64), blind, blind, Side.NEAR) && back.moves.isEmpty())
    val missed = Game(listOf(move("e2e4")))
    val two = Game.discs(Game(listOf(move("e2e4"), move("e7e5"))).position)
    check("correction with a missed press", missed.correct(two, DoubleArray(64), blind, blind, Side.NEAR) && missed.moves.size == 2)
    val jump = Position.fromFen("7k/8/8/8/8/8/8/1K6 w - -")
    check("an impossible king jump is not castling", jump.san(Move(1, 3)) == "Kd1" && jump.play(Move(1, 3)).board[3] == 'K')
    val still = DoubleArray(64) { 0.004 + it % 3 * 0.002 }
    check("nothing moved", Look.nothingMoved(still))
}
