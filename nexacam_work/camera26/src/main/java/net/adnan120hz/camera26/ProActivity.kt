// Memakai kontrol kamera dari Open Camera (GPL v3 atau lebih baru), (c) Mark Harman.
package net.adnan120hz.camera26

import android.app.Activity
import android.content.ContentValues
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.TextureView
import android.widget.*
import net.sourceforge.opencamera.cameracontroller.CameraController
import net.sourceforge.opencamera.cameracontroller.CameraController2
import net.sourceforge.opencamera.cameracontroller.RawImage
import kotlin.math.abs
import kotlin.math.pow

class ProActivity : Activity(), TextureView.SurfaceTextureListener {
    private var camera: CameraController2? = null
    private var busy = false
    private lateinit var preview: TextureView
    private lateinit var panel: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preview = TextureView(this)
        preview.surfaceTextureListener = this
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val width = resources.displayMetrics.widthPixels
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            fitsSystemWindows = true
            addView(preview, LinearLayout.LayoutParams(width, width * 4 / 3))
            addView(ScrollView(context).apply { addView(panel) })
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (preview.isAvailable) open()
    }

    override fun onPause() {
        camera?.release()
        camera = null
        busy = false
        super.onPause()
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = open()
    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture) = true
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}

    private fun toast(t: String) = runOnUiThread { Toast.makeText(this, t, Toast.LENGTH_SHORT).show() }

    private fun open() {
        if (camera != null) return
        try {
            val manager = getSystemService(CameraManager::class.java)
            val back = manager.cameraIdList.indexOfFirst {
                manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            }.coerceAtLeast(0)
            val error = CameraController.ErrorCallback { toast("Kamera bermasalah") }
            val cam = CameraController2(this, back, error, error)
            camera = cam
            val f = cam.cameraFeatures
            fun is43(s: CameraController.Size) = abs(s.width * 3 - s.height * 4) < 16
            val photo = f.picture_sizes.filter(::is43).ifEmpty { f.picture_sizes }
                .maxBy { it.width.toLong() * it.height }
            cam.setPictureSize(photo.width, photo.height)
            val view = f.preview_sizes.filter { is43(it) && it.width <= 1600 }.ifEmpty { f.preview_sizes }
                .maxBy { it.width.toLong() * it.height }
            cam.setPreviewSize(view.width, view.height)
            cam.setPreviewTexture(preview)
            cam.setFocusValue("focus_mode_continuous_picture")
            cam.startPreview()
            controls(cam, f)
        } catch (e: Throwable) {
            toast("Mode Pro gagal: " + e.javaClass.simpleName)
        }
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        setPadding(32, 16, 32, 0)
    }

    private fun slider(name: String, onChange: (Float) -> String) {
        val title = label("$name: Auto")
        panel.addView(title)
        panel.addView(SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, p: Int, user: Boolean) {
                    if (user) title.text = "$name: " + onChange(p / 1000f)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        })
    }

    private fun controls(cam: CameraController2, f: CameraController.CameraFeatures) {
        panel.removeAllViews()
        panel.addView(Button(this).apply {
            text = "Jepret"
            setOnClickListener { shoot() }
        }, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        if (f.supports_iso_range) {
            slider("ISO") {
                val iso = f.min_iso + ((f.max_iso - f.min_iso) * it).toInt()
                cam.setManualISO(true, iso)
                iso.toString()
            }
        }
        if (f.supports_iso_range && f.supports_exposure_time) {
            slider("Shutter (aktif bila ISO manual)") {
                val max = minOf(f.max_exposure_time, 500_000_000L).toDouble()
                val min = f.min_exposure_time.toDouble()
                val time = (min * (max / min).pow(it.toDouble())).toLong()
                cam.setExposureTime(time)
                "1/" + (1e9 / time).toInt().coerceAtLeast(2) + " dtk"
            }
        }
        if (f.minimum_focus_distance > 0f) {
            slider("Fokus (kanan = dekat)") {
                cam.setFocusValue("focus_mode_manual2")
                cam.setFocusDistance(f.minimum_focus_distance * it)
                "Manual"
            }
        }
        panel.addView(Button(this).apply {
            text = "Kembali ke Auto"
            setOnClickListener {
                cam.setManualISO(false, 0)
                cam.setFocusValue("focus_mode_continuous_picture")
                controls(cam, f)
            }
        })
    }

    private fun shoot() {
        val cam = camera ?: return
        if (busy) return
        busy = true
        cam.setRotation(cam.cameraOrientation)
        cam.takePicture(object : CameraController.PictureCallback {
            override fun onStarted() {}
            override fun onCompleted() {
                busy = false
                runOnUiThread { try { camera?.startPreview() } catch (e: Throwable) { toast("Preview gagal") } }
            }
            override fun onPictureTaken(data: ByteArray) = save(data)
            override fun onRawPictureTaken(raw_image: RawImage) {}
            override fun onBurstPictureTaken(images: MutableList<ByteArray>) {}
            override fun onRawBurstPictureTaken(raw_images: MutableList<RawImage>) {}
            override fun imageQueueWouldBlock(n_raw: Int, n_jpegs: Int) = false
            override fun onFrontScreenTurnOn() {}
        }) { busy = false; toast("Gagal memotret") }
    }

    private fun save(raw: ByteArray) {
        val app = applicationContext
        kotlin.concurrent.thread {
            val id = SaveNotice.start(app)
            var saved: android.net.Uri? = null
            try {
                val data = GlassMark.apply(raw)
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "IMG_" + System.currentTimeMillis() + ".jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (android.os.Build.VERSION.SDK_INT >= 29) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/Camera")
                    }
                }
                val uri = app.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)!!
                app.contentResolver.openOutputStream(uri)!!.use { it.write(data) }
                saved = uri
            } catch (e: Throwable) {
                toast("Gagal menyimpan foto")
            }
            SaveNotice.done(app, id, saved)
        }
    }
}
