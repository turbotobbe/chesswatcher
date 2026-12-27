import chesswatcher.core.*
import java.util.Random

fun perft(p: Position, d: Int): Long = if (d == 0) 1 else p.legalMoves().sumOf { perft(p.play(it), d - 1) }

var failures = 0
fun check(name: String, ok: Boolean) { println((if (ok) "PASS " else "FAIL ") + name); if (!ok) failures++ }

/** Fake camera: flat square colour plus a disc for a piece, with noise and light changes. */
fun render(p: Position, r: Random, hand: Boolean = false, shadow: Boolean = false): BoardFrame {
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
        val shade = if (shadow && sq % 8 < 3) 0.75f else 1f // over the a, b and c files
        v * light * shade + r.nextGaussian().toFloat() * 4f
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
    repeat(5) { show() }
    game.forEachIndexed { i, m ->
        show(hand = true)
        p = p.play(m)
        if (skipEvery == 0 || i % skipEvery != 0 || i == game.lastIndex) repeat(5) { show() }
    }
    return t
}

/** Paints a chess board whose corners a1, h1, h8, a8 are at [c], pixel by pixel. */
fun drawBoard(w: Int, h: Int, c: DoubleArray, r: Random): Gray {
    // Inverse mapping by solving the 8 equations picture -> board.
    val to = doubleArrayOf(0.0, 0.0, 8.0, 0.0, 8.0, 8.0, 0.0, 8.0)
    val m = Array(8) { DoubleArray(9) }
    for (i in 0..3) {
        val x = c[2 * i]; val y = c[2 * i + 1]; val u = to[2 * i]; val v = to[2 * i + 1]
        m[2 * i] = doubleArrayOf(x, y, 1.0, 0.0, 0.0, 0.0, -u * x, -u * y, u)
        m[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x, y, 1.0, -v * x, -v * y, v)
    }
    for (col in 0..7) {
        val pivot = (col..7).maxBy { kotlin.math.abs(m[it][col]) }
        m[col] = m[pivot].also { m[pivot] = m[col] }
        for (row in 0..7) if (row != col) {
            val f = m[row][col] / m[col][col]
            for (k in col..8) m[row][k] -= f * m[col][k]
        }
    }
    val k = DoubleArray(8) { m[it][8] / m[it][it] }
    return Gray(w, h, FloatArray(w * h) { p ->
        val x = (p % w).toDouble(); val y = (p / w).toDouble()
        val z = k[6] * x + k[7] * y + 1
        val u = (k[0] * x + k[1] * y + k[2]) / z
        val v = (k[3] * x + k[4] * y + k[5]) / z
        var shade = 130.0
        if (u >= 0 && u < 8 && v >= 0 && v < 8) {
            shade = if ((u.toInt() + v.toInt()) % 2 == 0) 90.0 else 180.0
            val du = u % 1 - 0.5; val dv = v % 1 - 0.5
            if ((v < 2 || v >= 6) && du * du + dv * dv < 0.12) shade = if (v < 2) 230.0 else 30.0
        }
        (shade + r.nextGaussian() * 5).toFloat()
    })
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
    val t = film(parse("e4 e5 Nf3"), 5)
    t.correct(2, parse("e4 e5 Nc3")[2])
    check("correct last move", Pgn.sanList(t.moves.map { it.move }) == listOf("e4", "e5", "Nc3"))
    t.correct(0, parse("d4")[0])
    check("correct early move keeps legal later ones", Pgn.sanList(t.moves.map { it.move }) == listOf("d4", "e5", "Nc3"))
    t.correct(2, null)
    check("undo", t.moves.size == 2 && t.position.whiteToMove)

    // After undo the camera's current picture is the new reference, so the next move is read.
    val line = parse("e4 e5 Nf3")
    val u = film(line.take(2), 9)
    u.correct(1, null)
    val r = Random(11)
    var p = Position.start().play(line[0])
    repeat(5) { u.add(render(p, r), 100_000L + 700 * it) }
    p = p.play(line[1])
    repeat(5) { u.add(render(p, r), 110_000L + 700 * it) }
    check("reading continues after undo", u.moves.map { it.move } == line.take(2))

    // Grid snapping on a drawn board seen at an angle, with pieces and noise.
    val truth = doubleArrayOf(150.0, 620.0, 640.0, 650.0, 540.0, 210.0, 230.0, 190.0)
    val picture = drawBoard(800, 800, truth, Random(2))
    val noise = Random(3)
    var worst = 0.0
    repeat(5) {
        val tapped = DoubleArray(8) { truth[it] + (noise.nextDouble() - 0.5) * 50 }
        val got = GridSnap.snap(picture, tapped).corners
        for (i in 0..7) worst = maxOf(worst, kotlin.math.abs(got[i] - truth[i]))
    }
    check("grid snaps to the board (worst ${"%.1f".format(worst)} px)", worst < 6)
    check("no board, low score", GridSnap.snap(Gray(800, 800, FloatArray(640000) { 100f }), truth).score < GridSnap.GOOD_SCORE)

    // Looking five times a second, with a hand passing and one square that keeps flickering.
    fun flicker(f: BoardFrame, on: Boolean) =
        if (!on) f else BoardFrame(f.values.copyOf().also { for (i in 0 until 64) it[39 * 64 + i] += 1.5f })
    val fast = Tracker()
    val noise2 = Random(21)
    var pos = Position.start()
    var clock = 0L
    var n = 0
    fun look(hand: Boolean = false) { fast.add(flicker(render(pos, noise2, hand), n++ % 2 == 0), clock); clock += 200 }
    repeat(6) { look() }
    for (m in opera.take(12)) {
        repeat(3) { look(hand = true) }
        pos = pos.play(m)
        repeat(6) { look() }
    }
    check("fast looking with a flickering square: ${Pgn.sanList(fast.moves.map { it.move })}", fast.moves.map { it.move } == opera.take(12))

    // A camera 12 squares up and tilted: recover where it is from the four corners it would see.
    val eye = doubleArrayOf(12.0, 4.0, 10.0)
    fun unit(a: DoubleArray) = kotlin.math.sqrt(a.sumOf { it * it }).let { n -> DoubleArray(3) { a[it] / n } }
    fun cross(a: DoubleArray, b: DoubleArray) =
        doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    val ahead = unit(doubleArrayOf(4.0 - eye[0], 4.0 - eye[1], -eye[2]))
    val right = unit(cross(ahead, doubleArrayOf(0.0, 0.0, 1.0)))
    val down = cross(ahead, right)
    val seen = listOf(0.0 to 0.0, 8.0 to 0.0, 8.0 to 8.0, 0.0 to 8.0).flatMap { (u, v) ->
        val d = doubleArrayOf(u - eye[0], v - eye[1], -eye[2])
        fun dot(a: DoubleArray) = (0..2).sumOf { a[it] * d[it] }
        listOf(1000 + 1600 * dot(right) / dot(ahead), 600 + 1600 * dot(down) / dot(ahead))
    }.toDoubleArray()
    val camera = Camera.from(seen, 2000, 1200)
    check("camera position %.1f %.1f %.1f".format(camera.u, camera.v, camera.height),
        maxOf(kotlin.math.abs(camera.u - 12), kotlin.math.abs(camera.v - 4), kotlin.math.abs(camera.height - 10)) < 0.1)
    // Seen from the h side, a king on e4 (square 28) covers d4 as well, and a pawn hardly anything more.
    check("tall pieces lean away from the camera", 27 in camera.covers(28, 1.8) && 29 !in camera.covers(28, 1.8))

    val shaded = Tracker()
    val noise4 = Random(31)
    for (i in 0 until 40) shaded.add(render(Position.start(), noise4, shadow = i in 8..30), i * 240L)
    check("a shadow is not a move: ${Pgn.sanList(shaded.moves.map { it.move })}", shaded.moves.isEmpty())

    // Castling, seen all at once and seen rook first.
    val castle = parse("e4 e5 Nf3 Nc6 Bc4 Bc5 O-O Nf6")
    for (rookFirst in listOf(false, true)) {
        val t = Tracker()
        val noise5 = Random(41)
        var p = Position.start()
        var time = 0L
        fun hold(board: Position) = repeat(6) { t.add(render(board, noise5), time); time += 240 }
        hold(p)
        for (m in castle) {
            if (rookFirst && p.san(m) == "O-O") hold(p.play(Move(7, 5)).let { Position(it.board, true, "KQkq", -1) })
            p = p.play(m)
            hold(p)
        }
        val read = Pgn.sanList(t.moves.map { it.move })
        check("castling${if (rookFirst) ", rook first" else ""}: $read", t.moves.map { it.move } == castle)
    }

    println(Pgn.write(opera, "Morphy", "Allies", result = "1-0"))
    if (failures > 0) kotlin.system.exitProcess(1)
}
