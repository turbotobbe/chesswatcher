package chesswatcher.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PointF
import android.view.ViewGroup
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
private const val STEP_MS = 700L

class VideoActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var corners: CornerView
    private lateinit var seek: SeekBar
    private lateinit var sensitivity: SeekBar
    private lateinit var analyse: Button
    private lateinit var moveList: ListView
    private val export = Export(this)
    private lateinit var controls: LinearLayout

    private var video: Uri? = null
    private var startMs = 0L
    private var frames = listOf<Pair<Long, BoardFrame>>()
    private var camera: Camera? = null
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
        corners.onFourth = { snapGrid() }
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
        actionButton("3. Save or send", R.drawable.ic_send, "#1565C0") { sendGame() }.addTo()
        controls = root
        arrange()
    }

    /** Lying down, the picture goes to the left and everything else to the right. */
    private fun arrange() {
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        (corners.parent as? ViewGroup)?.removeView(corners)
        (controls.parent as? ViewGroup)?.removeView(controls)
        if (!wide) {
            controls.addView(corners, 2, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 3f))
            moveList.layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 2f)
            setContentView(controls)
            return
        }
        val screen = resources.displayMetrics
        moveList.layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, screen.heightPixels / 2)
        val side = LinearLayout(this)
        side.addView(corners, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val scroll = ScrollView(this).apply { addView(controls) }
        side.addView(scroll, LinearLayout.LayoutParams((screen.widthPixels * 0.4f).toInt(), LayoutParams.MATCH_PARENT))
        setContentView(side)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        arrange()
    }

    private fun snapGrid() {
        val picture = corners.bitmap ?: return
        val tapped = corners.corners.map { PointF(it.x, it.y) }
        status.text = "Snapping the grid to the board…"
        analyse.isEnabled = false
        thread {
            val found = try { snapCorners(picture, tapped) } catch (e: Exception) { null }
            runOnUiThread {
                if (corners.corners != tapped) return@runOnUiThread
                if (found != null) {
                    corners.corners.clear()
                    corners.corners.addAll(found)
                    corners.invalidate()
                }
                updateCornerHint()
                if (found == null) status.text = "Could not find the edges. Check the corners."
            }
        }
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
        export.onResult(requestCode, resultCode, data)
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
        camera = corners.bitmap?.let { picture ->
            val values = DoubleArray(8) { (if (it % 2 == 0) points[it / 2].x else points[it / 2].y).toDouble() }
            Camera.from(values, picture.width, picture.height)
        }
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
        val tracker = Tracker(fixed, changeThreshold = 0.32f - sensitivity.progress * 0.01f, camera = camera)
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

    private fun sendGame() {
        if (moves.isEmpty()) return toast("No moves yet")
        val date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
        export.show("*") { white, black, result -> Pgn.write(moves.map { it.move }, white, black, date, result) }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
