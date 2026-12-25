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
private val CORNERS = listOf("a1", "h1", "h8", "a8")

class LiveActivity : Activity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var diagram: DiagramView
    private lateinit var status: TextView
    private lateinit var moveList: MoveList

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var camera: CameraDevice? = null
    private var opening = false // a second open would disconnect the first
    private var busy = false
    private var playing = false
    private var visible = false
    private var startedAt = 0L
    private lateinit var start: Button
    private lateinit var redo: ImageButton
    private lateinit var reset: ImageButton
    private lateinit var undo: ImageButton
    private lateinit var send: ImageButton
    private lateinit var video: ImageButton
    private lateinit var panel: LinearLayout
    private val export = Export(this)

    // Only touched on the main thread.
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
        moveList = MoveList(this) { correct(it) }
        start = actionButton("Start game", R.drawable.ic_play, "#2E7D32") { startGame() }
        redo = iconButton("Set corners again", R.drawable.ic_corners, "#F57C00") { redoCorners() }
        reset = iconButton("Reset", R.drawable.ic_reset, "#C62828") { askReset() }
        undo = iconButton("Undo or correct last move", R.drawable.ic_undo, "#F57C00") { correct(tracker.moves.lastIndex) }
        send = iconButton("Save or send", R.drawable.ic_send, "#1565C0") { sendGame() }
        video = iconButton("Video", R.drawable.ic_video, "#8E24AA") {
            startActivity(Intent(this, VideoActivity::class.java))
        }
        val dp = resources.displayMetrics.density
        val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt()) }
        for (b in listOf(video, redo, reset, undo, start, send)) {
            val width = if (b === start) (170 * dp).toInt() else (60 * dp).toInt()
            val height = if (b === start) (72 * dp).toInt() else (60 * dp).toInt()
            buttons.addView(b, LinearLayout.LayoutParams(width, height).apply { setMargins((14 * dp).toInt(), 0, (14 * dp).toInt(), 0) })
        }

        val shade = Color.argb(170, 0, 0, 0)
        status.setTextColor(Color.WHITE)
        status.textSize = 18f
        status.setBackgroundColor(shade)
        status.setPadding(32, 64, 32, 24)

        panel = LinearLayout(this).apply { setBackgroundColor(shade) }
        val half = resources.displayMetrics.widthPixels / 2
        panel.addView(diagram, LinearLayout.LayoutParams(half, half))
        moveList.setPadding((8 * dp).toInt(), 0, (4 * dp).toInt(), 0)
        panel.addView(moveList, LinearLayout.LayoutParams(0, half, 1f))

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
        demo(intent.getStringExtra("demo"))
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
        if (!playing || busy || !preview.isAvailable || overlay.corners.size < 4) return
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
                val before = tracker.moves.size
                tracker.add(board, time)
                if (tracker.moves.size == before) return@post
                showGame()
                for (ply in before until tracker.moves.size) {
                    if (tracker.moves[ply].move.promotion != null) askPromotion(ply)
                }
            }
        }
    }

    private fun updateHint() {
        val count = overlay.corners.size
        fun show(view: View, visible: Boolean) { view.visibility = if (visible) View.VISIBLE else View.GONE }
        show(start, !playing && count == 4)
        show(video, !playing)
        show(redo, !playing && count > 0)
        show(reset, playing)
        show(undo, playing && tracker.moves.isNotEmpty())
        show(send, playing && tracker.moves.isNotEmpty())
        show(panel, playing)
        overlay.invalidate()
        status.text = when {
            playing && tracker.moves.isEmpty() -> "Game started. Make your move."
            playing -> "${tracker.moves.size} moves read. Tap a move to correct it."
            count == 4 -> "Check the letters. Drag a corner to adjust, then press Start game."
            else -> "Tap the outer corner of ${CORNERS[count]} (${count + 1} of 4)."
        }
    }

    private fun startGame() {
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

    private fun askReset() {
        fun end(keepCorners: Boolean) {
            playing = false
            overlay.locked = false
            if (!keepCorners) overlay.corners.clear()
            tracker = Tracker()
            showGame()
            updateHint()
        }
        AlertDialog.Builder(this).setTitle("Reset? An unsaved game is lost.")
            .setItems(arrayOf("New game, same corners", "Reset everything")) { _, i -> end(i == 0) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun showGame() {
        val sans = Pgn.sanList(tracker.moves.map { it.move })
        val last = tracker.moves.lastOrNull()
        diagram.show(tracker.position, last?.move, sans.lastOrNull() ?: "", last?.uncertain == true)
        overlay.position = tracker.position
        moveList.show(sans.mapIndexed { i, s -> if (tracker.moves[i].uncertain) "$s ⚠" else s })
        if (playing) updateHint()
        if (sans.isNotEmpty()) File(getExternalFilesDir(null), "live.pgn").writeText(pgn())
    }

    private fun positionBefore(ply: Int): Position {
        var position = Position.start()
        for (d in tracker.moves.take(ply)) position = position.play(d.move)
        return position
    }

    /** Pick what was really played; moves that share squares with the one read come first. */
    private fun correct(ply: Int) {
        val current = tracker.moves.getOrNull(ply)?.move ?: return
        val position = positionBefore(ply)
        val squares = position.changedSquares(current).toSet()
        val legal = position.legalMoves()
            .sortedWith(compareBy({ m -> -position.changedSquares(m).count { it in squares } }, { position.san(it) }))
        val remove = if (ply == tracker.moves.lastIndex) "✖ No move (remove it)" else "✖ Remove this and later moves"
        val title = "${ply / 2 + 1}${if (ply % 2 == 0) "." else "..."} ${position.san(current)} was read. What was played?"
        AlertDialog.Builder(this).setTitle(title)
            .setItems((listOf(remove) + legal.map { position.san(it) }).toTypedArray()) { _, i ->
                // The game may have been reset while the list was open.
                if (tracker.moves.getOrNull(ply)?.move != current) return@setItems
                tracker.correct(ply, if (i == 0) null else legal[i - 1])
                showGame()
            }.show()
    }

    /** The camera cannot tell the promoted pieces apart, so ask. */
    private fun askPromotion(ply: Int) {
        val read = tracker.moves[ply].move
        val choices = listOf("Queen" to 'Q', "Knight" to 'N', "Rook" to 'R', "Bishop" to 'B')
        AlertDialog.Builder(this).setTitle("Pawn promoted to?").setCancelable(false)
            .setItems(choices.map { it.first }.toTypedArray()) { _, i ->
                if (tracker.moves.getOrNull(ply)?.move != read) return@setItems
                tracker.correct(ply, read.copy(promotion = choices[i].second))
                showGame()
            }.show()
    }

    private fun pgn(white: String = "?", black: String = "?", result: String = "*") = Pgn.write(
        tracker.moves.map { it.move }, white, black,
        SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date()), result,
    )

    private fun sendGame() {
        val sans = Pgn.sanList(tracker.moves.map { it.move })
        val mated = sans.lastOrNull()?.endsWith("#") == true
        val result = if (!mated) "*" else if (tracker.position.whiteToMove) "0-1" else "1-0"
        export.show(result) { white, black, r -> pgn(white, black, r) }
    }

    /** For the emulator test: start with moves given as "e2e4 e7e5". */
    private fun demo(text: String?) {
        if (text == null) return
        fun square(s: String) = (s[1] - '1') * 8 + (s[0] - 'a')
        playing = true
        startedAt = SystemClock.elapsedRealtime()
        for ((ply, m) in text.split(",").withIndex()) {
            tracker.correct(ply, Move(square(m.take(2)), square(m.drop(2))))
        }
        showGame()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) =
        export.onResult(requestCode, resultCode, data)
}
