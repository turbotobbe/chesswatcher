package chesswatcher.app

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import chesswatcher.core.Squares
import java.nio.FloatBuffer
import kotlin.math.exp

/** A board seen from above, and how likely each square is to be occupied (row by row from the far left). */
class Reading(val flat: IntArray, val occupied: FloatArray)

/** chesscog's pretrained occupancy classifier. */
class Occupancy(context: Context) {
    private val environment = OrtEnvironment.getEnvironment()
    private val session = environment.createSession(
        context.assets.open("occupancy.onnx").use { it.readBytes() },
        OrtSession.SessionOptions().apply { setIntraOpNumThreads(4) }
    )

    /** [corners] are points in [photo], in any order. */
    fun read(photo: Bitmap, corners: List<PointF>): Reading {
        // chesscog works on photos 1200 pixels wide.
        val scale = 1200f / maxOf(photo.width, photo.height)
        val width = (photo.width * scale).toInt()
        val height = (photo.height * scale).toInt()
        val small = Bitmap.createScaledBitmap(photo, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        val points = DoubleArray(8) { (if (it % 2 == 0) corners[it / 2].x else corners[it / 2].y).toDouble() * scale }
        val flat = Squares.flatten(pixels, width, height, Squares.order(points))
        val input = Squares.cut(flat)
        val shape = longArrayOf(64, 3, Squares.SIDE.toLong(), Squares.SIDE.toLong())
        OnnxTensor.createTensor(environment, FloatBuffer.wrap(input), shape).use { tensor ->
            session.run(mapOf("squares" to tensor)).use { result ->
                @Suppress("UNCHECKED_CAST")
                val scores = result[0].value as Array<FloatArray> // empty, occupied
                return Reading(flat, FloatArray(64) { 1f / (1f + exp(scores[it][0] - scores[it][1])) })
            }
        }
    }
}
