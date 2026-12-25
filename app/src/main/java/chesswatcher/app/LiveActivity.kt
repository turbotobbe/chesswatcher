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
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.View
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
private val CORNERS = listOf("a1", "h1", "h8", "a8")

class LiveActivity : Activity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var diagram: DiagramView
    private lateinit var status: TextView
    private lateinit var moveText: TextView

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var camera: CameraDevice? = null
    private var opening = false // a second open would disconnect the first
    private var busy = false
    private var playing = false
    private var visible = false
    private var startedAt = 0L
    private lateinit var start: Button
    private lateinit var redo: Button
    private lateinit var newGame: Button
    private lateinit var fix: Button
    private lateinit var save: Button
    private lateinit var video: Button
    private lateinit var panel: LinearLayout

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
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        preview = PreviewView(this)
        overlay = OverlayView(this) { updateHint() }
        diagram = DiagramView(this)
        status = TextView(this)
        moveText = TextView(this).apply { textSize = 18f }
        start = actionButton("Start game", R.drawable.ic_play, "#2E7D32") { startGame() }
        redo = actionButton("Corners", R.drawable.ic_corners, "#F57C00") { redoCorners() }
        newGame = actionButton("New game", R.drawable.ic_new, "#00897B") { askNewGame() }
        fix = actionButton("Fix move", R.drawable.ic_fix, "#C62828") { pickPly() }
        save = actionButton("Save PGN", R.drawable.ic_save, "#1565C0") { export() }
        video = actionButton("Video", R.drawable.ic_video, "#8E24AA") {
            startActivity(Intent(this, VideoActivity::class.java))
        }
        val buttons = buttonRow(start, redo, newGame, fix, save, video)

        val shade = Color.argb(170, 0, 0, 0)
        status.setTextColor(Color.WHITE)
        status.textSize = 18f
        status.setBackgroundColor(shade)
        status.setPadding(32, 64, 32, 24)
        moveText.setTextColor(Color.WHITE)

        panel = LinearLayout(this).apply { setBackgroundColor(shade) }
        val half = resources.displayMetrics.widthPixels * 2 / 5
        panel.addView(diagram, LinearLayout.LayoutParams(half, half))
        val scroll = ScrollView(this).apply { addView(moveText); setPadding(16, 0, 0, 0) }
        panel.addView(scroll, LinearLayout.LayoutParams(0, half, 1f))

        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        controls.addView(panel)
        controls.addView(buttons)

        // Camera behind, filling the screen; text and buttons on top.
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(preview, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        root.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        setContentView(root)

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
        worker.shutdown()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!playing || tracker.moves.isEmpty()) return finish()
        confirm("Close and end this game?") { finish() }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) openCamera()
        else status.text = "The live game needs the camera. Allow it in the phone's settings."
    }

    @SuppressLint("MissingPermission")
    private fun openCamera() {
        if (opening || camera != null || !preview.isAvailable) return
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) return
        val manager = getSystemService(CameraManager::class.java)
        val id = manager.cameraIdList.firstOrNull {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        } ?: return
        opening = true
        manager.openCamera(id, object : CameraDevice.StateCallback() {
            override fun onOpened(device: CameraDevice) {
                opening = false
                if (!visible) return device.close()
                camera = device
                val texture = preview.surfaceTexture ?: return
                texture.setDefaultBufferSize(1280, 720)
                val surface = Surface(texture)
                try {
                    val request = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { addTarget(surface) }
                    @Suppress("DEPRECATION")
                    device.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            if (camera !== device) return
                            try {
                                session.setRepeatingRequest(request.build(), null, null)
                            } catch (e: Exception) {
                                cameraFailed(device, e.message)
                            }
                        }
                        override fun onConfigureFailed(session: CameraCaptureSession) = cameraFailed(device, "setup")
                    }, main)
                } catch (e: Exception) {
                    cameraFailed(device, e.message)
                }
            }
            override fun onDisconnected(device: CameraDevice) {
                opening = false
                device.close()
                if (camera === device) camera = null
            }
            override fun onError(device: CameraDevice, error: Int) {
                opening = false
                cameraFailed(device, "error $error")
            }
        }, main)
    }

    private fun cameraFailed(device: CameraDevice, reason: String?) {
        device.close()
        if (camera === device) camera = null
        status.text = "The camera failed to start ($reason). Close the app and open it again."
    }

    /** While playing, takes a picture from the preview and processes it in the background. */
    private fun look() {
        if (!playing || busy || !preview.isAvailable) return
        val picture = preview.getBitmap(preview.width, preview.height) ?: return
        val corners = overlay.corners.toList()
        val time = SystemClock.elapsedRealtime() - startedAt
        val game = startedAt
        busy = true
        worker.execute {
            val board = VideoReader.toBoard(picture, corners)
            picture.recycle()
            main.post {
                busy = false
                // Ignore a picture from before "New game" or a corner change.
                if (!playing || game != startedAt || overlay.corners != corners) return@post
                frames.add(time to board)
                val before = tracker.moves.size
                tracker.add(board, time)
                if (tracker.moves.size != before) showGame()
            }
        }
    }

    private fun updateHint() {
        val count = overlay.corners.size
        fun show(view: View, visible: Boolean) { view.visibility = if (visible) View.VISIBLE else View.GONE }
        show(start, !playing && count == 4)
        show(redo, !playing && count > 0)
        show(newGame, playing)
        show(fix, playing)
        show(save, playing)
        show(panel, playing)
        overlay.invalidate()
        status.text = when {
            playing && tracker.moves.isEmpty() -> "Game started. Make your move."
            playing -> "${tracker.moves.size} moves read."
            count == 4 -> "Check the letters. Drag a corner to adjust, then press Start game."
            else -> "Tap the outer corner of ${CORNERS[count]} (${count + 1} of 4)."
        }
    }

    private fun startGame() {
        frames.clear(); fixed.clear()
        tracker = Tracker()
        startedAt = SystemClock.elapsedRealtime()
        playing = true
        overlay.locked = true
        showGame()
        updateHint()
    }

    private fun confirm(question: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(question)
            .setPositiveButton("Yes") { _, _ -> action() }.setNegativeButton("No", null).show()
    }

    private fun redoCorners() {
        overlay.corners.clear()
        updateHint()
    }

    /** Ends the game but keeps the corners, ready for the next one. */
    private fun askNewGame() {
        val reset = {
            playing = false
            overlay.locked = false
            tracker = Tracker()
            showGame()
            updateHint()
        }
        if (tracker.moves.isEmpty()) reset() else confirm("End this game? Save it first if you want to keep it.", reset)
    }

    private fun showGame() {
        diagram.position = tracker.position
        overlay.position = tracker.position
        if (playing) updateHint()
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
