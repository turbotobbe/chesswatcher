import chesswatcher.core.*
import java.io.File
import javax.imageio.ImageIO

fun load(f: File): BoardFrame {
    val img = ImageIO.read(f)
    val raw = FloatArray(64 * SAMPLES * SAMPLES)
    var i = 0
    for (square in 0 until 64) {
        val left = square % 8 * 32 + 4
        val top = (7 - square / 8) * 32 + 4
        for (row in 0 until 8) for (col in 0 until 8) {
            var sum = 0f
            for (y in 0 until 3) for (x in 0 until 3) {
                val c = img.getRGB(left + col * 3 + x, top + row * 3 + y)
                sum += 0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
            }
            raw[i++] = sum / 9
        }
    }
    return BoardFrame.normalised(raw)
}

val STEP = (System.getenv("STEP") ?: "240").toLong()

fun frames(dir: String): List<Pair<Long, BoardFrame>> {
    val saved = File(dir).listFiles()!!.filter { it.extension == "jpg" }.sortedBy { it.name }.map { it.nameWithoutExtension.toLong() to load(it) }
    val out = ArrayList<Pair<Long, BoardFrame>>()
    for ((i, p) in saved.withIndex()) {
        out.add(p)
        // Pictures are only stored when something changed, so repeat them over the gaps.
        val next = saved.getOrNull(i + 1)?.first ?: (p.first + 2000)
        var t = p.first + STEP
        while (t < next - 100) { out.add(t to p.second); t += STEP }
    }
    return out
}

/** Replays a saved game recording (unzipped folder) through the move reader. */
fun main(args: Array<String>) {
    val head = File(args[0], "moves.txt").readLines().first()
    val nums = Regex("\\d+").findAll(head.substringAfter("corners")).map { it.value.toDouble() }.toList()
    val cam = Camera.from(nums.take(8).toDoubleArray(), nums[8].toInt(), nums[9].toInt())
    println("camera u=%.1f v=%.1f height=%.1f".format(cam.u, cam.v, cam.height))
    val t = Tracker(camera = cam)
    for ((time, f) in frames(args[0])) {
        val before = t.moves.map { it.move }
        t.add(f, time)
        val now = t.moves.map { it.move }
        if (now != before) println("$time " + Pgn.sanList(now).drop(before.indices.firstOrNull { before[it] != now[it] } ?: before.size))
    }
    println(Pgn.sanList(t.moves.map { it.move }))
}
