package chesswatcher.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.camera2.*
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import chesswatcher.core.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Records a game: tap the board's four corners, take a picture of the starting position, then
 * one after every move. The bug button puts a wrongly read move right; the done button shows
 * the notation.
 */
class MainActivity : Activity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var status: TextView
    private lateinit var moveList: TextView
    private lateinit var shoot: ImageButton
    private lateinit var bug: ImageButton
    private lateinit var save: ImageButton
    private lateinit var rotate: ImageButton
    private lateinit var done: ImageButton
    private lateinit var reset: ImageButton
    private lateinit var board: BoardView
    private lateinit var sheet: View
    private lateinit var sheetText: TextView
    private lateinit var store: Store
    private var game = Game()
    private var side = Side.LEFT
    private var last: Reading? = null // the latest accepted picture; null until the game starts
    private var before: Reading? = null // the one before the last move
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private var model: Occupancy? = null // used on the worker thread only
    private var camera: CameraDevice? = null
    private var opening = false
    private var visible = false
    private var busy = false
    private var generation = 0 // raised by reset, so late answers are dropped

    private val turn = object : Runnable {
        override fun run() {
            turnPreview()
            main.postDelayed(this, 300)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        fun label(size: Float) = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = size
            setBackgroundColor(Color.argb(170, 0, 0, 0))
            setPadding(px(14), px(8), px(14), px(8))
        }
        preview = PreviewView(this)
        overlay = OverlayView(this) { update() }
        overlay.onFourth = { snapCorners() }
        status = label(17f)
        moveList = label(15f).apply { typeface = Typeface.MONOSPACE }
        shoot = button("Take photo", R.drawable.ic_camera, "#2E7D32") { pressCamera() }
        reset = button("Reset corners", R.drawable.ic_reset, "#C62828") {
            overlay.corners.clear()
            generation++
            busy = false
            overlay.show(null)
            update()
        }
        bug = button("Correct the board", R.drawable.ic_bug, "#EF6C00") { report() }
        save = button("Save", R.drawable.ic_save, "#1565C0") { saveCorrection() }
        rotate = button("Turn the board", R.drawable.ic_rotate, "#455A64") {
            side = Side.values()[(side.ordinal + 1) % 4]
            board.turn(side)
        }
        done = button("Done", R.drawable.ic_done, "#1565C0") { showSheet() }
        board = BoardView(this).apply { visibility = View.GONE }
        sheet = sheet().apply { visibility = View.GONE }
        store = Store(this)

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(preview, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(board, FrameLayout.LayoutParams(-1, -1))
        root.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).apply { setMargins(px(12), px(12), px(100), 0) })
        root.addView(moveList, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.LEFT).apply { setMargins(px(12), 0, 0, px(12)) })
        fun atRight(view: View, size: Int, gravity: Int, top: Int, bottom: Int) =
            root.addView(view, FrameLayout.LayoutParams(px(size), px(size), Gravity.RIGHT or gravity)
                .apply { setMargins(0, px(top), px(if (size > 60) 20 else 34), px(bottom)) })
        atRight(shoot, 80, Gravity.CENTER_VERTICAL, 0, 0)
        atRight(bug, 52, Gravity.TOP, 20, 0)
        atRight(save, 52, Gravity.TOP, 20, 0)
        atRight(rotate, 52, Gravity.TOP, 84, 0)
        atRight(done, 52, Gravity.BOTTOM, 0, 84)
        atRight(reset, 52, Gravity.BOTTOM, 0, 20)
        root.addView(sheet, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        store.load()?.let {
            game = it.game
            side = it.side
            last = it.last
            before = it.before
            overlay.corners.addAll(it.corners)
        }
        showMoves()
        update()
        if (last != null) status.text = "Game restored. Check that the grid is on the board, then go on."
        worker.execute { model() }
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
        }
    }

    /** Hide the status and navigation bars; a swipe brings them back for a moment. */
    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun button(description: String, icon: Int, color: String, action: () -> Unit) = ImageButton(this).apply {
        contentDescription = description
        setImageResource(icon)
        val shape = GradientDrawable().apply { this.shape = GradientDrawable.OVAL; setColor(Color.parseColor(color)) }
        background = RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape, null)
        setOnClickListener { action() }
    }

    /** Loads the model the first time; null if that fails. */
    private fun model(): Occupancy? {
        if (model == null) model = try {
            Occupancy(this)
        } catch (e: Throwable) {
            main.post { status.text = "Could not load the model: ${e.message}" }
            null
        }
        return model
    }

    /** The buttons and message for the current step. */
    private fun update() {
        val ready = overlay.corners.size == 4
        val correcting = board.visibility == View.VISIBLE
        val playing = last != null
        shoot.isEnabled = (ready || correcting) && !busy
        shoot.alpha = if (shoot.isEnabled) 1f else 0.35f
        bug.visibility = if (playing && !correcting && !busy) View.VISIBLE else View.GONE
        save.visibility = if (correcting) View.VISIBLE else View.GONE
        rotate.visibility = if (correcting && game.moves.isEmpty()) View.VISIBLE else View.GONE
        done.visibility = if (playing && !correcting && !busy) View.VISIBLE else View.GONE
        reset.visibility = if (correcting) View.GONE else View.VISIBLE
        moveList.visibility = if (playing && !correcting) View.VISIBLE else View.GONE
        if (correcting || busy) return
        status.text = when {
            !ready -> "Tap the four corners of the playing squares (${overlay.corners.size} of 4)"
            !playing -> "Set up the pieces, then press the camera button."
            else -> "${lastMove()}  Press the camera after the next move."
        }
    }

    private fun sanMoves() = Pgn.sanList(game.moves).mapIndexed { i, text -> if (game.legal(i)) text else "$text?" }

    private fun lastMove(): String {
        if (game.moves.isEmpty()) return "Game started."
        val ply = game.moves.size - 1
        val warning = if (game.legal(ply)) "" else " is not a legal move: correct it with the bug button."
        return "${ply / 2 + 1}${if (ply % 2 == 0) "." else "..."} ${sanMoves().last()}$warning"
    }

    private fun showMoves() {
        val lines = sanMoves().chunked(2).mapIndexed { i, pair -> "${i + 1}. ${pair.joinToString("  ")}" }
        moveList.text = if (lines.isEmpty()) "No moves yet" else lines.takeLast(4).joinToString("\n")
        overlay.marks = if (game.moves.isEmpty()) emptyList()
        else game.moves.last().let { listOf(viewIndex(it.from, side), viewIndex(it.to, side)) }
    }

    /** Move the tapped corners onto the real edges of the board. */
    private fun snapCorners() {
        val picture = cameraPicture() ?: return
        val tapped = overlay.corners.map { PointF(it.x, it.y) }
        val started = generation
        status.text = "Snapping to the board..."
        worker.execute {
            // Snapping expects near-left, near-right, far-right, far-left.
            val ordered = chesswatcher.core.Squares.order(
                DoubleArray(8) { (if (it % 2 == 0) tapped[it / 2].x else tapped[it / 2].y).toDouble() })
            val found = snapCorners(picture, List(4) { PointF(ordered[2 * it].toFloat(), ordered[2 * it + 1].toFloat()) })
            main.post {
                // Leave the corners alone if they were changed or reset meanwhile.
                if (started != generation || overlay.corners != tapped) return@post
                if (found != null) {
                    overlay.corners.clear()
                    overlay.corners.addAll(found)
                    overlay.invalidate()
                }
                update()
                if (found == null) status.text = "No clear board edges found. Drag the corners by hand."
            }
        }
    }

    private fun pressCamera() {
        if (board.visibility == View.VISIBLE) return closeBoard() // cancel
        val picture = cameraPicture() ?: return
        val corners = overlay.corners.map { PointF(it.x, it.y) }
        val started = ++generation
        busy = true
        overlay.show(picture)
        update()
        status.text = "Reading..."
        worker.execute {
            var problem: String? = null
            val reading = try {
                model()?.read(picture, corners)
            } catch (e: Throwable) {
                problem = e.message
                null
            }
            val previous = last
            val change = if (reading != null && previous != null) Look.change(previous.flat, reading.flat) else null
            main.post {
                if (started != generation) return@post
                busy = false
                overlay.show(null)
                if (reading == null) {
                    update()
                    status.text = "Reading failed: ${problem ?: "no model"}"
                } else {
                    accept(picture, corners, reading, change)
                }
            }
        }
    }

    private fun accept(picture: Bitmap, corners: List<PointF>, reading: Reading, change: DoubleArray?) {
        val previous = last
        if (previous == null || change == null) {
            game = Game()
            side = Look.whiteSide(reading.flat)
            last = reading
            before = null
            store.clear()
        } else {
            if (Look.nothingMoved(change)) {
                update()
                status.text = "Nothing seems to have moved. Press again after the move."
                return
            }
            val found = game.rank(Look.evidence(change), previous.occupied, reading.occupied, side).firstOrNull()
            if (found == null) return
            game.play(found)
            before = previous
            last = reading
        }
        keep(corners)
        store.picture(picture, corners, game)
        showMoves()
        update()
        if (game.moves.isEmpty()) {
            status.text = "Game started, White on the ${side.name.lowercase()}. Make a move, then press the camera."
        }
    }

    private fun keep(corners: List<PointF>) = store.save(game, side, corners, last, before)

    /** The board as the app has it, for the user to correct. */
    private fun report() {
        board.show(store.lastPicture(), Game.discs(game.position), side)
        board.visibility = View.VISIBLE
        update()
        status.text = "Tap a square: empty, white, black. Then save. Camera button: cancel."
    }

    private fun closeBoard() {
        board.visibility = View.GONE
        side = store.side() ?: side // a turn that was not saved is dropped
        update()
    }

    private fun saveCorrection() {
        val now = last ?: return
        val old = before ?: now
        val evidence = Look.evidence(Look.change(old.flat, now.flat))
        if (!game.correct(board.discs, evidence, old.occupied, now.occupied, side)) {
            status.text = "No move gives that board. Check the discs, or cancel with the camera button."
            return
        }
        keep(overlay.corners)
        store.note(game)
        board.visibility = View.GONE
        showMoves()
        update()
    }

    private fun result() = when {
        game.moves.isEmpty() || !sanMoves().last().endsWith("#") -> "*"
        game.moves.size % 2 == 1 -> "1-0"
        else -> "0-1"
    }

    private fun pgn(): String {
        val date = java.text.SimpleDateFormat("yyyy.MM.dd", java.util.Locale.ROOT).format(java.util.Date())
        return Pgn.write(game.moves, date = date, result = result())
    }

    /** The notation, and what can be done with it. */
    private fun sheet(): View {
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        sheetText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            setTextIsSelectable(true)
        }
        fun choice(text: String, action: () -> Unit) = Button(this).apply {
            this.text = text
            isAllCaps = false
            setOnClickListener { action() }
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(choice("Copy") { copy() })
            addView(choice("Send to Lichess") { sendToLichess() })
            addView(choice("Share") { share() })
            addView(choice("Send photos") { sendPhotos() })
            addView(choice("New game") { newGame() })
            addView(choice("Back") { sheet.visibility = View.GONE })
        }
        return LinearLayout(this).apply {
            setBackgroundColor(Color.rgb(20, 20, 20))
            isClickable = true
            setPadding(px(24), px(16), px(24), px(16))
            addView(ScrollView(context).apply { addView(sheetText) }, LinearLayout.LayoutParams(0, -1, 1f))
            addView(ScrollView(context).apply { addView(buttons) }, LinearLayout.LayoutParams(px(190), -1))
        }
    }

    private fun showSheet() {
        val doubtful = game.moves.indices.firstOrNull { !game.legal(it) }
        val warning = if (doubtful == null) "" else
            "\nMove ${doubtful / 2 + 1} has a move marked illegal. Lichess will stop reading there.\n"
        sheetText.text = pgn() + warning
        sheet.visibility = View.VISIBLE
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun copy() {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("PGN", pgn()))
        toast("Copied")
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, pgn())
        startActivity(Intent.createChooser(send, "Share the game"))
    }

    private fun sendToLichess() {
        val text = pgn()
        toast("Sending to Lichess...")
        thread {
            try {
                val connection = URL("https://lichess.org/api/import").openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                connection.setRequestProperty("Accept", "application/json")
                connection.outputStream.use { it.write(("pgn=" + URLEncoder.encode(text, "UTF-8")).toByteArray()) }
                if (connection.responseCode != 200) error("Lichess answered ${connection.responseCode}")
                val url = JSONObject(connection.inputStream.bufferedReader().readText()).getString("url")
                main.post { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            } catch (e: Exception) {
                main.post { toast("Could not send: ${e.message}. Use Copy instead.") }
            }
        }
    }

    /** The game's pictures in a zip, to find out why moves were read wrong. */
    private fun sendPhotos() {
        val text = pgn()
        toast("Packing the photos...")
        worker.execute {
            var problem: String? = null
            val file = try {
                store.export(text)
            } catch (e: Exception) {
                problem = e.message
                null
            }
            main.post {
                if (file == null) return@post toast("Could not export: $problem")
                toast("Saved ${file.second} in Downloads")
                val send = Intent(Intent.ACTION_SEND).setType("application/zip")
                    .putExtra(Intent.EXTRA_STREAM, file.first)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(send, "Send ${file.second}"))
            }
        }
    }

    private fun newGame() {
        AlertDialog.Builder(this).setMessage("Start a new game? This one is cleared.")
            .setPositiveButton("New game") { _, _ ->
                generation++
                store.clear()
                game = Game()
                last = null
                before = null
                sheet.visibility = View.GONE
                showMoves()
                update()
            }
            .setNegativeButton("Cancel", null).show()
    }

    /** What the preview shows on screen. */
    private fun cameraPicture(): Bitmap? {
        val raw = preview.getBitmap(preview.width, preview.height) ?: return null
        // getBitmap leaves out the turn set on the view, so apply the same one here.
        val matrix = preview.getTransform(null)
        if (matrix.isIdentity) return raw
        val turned = Bitmap.createBitmap(raw.width, raw.height, Bitmap.Config.ARGB_8888)
        Canvas(turned).drawBitmap(raw, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        raw.recycle()
        return turned
    }

    private fun turnPreview() {
        if (preview.width == 0) return
        @Suppress("DEPRECATION")
        val rotation = windowManager.defaultDisplay.rotation
        val w = preview.width.toFloat()
        val h = preview.height.toFloat()
        val matrix = Matrix()
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            matrix.setScale(h / w, w / h, w / 2, h / 2)
            matrix.postRotate(90f * (rotation - 2), w / 2, h / 2)
        }
        if (matrix != preview.getTransform(null)) preview.setTransform(matrix)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = openCamera()
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
        }
        if (preview.isAvailable) openCamera()
        main.post(turn)
    }

    override fun onPause() {
        visible = false
        main.removeCallbacks(turn)
        camera?.close()
        camera = null
        super.onPause()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<String>, results: IntArray) {
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) openCamera()
        else status.text = "The app needs the camera. Allow it in the phone's settings."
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
                texture.setDefaultBufferSize(1920, 1080)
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
                                status.text = "Camera problem: ${e.message}"
                            }
                        }
                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            status.text = "Camera problem: setup failed"
                        }
                    }, main)
                } catch (e: Exception) {
                    status.text = "Camera problem: ${e.message}"
                }
            }
            override fun onDisconnected(device: CameraDevice) {
                opening = false
                device.close()
                if (camera === device) camera = null
            }
            override fun onError(device: CameraDevice, error: Int) {
                opening = false
                device.close()
                camera = null
                status.text = "Camera problem: error $error"
            }
        }, main)
    }
}
