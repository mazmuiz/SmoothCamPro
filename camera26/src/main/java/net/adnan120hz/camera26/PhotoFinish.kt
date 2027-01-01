package net.adnan120hz.camera26

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

/** Notifikasi "menyimpan" lalu "tersimpan" untuk tiap foto. */
object SaveNotice {
    private const val CHANNEL = "save_photo"
    private val ids = AtomicInteger(100)

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java).apply {
        createNotificationChannel(NotificationChannel(CHANNEL, "Penyimpanan foto", NotificationManager.IMPORTANCE_LOW))
    }

    private fun builder(c: Context, title: String) = Notification.Builder(c, CHANNEL)
        .setSmallIcon(android.R.drawable.ic_menu_camera)
        .setContentTitle(title)

    fun start(c: Context, video: Boolean = false): Int {
        val id = ids.incrementAndGet()
        manager(c).notify(id, builder(c, if (video) "Menyimpan video\u2026" else "Menyimpan foto\u2026").setProgress(0, 0, true).setOngoing(true).build())
        return id
    }

    fun done(c: Context, id: Int, uri: Uri?, video: Boolean = false) {
        val kind = if (video) "Video" else "Foto"
        val b = builder(c, if (uri != null) "$kind tersimpan" else "Gagal menyimpan ${kind.lowercase()}").setAutoCancel(true)
        if (uri != null) {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (video) "video/mp4" else "image/jpeg")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            b.setContentText("Ketuk untuk melihat")
            b.setContentIntent(PendingIntent.getActivity(c, id, view, PendingIntent.FLAG_IMMUTABLE))
        }
        manager(c).notify(id, b.build())
    }
}

/** Watermark kaca bening di kiri bawah foto. */
object GlassMark {
    fun apply(jpeg: ByteArray): ByteArray = try {
        val degrees = when (ExifInterface(ByteArrayInputStream(jpeg))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            6 -> 90f
            3 -> 180f
            8 -> 270f
            else -> 0f
        }
        val options = BitmapFactory.Options().apply { inMutable = true }
        var bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options)!!
        if (degrees != 0f) {
            val m = Matrix().apply { postRotate(degrees) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        if (!bmp.isMutable) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)
        draw(bmp)
        ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 97, it) }.toByteArray()
    } catch (e: Throwable) {
        jpeg // foto asli tetap disimpan
    }

    private fun draw(bmp: Bitmap) {
        val u = minOf(bmp.width, bmp.height) / 100f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 3.6f * u
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(u * 0.5f, 0f, u * 0.2f, 0x66000000)
        }
        val label = "Shot by IzyStory"
        val w = (text.measureText(label) + 7 * u).toInt()
        val h = (8 * u).toInt()
        val left = (4 * u).toInt()
        val top = bmp.height - h - left
        val box = RectF(left.toFloat(), top.toFloat(), (left + w).toFloat(), (top + h).toFloat())
        val path = Path().apply { addRoundRect(box, h / 2f, h / 2f, Path.Direction.CW) }
        // Latar di balik kaca dikaburkan.
        val crop = Bitmap.createBitmap(bmp, left, top, w, h)
        val small = Bitmap.createScaledBitmap(crop, maxOf(w / 24, 1), maxOf(h / 24, 1), true)
        val canvas = Canvas(bmp)
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(small, null, box, paint)
        paint.shader = LinearGradient(box.left, box.top, box.left, box.bottom,
            0x55FFFFFF, 0x18FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawRect(box, paint)
        canvas.restore()
        paint.shader = LinearGradient(box.left, box.top, box.right, box.bottom,
            intArrayOf(0xCCFFFFFF.toInt(), 0x22FFFFFF, 0x99FFFFFF.toInt()), null, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = u * 0.25f
        canvas.drawPath(path, paint)
        canvas.drawText(label, box.left + 3.5f * u, box.centerY() - (text.ascent() + text.descent()) / 2, text)
    }
}
