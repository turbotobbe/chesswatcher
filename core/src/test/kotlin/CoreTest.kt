import chesswatcher.core.Gray
import chesswatcher.core.GridSnap
import chesswatcher.core.Squares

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
}
