package chesswatcher.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.hardware.camera2.*
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.TextView
import java.util.concurrent.Executors

/** Set up: tap the four corners. Then the camera button shows which squares are occupied. */
class MainActivity : Activity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: OverlayView
    private lateinit var status: TextView
    private lateinit var shoot: ImageButton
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
        preview = PreviewView(this)
        overlay = OverlayView(this) { update() }
        overlay.onFourth = { snapCorners() }
        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            setBackgroundColor(Color.argb(170, 0, 0, 0))
            val dp = resources.displayMetrics.density
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
        }
        shoot = button("Take photo", R.drawable.ic_camera, "#2E7D32") { if (overlay.showingPhoto) live() else takePhoto() }
        val reset = button("Reset", R.drawable.ic_reset, "#C62828") {
            overlay.corners.clear()
            live()
        }
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(preview, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(status, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).apply { setMargins(px(12), px(12), px(100), 0) })
        root.addView(shoot, FrameLayout.LayoutParams(px(80), px(80), Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply { rightMargin = px(20) })
        root.addView(reset, FrameLayout.LayoutParams(px(52), px(52), Gravity.RIGHT or Gravity.BOTTOM).apply { setMargins(0, 0, px(34), px(20)) })
        setContentView(root)
        update()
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

    /** The message and camera button for the current step. */
    private fun update() {
        val ready = overlay.corners.size == 4
        shoot.isEnabled = ready && !busy
        shoot.alpha = if (shoot.isEnabled) 1f else 0.35f
        if (overlay.showingPhoto) return
        status.text = if (ready) "Press the camera button. Drag a corner to adjust, or reset."
        else "Tap the four corners of the playing squares (${overlay.corners.size} of 4)"
    }

    private fun live() {
        generation++
        busy = false
        overlay.show(null)
        update()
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

    private fun takePhoto() {
        val photo = cameraPicture() ?: return
        val corners = overlay.corners.map { PointF(it.x, it.y) }
        val started = ++generation
        busy = true
        overlay.show(photo)
        update()
        status.text = "Reading the squares..."
        worker.execute {
            val before = System.currentTimeMillis()
            var problem: String? = null
            val occupied = try {
                model()?.read(photo, corners)
            } catch (e: Throwable) {
                problem = e.message
                null
            }
            val seconds = (System.currentTimeMillis() - before) / 1000.0
            main.post {
                if (started != generation) return@post
                busy = false
                overlay.show(photo, occupied)
                update()
                status.text = if (occupied == null) "Reading failed: ${problem ?: "no model"}"
                else "${occupied.count { it }} squares occupied (%.1f s). Camera button: back to live.".format(seconds)
            }
        }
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
