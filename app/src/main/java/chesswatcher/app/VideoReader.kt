package chesswatcher.app

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import chesswatcher.core.BoardFrame
import chesswatcher.core.SAMPLES

class VideoReader(context: Context, uri: Uri) : AutoCloseable {
    private val retriever = MediaMetadataRetriever().apply { setDataSource(context, uri) }
    val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L

    fun frame(timeMs: Long): Bitmap? =
        retriever.getScaledFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 960, 960)

    override fun close() = retriever.release()

    companion object {
        private const val CELL = 32
        private const val SIZE = CELL * 8

        /** Straightens the board (a1 bottom left) and samples the middle of every square. */
        fun toBoard(source: Bitmap, corners: List<PointF>): BoardFrame {
            val flat = flatten(source, corners)
            return sample(flat).also { flat.recycle() }
        }

        /** The board seen from straight above, a1 bottom left. */
        fun flatten(source: Bitmap, corners: List<PointF>): Bitmap {
            val src = corners.flatMap { listOf(it.x, it.y) }.toFloatArray()
            val s = SIZE.toFloat()
            val dst = floatArrayOf(0f, s, s, s, s, 0f, 0f, 0f) // a1, h1, h8, a8
            val matrix = Matrix()
            matrix.setPolyToPoly(src, 0, dst, 0, 4)
            val flat = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
            Canvas(flat).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            return flat
        }

        fun sample(flat: Bitmap): BoardFrame {
            val px = IntArray(SIZE * SIZE)
            flat.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE)

            val block = 3
            val margin = (CELL - SAMPLES * block) / 2
            val raw = FloatArray(64 * SAMPLES * SAMPLES)
            var i = 0
            for (square in 0 until 64) {
                val left = square % 8 * CELL + margin
                val top = (7 - square / 8) * CELL + margin
                for (row in 0 until SAMPLES) for (col in 0 until SAMPLES) {
                    var sum = 0f
                    for (y in 0 until block) for (x in 0 until block) {
                        val c = px[(top + row * block + y) * SIZE + left + col * block + x]
                        sum += 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
                    }
                    raw[i++] = sum / (block * block)
                }
            }
            return BoardFrame.normalised(raw)
        }
    }
}
