import chesswatcher.core.*
import java.util.Random

fun perft(p: Position, d: Int): Long = if (d == 0) 1 else p.legalMoves().sumOf { perft(p.play(it), d - 1) }

var failures = 0
fun check(name: String, ok: Boolean) { println((if (ok) "PASS " else "FAIL ") + name); if (!ok) failures++ }

/** Fake camera: flat square colour plus a disc for a piece, with noise and light changes. */
fun render(p: Position, r: Random, hand: Boolean = false): BoardFrame {
    val light = 0.8f + r.nextFloat() * 0.4f
    val raw = FloatArray(64 * SAMPLES * SAMPLES) { i ->
        val sq = i / (SAMPLES * SAMPLES)
        val x = i % SAMPLES - 3.5f
        val y = i / SAMPLES % SAMPLES - 3.5f
        var v = if ((sq % 8 + sq / 8) % 2 == 0) 90f else 170f
        val c = p.board[sq]
        val radius = if (c.uppercaseChar() == 'P') 5f else 11f
        if (c != '.' && x * x + y * y < radius) v = if (c.isUpperCase()) 235f else 25f
        if (hand && sq % 8 in 2..5 && sq / 8 < 5) v = 130f + r.nextInt(60)
        v * light + r.nextGaussian().toFloat() * 4f
    }
    return BoardFrame.normalised(raw)
}

fun parse(sans: String): List<Move> {
    var p = Position.start()
    return sans.split(" ").map { s ->
        val m = p.legalMoves().firstOrNull { p.san(it) == s } ?: error("illegal $s")
        p = p.play(m); m
    }
}

fun film(game: List<Move>, seed: Long, skipEvery: Int = 0, fixed: Map<Int, Move> = emptyMap()): Tracker {
    val r = Random(seed)
    val t = Tracker(fixed)
    var p = Position.start()
    var time = 0L
    fun show(hand: Boolean = false) { t.add(render(p, r, hand), time); time += 700 }
    repeat(3) { show() }
    game.forEachIndexed { i, m ->
        show(hand = true)
        p = p.play(m)
        if (skipEvery == 0 || i % skipEvery != 0 || i == game.lastIndex) repeat(3) { show() }
    }
    return t
}

fun main() {
    val start = Position.start()
    check("perft start", listOf(1, 2, 3, 4).map { perft(start, it) } == listOf(20L, 400L, 8902L, 197281L))
    val kiwi = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq -")
    check("perft castling position", listOf(1, 2, 3).map { perft(kiwi, it) } == listOf(48L, 2039L, 97862L))
    val endgame = Position.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - -")
    check("perft en passant position", perft(endgame, 4) == 43238L)

    val opera = parse("e4 e5 Nf3 d6 d4 Bg4 dxe5 Bxf3 Qxf3 dxe5 Bc4 Nf6 Qb3 Qe7 Nc3 c6 Bg5 b5 Nxb5 cxb5 " +
        "Bxb5+ Nbd7 O-O-O Rd8 Rxd7 Rxd7 Rd1 Qe6 Bxd7+ Nxd7 Qb8+ Nxb8 Rd8#")
    val pgn = Pgn.write(opera, "Morphy", "Allies", result = "1-0")
    check("pgn text", pgn.contains("12. O-O-O") || pgn.replace("\n", " ").contains("O-O-O Rd8"))
    check("pgn line width", pgn.lines().all { it.length <= 79 })

    for (seed in 1L..20L) {
        val got = film(opera, seed).moves.map { it.move }
        if (got != opera) { check("tracking seed $seed: ${Pgn.sanList(got)}", false) }
    }
    check("tracked 20 filmed games", failures == 0)

    val italian = parse("e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6 d3 d6 c3 O-O")
    val skipped = film(italian, 7, skipEvery = 4).moves.map { it.move }
    check("recovers when a move is missed: ${Pgn.sanList(skipped)}", skipped == italian)

    val fix = parse("d4")[0]
    check("user correction is applied", film(parse("e4"), 3, fixed = mapOf(0 to fix)).moves.first().move == fix)
    check("model class names", listOf("white-knight", "b_pawn", "Black Queen", "k", "bishop").map { pieceLetter(it) } == listOf('N', 'p', 'q', 'k', null))
    println(Pgn.write(opera, "Morphy", "Allies", result = "1-0"))
    if (failures > 0) kotlin.system.exitProcess(1)
}
