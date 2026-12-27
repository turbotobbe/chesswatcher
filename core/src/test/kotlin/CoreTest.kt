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
}
