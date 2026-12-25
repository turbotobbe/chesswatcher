package chesswatcher.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.*
import chesswatcher.core.pieceLetter
import java.nio.FloatBuffer
import kotlin.math.min

/** Third-party YOLO piece detector. Returns the piece seen on each square. */
class PieceModel(context: Context) : AutoCloseable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession =
        env.createSession(context.assets.open("pieces.onnx").use { it.readBytes() })
    private val inputName = session.inputNames.first()
    private val size = (session.inputInfo[inputName]!!.info as TensorInfo).shape.last().toInt().let { if (it > 0) it else 416 }
    private val labels: Map<Int, Char?> =
        Regex("""(\d+):\s*'([^']*)'""").findAll(session.metadata.customMetadata["names"] ?: "")
            .associate { it.groupValues[1].toInt() to pieceLetter(it.groupValues[2]) }

    init { require(labels.values.any { it != null }) { "model has no readable piece names" } }

    private class Found(val piece: Char, val score: Float, val x: Float, val bottom: Float, val width: Float)

    /** [toBoard] maps picture points to board units: x 0..8 from the a-file, y 0..8 from rank 8. */
    fun squares(picture: Bitmap, toBoard: Matrix): Map<Int, Char> {
        val scale = min(size / picture.width.toFloat(), size / picture.height.toFloat())
        val input = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        Canvas(input).apply {
            drawColor(Color.rgb(114, 114, 114))
            drawBitmap(picture, Matrix().apply { setScale(scale, scale) }, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        val px = IntArray(size * size)
        input.getPixels(px, 0, size, 0, 0, size, size)
        input.recycle()
        val data = FloatArray(3 * size * size)
        for (i in px.indices) {
            data[i] = Color.red(px[i]) / 255f
            data[px.size + i] = Color.green(px[i]) / 255f
            data[2 * px.size + i] = Color.blue(px[i]) / 255f
        }
        val shape = longArrayOf(1, 3, size.toLong(), size.toLong())
        val found = OnnxTensor.createTensor(env, FloatBuffer.wrap(data), shape).use { tensor ->
            session.run(mapOf(inputName to tensor)).use { out ->
                @Suppress("UNCHECKED_CAST")
                parse((out[0].value as Array<Array<FloatArray>>)[0])
            }
        }
        val best = HashMap<Int, Found>()
        for (f in found) {
            // The foot of the piece stands on the board; the top leans over other squares.
            val p = floatArrayOf(f.x / scale, (f.bottom - f.width * 0.3f) / scale)
            toBoard.mapPoints(p)
            if (p[0] < 0 || p[0] >= 8 || p[1] < 0 || p[1] >= 8) continue
            val square = (7 - p[1].toInt()) * 8 + p[0].toInt()
            if (f.score > (best[square]?.score ?: 0f)) best[square] = f
        }
        return best.mapValues { it.value.piece }
    }

    private fun parse(rows: Array<FloatArray>): List<Found> {
        val out = ArrayList<Found>()
        if (rows[0].size == 6) { // boxes already filtered: x1, y1, x2, y2, score, class
            for (r in rows) {
                val piece = labels[r[5].toInt()] ?: continue
                if (r[4] > 0.35f) out.add(Found(piece, r[4], (r[0] + r[2]) / 2, r[3], r[2] - r[0]))
            }
        } else { // raw YOLO: rows are cx, cy, w, h, then one score per class
            for (i in rows[0].indices) {
                var top = 0
                for (c in 1 until rows.size - 4) if (rows[4 + c][i] > rows[4 + top][i]) top = c
                val score = rows[4 + top][i]
                val piece = labels[top] ?: continue
                if (score > 0.35f) out.add(Found(piece, score, rows[0][i], rows[1][i] + rows[3][i] / 2, rows[2][i]))
            }
        }
        return out // overlapping boxes end up on the same square, where the best score wins
    }

    override fun close() = session.close()
}
