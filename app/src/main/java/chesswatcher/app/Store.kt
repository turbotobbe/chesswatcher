package chesswatcher.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import chesswatcher.core.Game
import chesswatcher.core.Move
import chesswatcher.core.Side
import chesswatcher.core.squareName
import java.io.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Saved(val game: Game, val side: Side, val corners: List<PointF>, val last: Reading?, val before: Reading?)

/** Keeps the game on the phone, so that it survives the app being closed. */
class Store(private val context: Context) {
    private val folder = File(context.filesDir, "game").apply { mkdirs() }
    private val state = File(folder, "state.txt")
    private val photos = File(folder, "photos").apply { mkdirs() }

    fun clear() {
        state.delete()
        File(folder, "last.bin").delete()
        File(folder, "before.bin").delete()
        photos.listFiles()?.forEach { it.delete() }
    }

    private fun text(move: Move) = squareName(move.from) + squareName(move.to) + (move.promotion ?: "")

    private fun move(text: String): Move {
        fun square(i: Int) = (text[i + 1] - '1') * 8 + (text[i] - 'a')
        return Move(square(0), square(2), text.getOrNull(4))
    }

    fun save(game: Game, side: Side, corners: List<PointF>, last: Reading?, before: Reading?) {
        write("last.bin", last)
        write("before.bin", before)
        val points = corners.joinToString(" ") { "${it.x} ${it.y}" }
        state.writeText("${side.name}\n${game.moves.joinToString(" ", transform = ::text)}\n$points\n")
    }

    fun side(): Side? = if (state.exists()) Side.valueOf(state.readLines()[0]) else null

    fun load(): Saved? = try {
        val lines = state.readLines()
        val moves = lines[1].split(" ").filter { it.isNotEmpty() }.map(::move)
        val n = lines[2].split(" ").filter { it.isNotEmpty() }.map { it.toFloat() }
        val last = read("last.bin")
        if (last == null) null
        else Saved(Game(moves), Side.valueOf(lines[0]), n.chunked(2).map { PointF(it[0], it[1]) }, last, read("before.bin"))
    } catch (e: Exception) {
        null
    }

    private fun write(name: String, reading: Reading?) {
        val file = File(folder, name)
        if (reading == null) {
            file.delete()
            return
        }
        ObjectOutputStream(file.outputStream().buffered()).use {
            it.writeObject(reading.flat)
            it.writeObject(reading.occupied)
        }
    }

    private fun read(name: String): Reading? = File(folder, name).takeIf { it.exists() }?.let { file ->
        ObjectInputStream(file.inputStream().buffered()).use { Reading(it.readObject() as IntArray, it.readObject() as FloatArray) }
    }

    private fun pictures() = photos.listFiles { f -> f.name.endsWith(".jpg") }?.sorted().orEmpty()

    /** Keeps an accepted picture, with what the app made of it. */
    fun picture(photo: Bitmap, corners: List<PointF>, game: Game) {
        val name = "%03d".format(Locale.ROOT, pictures().size)
        File(photos, "$name.jpg").outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val points = corners.joinToString(",") { "[%.1f,%.1f]".format(Locale.ROOT, it.x, it.y) }
        File(photos, "$name.json").writeText("""{"corners":[$points],"moves":"${game.moves.joinToString(" ", transform = ::text)}"}""" + "\n")
    }

    /** Records the moves as they are after a correction. */
    fun note(game: Game) {
        val count = pictures().size
        if (count == 0) return
        File(photos, "%03d-corrected.txt".format(Locale.ROOT, count - 1)).writeText(game.moves.joinToString(" ", transform = ::text) + "\n")
    }

    fun lastPicture(): Bitmap? = pictures().lastOrNull()?.let { BitmapFactory.decodeFile(it.path) }

    /** Puts the pictures and [pgn] in one zip file in Downloads. Returns where it is, and its name. */
    fun export(pgn: String): Pair<Uri, String> {
        val files = photos.listFiles()?.sorted().orEmpty()
        check(files.isNotEmpty()) { "no photos yet" }
        val name = "chess-game-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())}.zip"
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
                zip.putNextEntry(ZipEntry("game.pgn"))
                zip.write(pgn.toByteArray())
                zip.closeEntry()
            }
        }
        return uri to name
    }
}
