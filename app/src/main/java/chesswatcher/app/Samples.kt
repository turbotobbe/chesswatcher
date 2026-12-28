package chesswatcher.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Photos kept for testing the model, each with the corners and the right answer. */
class Samples(private val context: Context) {
    private val waiting = File(context.filesDir, "samples").apply { mkdirs() }
    private val sent = File(context.filesDir, "sent").apply { mkdirs() }

    fun count() = waiting.listFiles { f -> f.name.endsWith(".json") }?.size ?: 0

    private fun now() = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date())

    /**
     * [read] is what the model said and [truth] the corrected answer, both row by row from the
     * far left square. [corners] are in pixels of [photo].
     */
    fun save(photo: Bitmap, corners: List<PointF>, read: BooleanArray, truth: BooleanArray) {
        val name = now()
        File(waiting, "$name.jpg").outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        fun rows(squares: BooleanArray) = squares.joinToString("") { if (it) "x" else "." }.chunked(8).joinToString("/")
        val points = corners.joinToString(",") { "[%.1f,%.1f]".format(Locale.ROOT, it.x, it.y) }
        File(waiting, "$name.json").writeText(
            """{"corners":[$points],"read":"${rows(read)}","truth":"${rows(truth)}"}""" + "\n")
    }

    /** Puts the waiting samples in one zip file in Downloads. Returns where it is, and its name. */
    fun export(): Pair<Uri, String> {
        val files = waiting.listFiles()?.sorted().orEmpty()
        check(files.isNotEmpty()) { "nothing to send" }
        val name = "chess-samples-${now()}.zip"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = checkNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) {
            "cannot create a file in Downloads"
        }
        checkNotNull(context.contentResolver.openOutputStream(uri)).use { out ->
            ZipOutputStream(out).use { zip ->
                for (file in files) {
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        // Kept on the phone, but not sent a second time.
        for (file in files) file.renameTo(File(sent, file.name))
        return uri to name
    }
}
