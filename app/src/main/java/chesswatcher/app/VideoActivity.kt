package chesswatcher.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams
import android.view.WindowManager
import android.widget.*
import chesswatcher.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

private const val PICK_VIDEO = 1
private const val SAVE_PGN = 2
private const val STEP_MS = 700L

class VideoActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var corners: CornerView
    private lateinit var seek: SeekBar
    private lateinit var sensitivity: SeekBar
    private lateinit var analyse: Button
    private lateinit var moveList: ListView
    private lateinit var white: EditText
    private lateinit var black: EditText
    private lateinit var result: Spinner

    private var video: Uri? = null
    private var startMs = 0L
    private var frames = listOf<Pair<Long, BoardFrame>>()
    private var moves = listOf<Detected>()
    private val fixed = HashMap<Int, Move>()
    @Volatile private var job = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        fun <T : View> T.addTo(height: Int = LayoutParams.WRAP_CONTENT, weight: Float = 0f): T {
            root.addView(this, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, height, weight))
            return this
        }
        buttonRow(
            actionButton("Back to live", R.drawable.ic_live, "#00897B") { finish() },
            actionButton("1. Choose video", R.drawable.ic_video, "#8E24AA") { pickVideo() },
        ).addTo()
        status = TextView(this).addTo()
        status.text = "Pick a recording of a game."
        corners = CornerView(this) { updateCornerHint() }.addTo(0, 3f)
        seek = SeekBar(this).addTo()
        seek.setOnSeekBarChangeListener(onRelease { showFrame(seek.progress * 1000L) })
        analyse = actionButton("2. Find the moves", R.drawable.ic_play, "#2E7D32") { analyseVideo() }
        buttonRow(
            actionButton("Clear corners", R.drawable.ic_corners, "#F57C00") { corners.reset() },
            analyse,
        ).addTo()
        analyse.isEnabled = false
        analyse.alpha = 0.4f
        TextView(this).apply { text = "Sensitivity (left: fewer moves, right: more)" }.addTo()
        sensitivity = SeekBar(this).apply { max = 20; progress = 10 }.addTo()
        sensitivity.setOnSeekBarChangeListener(onRelease { if (frames.isNotEmpty()) track() })
        moveList = ListView(this).addTo(0, 2f)
        moveList.setOnItemClickListener { _, _, i, _ -> correct(i) }
        white = EditText(this).apply { hint = "White player" }.addTo()
        black = EditText(this).apply { hint = "Black player" }.addTo()
        result = Spinner(this).addTo()
        result.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, listOf("*", "1-0", "0-1", "1/2-1/2"))
        buttonRow(
            actionButton("3. Save PGN", R.drawable.ic_save, "#1565C0") { savePgn() },
            actionButton("Share PGN", R.drawable.ic_save, "#455A64") { sharePgn() },
        ).addTo()
        setContentView(root)
    }

    private fun onRelease(action: () -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {}
        override fun onStartTrackingTouch(s: SeekBar) {}
        override fun onStopTrackingTouch(s: SeekBar) = action()
    }

    private fun pickVideo() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*")
        startActivityForResult(intent, PICK_VIDEO)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        if (requestCode == PICK_VIDEO) {
            job++
            video = uri
            frames = emptyList(); moves = emptyList(); fixed.clear()
            moveList.adapter = null
            corners.reset()
            seek.progress = 0
            showFrame(0)
        } else if (requestCode == SAVE_PGN) {
            try {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(pgn().toByteArray()) }
                toast("Saved")
            } catch (e: Exception) {
                toast("Could not save: ${e.message}")
            }
        }
    }

    private fun showFrame(timeMs: Long) {
        val uri = video ?: return
        startMs = timeMs
        thread {
            try {
                VideoReader(this, uri).use { reader ->
                    val bitmap = reader.frame(timeMs)
                    runOnUiThread {
                        seek.max = (reader.durationMs / 1000).toInt()
                        corners.bitmap = bitmap
                        updateCornerHint()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Could not read the video: ${e.message}" }
            }
        }
    }

    private fun updateCornerHint() {
        val next = listOf("a1", "h1", "h8", "a8").getOrNull(corners.corners.size)
        analyse.isEnabled = next == null
        analyse.alpha = if (next == null) 1f else 0.4f
        status.text = if (next == null) "Corners set. The slider must show the starting position."
        else "Drag the slider to the starting position, then tap the outer corner of $next."
    }

    private fun analyseVideo() {
        val uri = video ?: return
        val points = corners.corners.toList()
        val from = startMs
        val id = ++job
        analyse.isEnabled = false
        fixed.clear()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            val found = ArrayList<Pair<Long, BoardFrame>>()
            var error: String? = null
            try {
                VideoReader(this, uri).use { reader ->
                    var t = from
                    while (t < reader.durationMs && job == id) {
                        reader.frame(t)?.let { found.add(t to VideoReader.toBoard(it, points)); it.recycle() }
                        val percent = (t - from) * 100 / (reader.durationMs - from).coerceAtLeast(1)
                        if (found.size % 5 == 0) runOnUiThread { if (job == id) status.text = "Reading video: $percent %" }
                        t += STEP_MS
                    }
                }
            } catch (e: Exception) {
                error = e.message
            }
            runOnUiThread {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                if (job != id) return@runOnUiThread
                analyse.isEnabled = true
                frames = found
                track()
                if (error != null) status.text = "Stopped early: $error"
            }
        }
    }

    /** Runs move detection on the frames already read, so changes apply in seconds. */
    private fun track() {
        val tracker = Tracker(fixed, changeThreshold = 0.32f - sensitivity.progress * 0.01f)
        for ((time, frame) in frames) tracker.add(frame, time)
        moves = tracker.moves.toList()
        val sans = Pgn.sanList(moves.map { it.move })
        val rows = moves.mapIndexed { i, d ->
            val number = "${i / 2 + 1}${if (i % 2 == 0) "." else "..."}"
            val time = String.format(Locale.US, "%d:%02d", d.timeMs / 60000, d.timeMs / 1000 % 60)
            "$number ${sans[i]}   ($time)${if (d.uncertain) "   check this" else ""}"
        }
        moveList.adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        status.text = "${moves.size} moves found. Tap a wrong move to fix it."
    }

    private fun correct(ply: Int) {
        var position = Position.start()
        for (d in moves.take(ply)) position = position.play(d.move)
        val legal = position.legalMoves().sortedBy { position.san(it) }
        val labels = legal.map { position.san(it) }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Which move was played?").setItems(labels) { _, i ->
            fixed.keys.removeAll { it > ply }
            fixed[ply] = legal[i]
            track()
        }.show()
    }

    private fun today() = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())

    private fun pgn() = Pgn.write(
        moves.map { it.move }, white.text.toString(), black.text.toString(), today(), result.selectedItem as String,
    )

    private fun savePgn() {
        if (moves.isEmpty()) return toast("No moves yet")
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/x-chess-pgn")
            .putExtra(Intent.EXTRA_TITLE, "game-${today()}.pgn")
        startActivityForResult(intent, SAVE_PGN)
    }

    private fun sharePgn() {
        if (moves.isEmpty()) return toast("No moves yet")
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pgn())
        startActivity(Intent.createChooser(intent, "Share PGN"))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
