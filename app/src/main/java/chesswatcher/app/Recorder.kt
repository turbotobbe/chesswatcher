package chesswatcher.app

import android.graphics.Bitmap
import chesswatcher.core.BoardFrame
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MOST_PICTURES = 4000

/**
 * Keeps what the app saw during the latest game: the straightened board as small pictures
 * (only when something changed) and what was read. Use from one thread.
 */
class Recorder(private val folder: File) {
    private var last: BoardFrame? = null
    private var lastTime = 0L
    private var count = 0

    fun start(header: String) {
        folder.deleteRecursively()
        folder.mkdirs()
        last = null
        count = 0
        note(header)
    }

    fun frame(flat: Bitmap, board: BoardFrame, timeMs: Long) {
        val previous = last
        val changed = previous == null || board.difference(previous).any { it > 0.1f }
        if (count >= MOST_PICTURES || (!changed && timeMs - lastTime < 3000)) return
        folder.mkdirs()
        File(folder, "%08d.jpg".format(timeMs)).outputStream().use { flat.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        last = board
        lastTime = timeMs
        count++
    }

    fun note(line: String) {
        folder.mkdirs()
        File(folder, "moves.txt").appendText(line + "\n")
    }

    fun zipTo(out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            for (file in folder.listFiles().orEmpty().sortedBy { it.name }) {
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}
