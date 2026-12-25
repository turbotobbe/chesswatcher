package chesswatcher.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.ViewGroup.LayoutParams
import android.view.WindowManager
import android.widget.*
import chesswatcher.core.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private const val EVERY_MS = 500L
private const val SAVE_LIVE = 3

class LiveActivity : Activity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var diagram: DiagramView
    private lateinit var status: TextView
    private lateinit var moveText: TextView
    private lateinit var start: Button

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var camera: CameraDevice? = null
    private var model: PieceModel? = null
    private var modelError: String? = null
    private var busy = false
    private var playing = false
    private var visible = false
    private var startedAt = 0L

    // Only touched on the main thread.
    private val frames = ArrayList<Pair<Long, BoardFrame>>()
    private val fixed = HashMap<Int, Move>()
    private var tracker = Tracker()

    private val tick = object : Runnable {
        override fun run() {
            look()
            main.postDelayed(this, EVERY_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        preview = PreviewView(this)
        overlay = OverlayView(this) { updateHint() }
        diagram = DiagramView(this)
        status = TextView(this)
        moveText = TextView(this).apply { textSize = 18f }
        fun button(label: String, action: () -> Unit) =
            Button(this).apply { text = label; setOnClickListener { action() } }

        // The overlay must be exactly as big as the preview, so taps and picture line up.
        val camera = object : FrameLayout(this) {
            override fun onMeasure(w: Int, h: Int) {
                preview.measure(w, h)
                super.onMeasure(
                    MeasureSpec.makeMeasureSpec(preview.measuredWidth, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(preview.measuredHeight, MeasureSpec.EXACTLY),
                )
            }
        }
        camera.addView(preview)
        camera.addView(overlay)

        start = button("Start game") { startGame() }
        start.isEnabled = false
        val buttons = LinearLayout(this)
        for (b in listOf(
            button("Corners") { restart() },
            start,
            button("Fix a move") { pickPly() },
            button("PGN") { export() },
        )) buttons.addView(b, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))

        val bottom = LinearLayout(this)
        bottom.addView(diagram, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        val scroll = ScrollView(this).apply { addView(moveText); setPadding(16, 0, 0, 0) }
        bottom.addView(scroll, LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 16, 16, 16) }
        root.addView(camera, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, 0, 1f))
        root.addView(status)
        root.addView(buttons)
        root.addView(bottom, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, resources.displayMetrics.widthPixels / 2))
        setContentView(root)

        try {
            model = PieceModel(this)
        } catch (e: Exception) {
            modelError = e.message
        }
        updateHint()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (preview.isAvailable) openCamera()
        preview.surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = openCamera()
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
        }
        main.post(tick)
    }

    override fun onPause() {
        visible = false
        main.removeCallbacks(tick)
        camera?.close()
        camera = null
        super.onPause()
    }

    override fun onDestroy() {
        val old = model
        worker.execute { old?.close() }
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) openCamera()
        else status.text = "The live game needs the camera."
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        if (camera != null || !preview.isAvailable) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(CameraManager::class.java)
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return
        manager.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(device: CameraDevice) {
                if (!visible) return device.close()
                camera = device
                val texture = preview.surfaceTexture ?: return
                texture.setDefaultBufferSize(1280, 720)
                val surface = Surface(texture)
                val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                @Suppress("DEPRECATION")
                device.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        if (camera === device) session.setRepeatingRequest(request.build(), null, null)
                    }
                    override fun onConfigureFailed(session: CameraCaptureSession) { status.text = "Camera failed to start." }
                }, main)
            }
            override fun onDisconnected(device: CameraDevice) { device.close(); camera = null }
            override fun onError(device: CameraDevice, error: Int) { device.close(); camera = null; status.text = "Camera error $error" }
        }, main)
    }

    /** Takes one picture from the preview and processes it in the background. */
    private fun look() {
        val toBoard = overlay.toBoard() ?: return
        if (busy || !preview.isAvailable) return
        val picture = preview.getBitmap(preview.width, preview.height) ?: return
        val corners = overlay.corners.toList()
        val time = SystemClock.elapsedRealtime() - startedAt
        busy = true
        worker.execute {
            val board = VideoReader.toBoard(picture, corners)
            var seen: Map<Int, Char>? = null
            var error: String? = null
            try {
                seen = model?.squares(picture, toBoard)
            } catch (e: Exception) {
                error = e.message
            }
            picture.recycle()
            main.post {
                busy = false
                if (overlay.corners != corners) return@post
                if (error != null) modelError = error
                seen?.let { overlay.seen = it }
                if (playing) {
                    frames.add(time to board)
                    val before = tracker.moves.size
                    tracker.add(board, time)
                    if (tracker.moves.size != before) showGame()
                }
                showStatus()
            }
        }
    }

    private fun showStatus() {
        if (overlay.corners.size < 4) return
        val position = tracker.position
        val agree = (0..63).count { (overlay.seen[it] ?: '.') == position.board[it] }
        val check = when {
            model == null || modelError != null -> "Piece recognition unavailable: $modelError"
            else -> "Recognition agrees on $agree of 64 squares."
        }
        status.text = if (playing) "${tracker.moves.size} moves. $check" else "$check Press Start game."
    }

    private fun updateHint() {
        val next = listOf("a1", "h1", "h8", "a8").getOrNull(overlay.corners.size)
        start.isEnabled = next == null && !playing
        if (next != null) status.text = "Tap the outer corner of $next." else showStatus()
    }

    private fun startGame() {
        frames.clear(); fixed.clear()
        tracker = Tracker()
        startedAt = SystemClock.elapsedRealtime()
        playing = true
        overlay.locked = true
        start.isEnabled = false
        showGame()
    }

    /** Set the corners again. A running game is only discarded after a question. */
    private fun restart() {
        val reset = {
            playing = false
            overlay.locked = false
            overlay.corners.clear()
            overlay.seen = emptyMap()
            overlay.invalidate()
            tracker = Tracker()
            showGame()
            updateHint()
        }
        if (playing && tracker.moves.isNotEmpty()) {
            AlertDialog.Builder(this).setTitle("End this game and set the corners again?")
                .setPositiveButton("Yes") { _, _ -> reset() }.setNegativeButton("No", null).show()
        } else reset()
    }

    private fun showGame() {
        diagram.position = tracker.position
        val sans = Pgn.sanList(tracker.moves.map { it.move })
        moveText.text = sans.mapIndexed { i, s ->
            val mark = if (tracker.moves[i].uncertain) "?" else ""
            if (i % 2 == 0) "${i / 2 + 1}. $s$mark" else " $s$mark\n"
        }.joinToString("")
        if (sans.isNotEmpty()) File(getExternalFilesDir(null), "live.pgn").writeText(pgn())
    }

    private fun pickPly() {
        val sans = Pgn.sanList(tracker.moves.map { it.move })
        if (sans.isEmpty()) return
        val rows = sans.mapIndexed { i, s -> "${i / 2 + 1}${if (i % 2 == 0) "." else "..."} $s" }
        AlertDialog.Builder(this).setTitle("Which move is wrong?")
            .setItems(rows.toTypedArray()) { _, i -> correct(i) }.show()
    }

    private fun correct(ply: Int) {
        var position = Position.start()
        for (d in tracker.moves.take(ply)) position = position.play(d.move)
        val legal = position.legalMoves().sortedBy { position.san(it) }
        AlertDialog.Builder(this).setTitle("Which move was played?")
            .setItems(legal.map { position.san(it) }.toTypedArray()) { _, i ->
                fixed.keys.removeAll { it > ply }
                fixed[ply] = legal[i]
                tracker = Tracker(fixed)
                for ((time, frame) in frames) tracker.add(frame, time)
                showGame()
            }.show()
    }

    private fun pgn() = Pgn.write(
        tracker.moves.map { it.move }, date = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date()),
    )

    private fun export() {
        if (tracker.moves.isEmpty()) return
        AlertDialog.Builder(this).setItems(arrayOf("Save file", "Share")) { _, i ->
            if (i == 0) {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/x-chess-pgn").putExtra(Intent.EXTRA_TITLE, "game.pgn")
                startActivityForResult(intent, SAVE_LIVE)
            } else {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pgn())
                startActivity(Intent.createChooser(intent, "Share PGN"))
            }
        }.show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (requestCode != SAVE_LIVE || resultCode != RESULT_OK) return
        try {
            contentResolver.openOutputStream(uri, "wt")!!.use { it.write(pgn().toByteArray()) }
        } catch (e: Exception) {
            Toast.makeText(this, "Could not save: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
