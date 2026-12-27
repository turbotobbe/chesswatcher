package chesswatcher.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.media.ToneGenerator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Matrix
import android.view.ViewGroup
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.camera2.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.graphics.Color
import android.graphics.PointF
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

private const val EVERY_MS = 200L
private const val SAVE_RECORDING = 43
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
    private var snapping = false
    private var snapMessage = ""
    private var appliedRotation = -1
    private var appliedSize = 0 to 0
    private var playing = false
    private var visible = false
    private var startedAt = 0L
    private lateinit var start: Button
    private lateinit var redo: ImageButton
    private lateinit var snap: ImageButton
    private lateinit var turnScreen: ImageButton
    private var orientationChoice = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
    private lateinit var reset: ImageButton
    private lateinit var undo: ImageButton
    private lateinit var send: ImageButton
    private lateinit var video: ImageButton
    private lateinit var panel: LinearLayout
    private lateinit var root: FrameLayout
    private val export = Export(this)
    private lateinit var debug: ImageButton
    private lateinit var recorder: Recorder // used on the worker thread only
    private var beeper: ToneGenerator? = null

    // Only touched on the main thread.
    private var tracker = Tracker()

    private val tick = object : Runnable {
        override fun run() {
            turnPreview()
            if (intent.getBooleanExtra("dump", false)) cameraPicture()?.let { picture ->
                File(getExternalFilesDir(null), "picture.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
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
        recorder = Recorder(File(getExternalFilesDir(null), "recording"))
        volumeControlStream = AudioManager.STREAM_MUSIC
        beeper = try { ToneGenerator(AudioManager.STREAM_MUSIC, 90) } catch (e: RuntimeException) { null }
        overlay = OverlayView(this) { snapMessage = ""; updateHint() }
        overlay.onFourth = { snapGrid() }
        diagram = DiagramView(this)
        status = TextView(this)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        moveList = MoveList(this) { correct(it) }
        start = actionButton("Start game", R.drawable.ic_play, "#2E7D32") { startGame() }
        redo = iconButton("Set corners again", R.drawable.ic_corners, "#F57C00") { redoCorners() }
        snap = iconButton("Snap grid to board", R.drawable.ic_magnet, "#00897B") { snapGrid() }
        turnScreen = iconButton("Turn screen", R.drawable.ic_rotate, "#455A64") {
            val lying = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            orientationChoice =
                if (lying) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            requestedOrientation = orientationChoice
        }
        debug = iconButton("Save game recording", R.drawable.ic_bug, "#455A64") { saveRecording() }
        reset = iconButton("Reset", R.drawable.ic_reset, "#C62828") { askReset() }
        undo = iconButton("Undo or correct last move", R.drawable.ic_undo, "#F57C00") { correct(tracker.moves.lastIndex) }
        send = iconButton("Save or send", R.drawable.ic_send, "#1565C0") { sendGame() }
        video = iconButton("Video", R.drawable.ic_video, "#8E24AA") {
            startActivity(Intent(this, VideoActivity::class.java))
        }
        val shade = Color.argb(170, 0, 0, 0)
        status.setTextColor(Color.WHITE)
        status.textSize = 18f
        status.setBackgroundColor(shade)
        arrange()

        updateHint()
        demo(intent.getStringExtra("demo"))
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
    }

    /** Camera behind, filling the screen; text and buttons on top (portrait) or to the side (landscape). */
    private fun arrange() {
        val metrics = resources.displayMetrics
        val dp = metrics.density
        fun px(v: Int) = (v * dp).toInt()
        val wide = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val shade = Color.argb(170, 0, 0, 0)
        val all = listOf(video, redo, snap, reset, undo, start, send)
        for (v in all + listOf(turnScreen, debug, status, diagram, moveList)) (v.parent as? ViewGroup)?.removeView(v)

        val buttons = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, px(8), 0, px(8)) }
        for (b in all) {
            val width = if (b === start) px(if (wide) 104 else 140) else px(52)
            val height = if (b === start) px(68) else px(52)
            val gap = px(if (wide) 4 else 6)
            buttons.addView(b, LinearLayout.LayoutParams(width, height).apply { setMargins(gap, 0, gap, 0) })
        }

        panel = LinearLayout(this).apply { setBackgroundColor(shade) }
        moveList.setPadding(px(8), 0, px(4), 0)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        // The preview and overlay stay in place: moving the preview would cut off the camera.
        if (root.childCount == 0) {
            root.addView(preview, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            root.addView(overlay, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            setContentView(root)
        }
        root.removeViews(2, root.childCount - 2)
        status.setPadding(px(12), px(if (wide) 8 else 24), px(12), px(8))

        if (wide) {
            // Diagram above the move list in a column on the right.
            val column = (metrics.widthPixels * 0.36f).toInt()
            val board = minOf(column, (metrics.heightPixels * 0.55f).toInt())
            panel.orientation = LinearLayout.VERTICAL
            panel.gravity = Gravity.CENTER_HORIZONTAL
            panel.addView(diagram, LinearLayout.LayoutParams(board, board))
            panel.addView(moveList, LinearLayout.LayoutParams(-1, 0, 1f))
            controls.addView(panel, LinearLayout.LayoutParams(-1, 0, 1f))
            controls.addView(buttons, LinearLayout.LayoutParams(-1, -2))
            root.addView(status, FrameLayout.LayoutParams(metrics.widthPixels - column, -2, Gravity.TOP or Gravity.LEFT))
            // Before the game only the buttons show, so the board stays free.
            root.addView(controls, FrameLayout.LayoutParams(column, -1, Gravity.RIGHT))
        } else {
            val half = metrics.widthPixels / 2
            panel.addView(diagram, LinearLayout.LayoutParams(half, half))
            panel.addView(moveList, LinearLayout.LayoutParams(0, half, 1f))
            controls.addView(panel)
            controls.addView(buttons)
            root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            root.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        }
        if (wide) controls.gravity = Gravity.BOTTOM
        status.setPadding(status.paddingLeft, status.paddingTop, if (wide) px(12) else px(70), status.paddingBottom)
        root.addView(debug, FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP or Gravity.RIGHT).apply {
            setMargins(0, px(if (wide) 64 else 76), px(10), 0)
        })
        root.addView(turnScreen, FrameLayout.LayoutParams(px(48), px(48), Gravity.TOP or Gravity.RIGHT).apply {
            setMargins(0, px(if (wide) 8 else 20), px(10), 0)
        })
        appliedRotation = -1
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Corners belong to the old picture. During a game the orientation is locked.
        if (!playing) overlay.corners.clear()
        arrange()
        showGame()
        updateHint()
    }

    /** The preview is upright in portrait by itself; turned screens need a correction. */
    private fun turnPreview() {
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay.rotation
        val size = preview.width to preview.height
        if ((rotation == appliedRotation && size == appliedSize) || preview.width == 0) return
        // Turned the other way round without a new layout: the corners no longer fit.
        if (appliedRotation >= 0 && rotation != appliedRotation && !playing) { overlay.corners.clear(); updateHint() }
        appliedRotation = rotation
        appliedSize = size
        val w = preview.width.toFloat()
        val h = preview.height.toFloat()
        val turn = Matrix()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            turn.setScale(h / w, w / h, w / 2, h / 2)
            turn.postRotate(90f * (rotation - 2), w / 2, h / 2)
        } else if (rotation == Surface.ROTATION_180) {
            turn.setRotate(180f, w / 2, h / 2)
        }
        preview.setTransform(turn)
    }

    /** What the preview shows on screen, without the overlay. */
    private fun cameraPicture(scale: Float = 1f): Bitmap? {
        val width = (preview.width * scale).toInt()
        val height = (preview.height * scale).toInt()
        val raw = preview.getBitmap(width, height) ?: return null
        // getBitmap leaves out the turn set on the view, so apply the same one here.
        val turn = preview.getTransform(null)
        if (turn.isIdentity) return raw
        val scaled = Matrix(turn).apply { preScale(1 / scale, 1 / scale); postScale(scale, scale) }
        val turned = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
        Canvas(turned).drawBitmap(raw, scaled, Paint(Paint.FILTER_BITMAP_FLAG))
        raw.recycle()
        return turned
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
        beeper?.release()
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
        val picture = cameraPicture(0.5f) ?: return
        val corners = overlay.corners.toList()
        val time = SystemClock.elapsedRealtime() - startedAt
        val game = startedAt
        busy = true
        worker.execute {
            val flat = VideoReader.flatten(picture, corners.map { PointF(it.x * 0.5f, it.y * 0.5f) })
            picture.recycle()
            val board = VideoReader.sample(flat)
            recorder.frame(flat, board, time)
            flat.recycle()
            main.post {
                busy = false
                // Ignore a picture from before "New game" or a corner change.
                if (!playing || game != startedAt || overlay.corners != corners) return@post
                val before = tracker.moves.map { it.move }
                tracker.add(board, time)
                val now = tracker.moves.map { it.move }
                if (now == before) return@post
                beeper?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                val first = before.indices.firstOrNull { before[it] != now[it] } ?: before.size
                note("$time read " + Pgn.sanList(now).drop(first).joinToString(" "))
                showGame()
            }
        }
    }

    private fun updateHint() {
        val count = overlay.corners.size
        fun show(view: View, visible: Boolean) { view.visibility = if (visible) View.VISIBLE else View.GONE }
        show(start, !playing && count == 4 && !snapping)
        show(video, !playing)
        show(turnScreen, !playing)
        show(debug, startedAt > 0)
        show(redo, !playing && count > 0)
        show(snap, !playing && count == 4 && !snapping)
        show(reset, playing)
        show(undo, playing && tracker.moves.isNotEmpty())
        show(send, playing && tracker.moves.isNotEmpty())
        show(panel, playing)
        overlay.invalidate()
        status.text = when {
            playing && tracker.moves.isEmpty() -> "Game started. Make your move."
            playing -> "${tracker.moves.size} moves read. Tap a move to correct it."
            snapping -> "Snapping the grid to the board…"
            count == 4 -> "${snapMessage}Check the grid. Drag a corner to adjust, then press Start game."
            else -> "Tap the outer corner of ${CORNERS[count]} (${count + 1} of 4)."
        }
    }

    /** Moves the tapped corners onto the board's real edges. */
    private fun snapGrid() {
        if (playing || snapping || overlay.corners.size < 4) return
        val picture = cameraPicture() ?: return
        val tapped = overlay.corners.map { PointF(it.x, it.y) }
        snapping = true
        overlay.locked = true
        updateHint()
        worker.execute {
            val found = try { snapCorners(picture, tapped) } catch (e: Exception) { null }
            picture.recycle()
            main.post {
                snapping = false
                overlay.locked = false
                // The corners may have been cleared or the screen turned in the meantime.
                if (overlay.corners == tapped) {
                    if (found == null) {
                        snapMessage = "Could not find the edges. "
                    } else {
                        snapMessage = "Snapped. "
                        overlay.corners.clear()
                        overlay.corners.addAll(found)
                    }
                }
                updateHint()
            }
        }
    }

    private fun startGame() {
        // Where the camera is tells how the pieces lean in the picture.
        val points = DoubleArray(8) { (if (it % 2 == 0) overlay.corners[it / 2].x else overlay.corners[it / 2].y).toDouble() }
        tracker = Tracker(camera = Camera.from(points, overlay.width, overlay.height))
        startedAt = SystemClock.elapsedRealtime()
        playing = true
        val header = "version 0.8, corners " + overlay.corners.joinToString(" ") { "${it.x.toInt()},${it.y.toInt()}" } +
            " in ${overlay.width}x${overlay.height}"
        worker.execute { recorder.start(header) }
        overlay.locked = true
        // The picture must not turn during a game.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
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
            requestedOrientation = orientationChoice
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
        diagram.show(tracker.position, last?.move)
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
                note("${SystemClock.elapsedRealtime() - startedAt} corrected ply $ply " +
                    "${position.san(current)} to ${if (i == 0) "nothing" else position.san(legal[i - 1])}")
                tracker.correct(ply, if (i == 0) null else legal[i - 1])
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
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != SAVE_RECORDING) return export.onResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        worker.execute {
            val message = try {
                contentResolver.openOutputStream(uri, "wt")!!.use { recorder.zipTo(it) }
                "Recording saved"
            } catch (e: Exception) {
                "Could not save: ${e.message}"
            }
            main.post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
        }
    }

    private fun note(line: String) = worker.execute { recorder.note(line) }

    private fun saveRecording() {
        val name = "chess-recording-" + SimpleDateFormat("MMdd-HHmm", Locale.US).format(Date()) + ".zip"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, name)
        startActivityForResult(intent, SAVE_RECORDING)
    }
}
