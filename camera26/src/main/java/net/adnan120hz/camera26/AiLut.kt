package net.adnan120hz.camera26

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.channels.FileChannel
import java.nio.ByteBuffer
import java.nio.ByteOrder

private class Ai(val label: String, val file: String, val size: Int, val kind: String, val scale: Int = 1)

private val MODELS = listOf(
    Ai("Mode malam (Zero-DCE)", "zerodce_512_fp16", 512, "delta"),
    Ai("Anti blur gerak", "motion_deblur_small_256", 256, "delta"),
    Ai("Bersihkan moire/noda (MFDNet)", "mfdnet_float16", 256, "delta"),
    Ai("Pertajam detail (VDSR)", "vdsr_256_fp16", 256, "luma"),
    Ai("Perbesar 4x (QuickSRNet)", "quicksrnet_small", 128, "sr", 4),
    Ai("Perbesar 2x (ABPN)", "sr_abpn_x2_quant", 128, "sr", 2),
    Ai("Blur latar orang (DeepLab)", "segmentation_2", 257, "deeplab"),
    Ai("Blur latar orang (DeepLab v3+ baru)", "deeplabv3plus_mobilenet_edgetpuv2_xs_fused_quant", 512, "deeplab_idx"),
    Ai("Blur latar objek (U2Net)", "u2net", 320, "mask"),
    Ai("Kenali objek (EfficientNet)", "efficientnet_lite0_uint8", 224, "class"),
    Ai("Kenali objek (MobileNet V1)", "mobilenet_v1_224_quant", 224, "class")
)

object AiLut {
    const val NO_SUPPORT = "Perangkat tidak mendukung AI ini"
    fun prefs(c: Context) = c.getSharedPreferences("ai_lut", Context.MODE_PRIVATE)
    fun lutDir(c: Context) = File(c.filesDir, "luts").apply { mkdirs(); FilterGrade.install(this); installAssetLuts(c, this) }

    private fun installAssetLuts(c: Context, dir: File) {
        c.assets.list("luts").orEmpty().forEach { name ->
            val out = File(dir, name)
            if (!out.exists()) c.assets.open("luts/$name").use { i -> out.outputStream().use { i.copyTo(it) } }
        }
    }
    fun selected(c: Context): Set<String> = prefs(c).getStringSet("ais", null)?.toSet() ?: emptySet()
    fun hdr(c: Context) = prefs(c).getBoolean("hdr", false)
    /** Automatic post-capture enhancement is enabled by default. */
    fun strength(c: Context) = prefs(c).getFloat("lut_strength", 1f)
    fun liveHalfMs(c: Context): Long = prefs(c).getInt("live_half", 1500).toLong()
    fun liveAudio(c: Context) = prefs(c).getBoolean("live_audio", true)
    fun liveDefault(c: Context) = prefs(c).getBoolean("live_default", false)
    fun sharpTajam(c: Context) = prefs(c).getBoolean("sharp_tajam", false)
    fun blinks(c: Context) = prefs(c).getInt("blink", 1)
    fun blinkMs(c: Context) = prefs(c).getInt("blink_ms", 90).toLong()
    fun autoEnabled(c: Context) = prefs(c).getBoolean("auto_ai", true)
    fun active(c: Context) = selected(c).isNotEmpty() || autoEnabled(c) || prefs(c).getString("lut", null) != null

    /**
     * Select a conservative enhancement only when the captured image is genuinely dark.
     * The tiny 64x64 luminance probe avoids running a neural model on every daylight photo.
     */
    private fun isLowLight(src: Bitmap): Boolean {
        if (src.width < 2 || src.height < 2) return false
        val w = 64
        val h = 64
        val probe = Bitmap.createScaledBitmap(src, w, h, true)
        val px = IntArray(w * h)
        probe.getPixels(px, 0, w, 0, 0, w, h)
        var sum = 0L
        var dark = 0
        for (p in px) {
            val y = (77 * (p shr 16 and 255) + 150 * (p shr 8 and 255) + 29 * (p and 255)) shr 8
            sum += y
            if (y < 72) dark++
        }
        if (probe !== src && !probe.isRecycled) probe.recycle()
        val mean = sum.toFloat() / (px.size * 255f)
        val darkRatio = dark.toFloat() / px.size
        return mean < 0.34f && darkRatio > 0.35f
    }

    fun apply(c: Context, src: Bitmap): Pair<Bitmap, String?> {
        var out = src
        var note: String? = null
        val manuallySelected = selected(c)
        val autoSelected = manuallySelected.isEmpty() && autoEnabled(c) && isLowLight(src)
        val on = if (autoSelected) setOf("zerodce_512_fp16") else manuallySelected
        val notes = mutableListOf<String>()
        if (autoSelected) notes.add("AI cahaya rendah otomatis")
        // Filter dulu, perbesaran terakhir supaya tidak memproses gambar raksasa.
        for (m in MODELS.filter { it.file in on }.sortedBy { it.kind == "sr" }) {
            try {
                open(c, m).use { tf ->
                    when (m.kind) {
                        "sr" -> out = upscale(tf, m, out)
                        "class" -> notes.add("Objek: " + classify(c, tf, m, out))
                        else -> out = filter(tf, m, out)
                    }
                }
            } catch (e: Throwable) { notes.add("Gagal: " + m.label) }
        }
        if (notes.isNotEmpty()) note = notes.joinToString(", ")
        prefs(c).getString("lut", null)?.let { name ->
            try { out = lut(File(lutDir(c), name), out, strength(c)) } catch (e: Throwable) { note = "LUT gagal dipakai" }
        }
        return out to note
    }

    private fun open(c: Context, m: Ai): Interpreter {
        // Model dipetakan langsung dari APK supaya model besar tidak memenuhi RAM.
        val buf = c.assets.openFd(m.file + ".tflite").use { fd ->
            FileInputStream(fd.fileDescriptor).use {
                it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            }
        }
        val tf = Interpreter(buf, Interpreter.Options().setNumThreads(4))
        val ch = if (m.kind == "luma") 1 else 3
        tf.resizeInput(0, intArrayOf(1, m.size, m.size, ch))
        tf.allocateTensors()
        return tf
    }

    private fun buffer(n: Int) = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    private fun isByte(tf: Interpreter) = tf.getInputTensor(0).dataType() == org.tensorflow.lite.DataType.UINT8

    private fun run(tf: Interpreter, m: Ai, px: IntArray): ByteBuffer {
        val input = buffer(tf.getInputTensor(0).numBytes())
        for (p in px) {
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            if (m.kind == "luma") input.putFloat((0.299f * r + 0.587f * g + 0.114f * b) / 255f)
            else if (m.kind == "depth") {
                input.putFloat((r / 255f - 0.485f) / 0.229f)
                input.putFloat((g / 255f - 0.456f) / 0.224f)
                input.putFloat((b / 255f - 0.406f) / 0.225f)
            } else for (v in intArrayOf(r, g, b)) when {
                m.kind == "deeplab_idx" -> input.put((v - 128).toByte())
                isByte(tf) -> input.put(v.toByte())
                m.kind == "deeplab" -> input.putFloat(v / 127.5f - 1f)
                else -> input.putFloat(v / 255f)
            }
        }
        input.rewind()
        val output = buffer(tf.getOutputTensor(0).numBytes())
        tf.run(input, output)
        output.rewind()
        return output
    }

    private fun pixels(b: Bitmap, s: Int): IntArray {
        val small = Bitmap.createScaledBitmap(b, s, s, true)
        return IntArray(s * s).also { small.getPixels(it, 0, s, 0, 0, s, s) }
    }

    private fun clamp(v: Float) = v.toInt().coerceIn(0, 255)
    private fun rgb(r: Float, g: Float, b: Float) = -0x1000000 or (clamp(r) shl 16) or (clamp(g) shl 8) or clamp(b)

    // The model runs small; only its change (or mask) is scaled back, so photo resolution stays.
    private fun filter(tf: Interpreter, m: Ai, src: Bitmap): Bitmap {
        val s = m.size
        val px = pixels(src, s)
        val o = run(tf, m, px).asFloatBuffer()
        val ch = if (m.kind == "delta") 3 else 1
        val map = FloatArray(s * s * ch)
        when (m.kind) {
            "delta" -> for (i in map.indices) map[i] = o.get(i) * 255f - (px[i / 3] shr (16 - 8 * (i % 3)) and 255)
            "luma" -> for (i in map.indices) {
                val p = px[i]
                map[i] = o.get(i) * 255f - (0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255))
            }
            "deeplab_idx" -> for (i in map.indices) {
                map[i] = if (o.get(i).toInt() == 15) 1f else 0f
            }
            "deeplab" -> for (i in map.indices) {
                var best = 0
                for (k in 1 until 21) if (o.get(i * 21 + k) > o.get(i * 21 + best)) best = k
                map[i] = if (best == 15) 1f else 0f
            }
            "depth" -> {
                var lo = Float.MAX_VALUE; var hi = -Float.MAX_VALUE
                for (i in map.indices) { val d = o.get(i); lo = minOf(lo, d); hi = maxOf(hi, d) }
                val span = maxOf(hi - lo, 1e-6f)
                // Nilai besar = dekat kamera, jadi tetap tajam.
                for (i in map.indices) map[i] = (((o.get(i) - lo) / span - 0.35f) / 0.3f).coerceIn(0f, 1f)
            }
            else -> for (i in map.indices) map[i] = o.get(i).coerceIn(0f, 1f)
        }
        val mask = m.kind == "deeplab" || m.kind == "deeplab_idx" || m.kind == "mask" || m.kind == "depth"
        val blur = if (mask) Bitmap.createScaledBitmap(
            Bitmap.createScaledBitmap(src, src.width / 16, src.height / 16, true), src.width, src.height, true
        ) else null
        val w = src.width
        val out = Bitmap.createBitmap(w, src.height, Bitmap.Config.ARGB_8888)
        val row = IntArray(w); val soft = IntArray(w); val v = FloatArray(3)
        for (y in 0 until src.height) {
            src.getPixels(row, 0, w, 0, y, w, 1)
            blur?.getPixels(soft, 0, w, 0, y, w, 1)
            val fy = y * (s - 1f) / (src.height - 1)
            val y0 = fy.toInt(); val y1 = minOf(y0 + 1, s - 1); val dy = fy - y0
            for (x in 0 until w) {
                val fx = x * (s - 1f) / (w - 1)
                val x0 = fx.toInt(); val x1 = minOf(x0 + 1, s - 1); val dx = fx - x0
                for (k in 0 until ch) {
                    val top = map[(y0 * s + x0) * ch + k] * (1 - dx) + map[(y0 * s + x1) * ch + k] * dx
                    val bot = map[(y1 * s + x0) * ch + k] * (1 - dx) + map[(y1 * s + x1) * ch + k] * dx
                    v[k] = top * (1 - dy) + bot * dy
                }
                val p = row[x]
                val r = (p shr 16 and 255).toFloat(); val g = (p shr 8 and 255).toFloat(); val b = (p and 255).toFloat()
                row[x] = if (mask) {
                    val q = soft[x]; val a = v[0]; val n = 1 - a
                    rgb(r * a + (q shr 16 and 255) * n, g * a + (q shr 8 and 255) * n, b * a + (q and 255) * n)
                } else if (ch == 3) rgb(r + v[0], g + v[1], b + v[2])
                else rgb(r + v[0], g + v[0], b + v[0])
            }
            out.setPixels(row, 0, w, 0, y, w, 1)
        }
        return out
    }

    // Tiled super resolution; input is capped so the result fits in memory.
    private fun upscale(tf: Interpreter, m: Ai, src: Bitmap): Bitmap {
        val s = m.size; val k = m.scale
        val cap = if (k == 4) 768 else 1536
        if (maxOf(src.width, src.height) > cap) return src // jangan kecilkan foto yang sudah besar
        val f = minOf(1f, cap.toFloat() / maxOf(src.width, src.height))
        val input = Bitmap.createScaledBitmap(src, (src.width * f).toInt(), (src.height * f).toInt(), true)
        val out = Bitmap.createBitmap(input.width * k, input.height * k, Bitmap.Config.ARGB_8888)
        val tile = IntArray(s * s); val big = IntArray(s * k * s * k)
        for (ty in 0 until input.height step s) for (tx in 0 until input.width step s) {
            for (y in 0 until s) for (x in 0 until s)
                tile[y * s + x] = input.getPixel(minOf(tx + x, input.width - 1), minOf(ty + y, input.height - 1))
            val o = run(tf, m, tile)
            if (isByte(tf)) for (i in big.indices) big[i] = rgb(
                (o.get().toInt() and 255).toFloat(), (o.get().toInt() and 255).toFloat(), (o.get().toInt() and 255).toFloat())
            else for (i in big.indices) big[i] = rgb(o.float * 255, o.float * 255, o.float * 255)
            out.setPixels(big, 0, s * k, tx * k, ty * k,
                minOf(s * k, out.width - tx * k), minOf(s * k, out.height - ty * k))
        }
        return out
    }

    private fun classify(c: Context, tf: Interpreter, m: Ai, src: Bitmap): String {
        val o = run(tf, m, pixels(src, m.size))
        var best = 0
        val count = tf.getOutputTensor(0).shape()[1]
        for (i in 1 until count) if ((o.get(i).toInt() and 255) > (o.get(best).toInt() and 255)) best = i
        return c.assets.open(if (count == 1001) "labels_mobilenet.txt" else "labels.txt").bufferedReader().use { it.readLines()[best] }
    }

    fun supported(c: Context, file: String): Boolean = try {
        val m = MODELS.first { it.file == file }
        open(c, m).use { run(it, m, IntArray(m.size * m.size)) }
        true
    } catch (e: Throwable) { false }

    private fun parse(text: String): Pair<Int, FloatArray> {
        var n = 0
        val data = ArrayList<Float>()
        for (line in text.lineSequence().map { it.trim() }) {
            val t = line.split(Regex("\\s+"))
            if (t[0] == "LUT_3D_SIZE") n = t[1].toInt()
            else if (t.size == 3 && t[0].toFloatOrNull() != null) t.forEach { data.add(it.toFloat()) }
        }
        require(n in 2..65 && data.size == n * n * n * 3)
        return n to data.toFloatArray()
    }

    fun import(c: Context, uri: Uri): String? = try {
        var name = "lut.cube"
        c.contentResolver.query(uri, arrayOf("_display_name"), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0)
        }
        val text = c.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
        parse(text)
        File(lutDir(c), name).writeText(text)
        name
    } catch (e: Throwable) { null }

    private fun lut(file: File, src: Bitmap, strength: Float): Bitmap {
        val (n, d) = parse(file.readText())
        val w = src.width
        val out = Bitmap.createBitmap(w, src.height, Bitmap.Config.ARGB_8888)
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        (0 until cores).map { t -> kotlin.concurrent.thread {
        val row = IntArray(w); val c = FloatArray(3)
        for (y in t until src.height step cores) {
            src.getPixels(row, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val p = row[x]
                val r = (p shr 16 and 255) * (n - 1) / 255f
                val g = (p shr 8 and 255) * (n - 1) / 255f
                val b = (p and 255) * (n - 1) / 255f
                c.fill(0f)
                for (i in 0..7) {
                    val ri = minOf(r.toInt() + (i and 1), n - 1)
                    val gi = minOf(g.toInt() + (i shr 1 and 1), n - 1)
                    val bi = minOf(b.toInt() + (i shr 2), n - 1)
                    val wr = r - r.toInt(); val wg = g - g.toInt(); val wb = b - b.toInt()
                    val wt = (if (i and 1 == 1) wr else 1 - wr) * (if (i and 2 == 2) wg else 1 - wg) *
                        (if (i and 4 == 4) wb else 1 - wb)
                    for (k in 0..2) c[k] += wt * d[((bi * n + gi) * n + ri) * 3 + k]
                }
                // Campur hasil LUT dengan foto asli sesuai kekuatan (0..1).
                val s = strength.coerceIn(0f, 1f)
                val or = (p shr 16 and 255).toFloat(); val og = (p shr 8 and 255).toFloat(); val ob = (p and 255).toFloat()
                row[x] = rgb(or * (1 - s) + c[0] * 255 * s, og * (1 - s) + c[1] * 255 * s, ob * (1 - s) + c[2] * 255 * s)
            }
            out.setPixels(row, 0, w, 0, y, w, 1)
        }
        } }.forEach { it.join() }
        return out
    }
}

/** Satu baris pilihan dengan tanda centang biru di kanan (gaya iOS). */
@Composable
fun SheetRow(label: String, on: Boolean, click: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = if (on) 0.12f else 0.05f))
            .clickable { click() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (on) Text("\u2713", color = IosBlue, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    }
}

/** Panel HDR: satu saklar, dipanggil dari tile HDR. */
@Composable
fun HdrSheet() {
    val c = LocalContext.current
    var hdr by remember { mutableStateOf(AiLut.hdr(c)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetRow("HDR Ultra (3 jepretan, tahan diam)", hdr) {
            hdr = !hdr
            AiLut.prefs(c).edit().putBoolean("hdr", hdr).apply()
        }
        Text("KEJERNIHAN", color = Color.Gray, fontSize = 12.sp)
        var tajam by remember { mutableStateOf(AiLut.sharpTajam(c)) }
        SheetRow("Halus (kurangi noise)", !tajam) {
            tajam = false
            AiLut.prefs(c).edit().putBoolean("sharp_tajam", false).apply()
        }
        SheetRow("Tajam (tepi lebih tegas)", tajam) {
            tajam = true
            AiLut.prefs(c).edit().putBoolean("sharp_tajam", true).apply()
        }
        Text(
            "Saat HDR aktif, foto diambil 3 kali lalu digabung. Mode Video tidak terpengaruh.",
            color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp
        )
    }
}

@Composable
private fun BlinkSpeedRows() {
    val c = LocalContext.current
    var ms by remember { mutableStateOf(AiLut.blinkMs(c).toInt()) }
    Text("KECEPATAN KEDIP", color = Color.Gray, fontSize = 12.sp)
    listOf(50 to "Cepat", 90 to "Normal", 160 to "Lambat").forEach { (v, label) ->
        SheetRow(label, ms == v) {
            ms = v
            AiLut.prefs(c).edit().putInt("blink_ms", v).apply()
        }
    }
}

/** Panel kilatan rana: 1x atau 2x kedip. */
@Composable
fun BlinkSheet() {
    val c = LocalContext.current
    var blink by remember { mutableStateOf(AiLut.blinks(c)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1 to "Kedip 1x", 2 to "Kedip 2x").forEach { (n, label) ->
            SheetRow(label, blink == n) {
                blink = n
                AiLut.prefs(c).edit().putInt("blink", n).apply()
            }
        }
        BlinkSpeedRows()
    }
}

/** Panel AI: daftar model yang tersedia, bisa dinyalakan satu per satu. */
@Composable
fun AiModelsSheet() {
    val c = LocalContext.current
    val p = AiLut.prefs(c)
    var ais by remember { mutableStateOf(AiLut.selected(c)) }
    fun saveAis(v: Set<String>) { ais = v; p.edit().putStringSet("ais", v).apply() }
    fun toast(s: String) = Toast.makeText(c, s, Toast.LENGTH_SHORT).show()
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetRow("Tanpa model manual", ais.isEmpty()) { saveAis(emptySet()) }
        MODELS.forEach { m ->
            SheetRow(m.label, m.file in ais) {
                if (m.file in ais) saveAis(ais - m.file)
                else {
                    toast("Mengecek AI…")
                    Thread {
                        val ok = AiLut.supported(c.applicationContext, m.file)
                        Handler(Looper.getMainLooper()).post {
                            if (ok) {
                                // Hanya satu model perbesaran yang boleh aktif.
                                val keep = if (m.kind == "sr")
                                    ais.filter { f -> MODELS.none { it.file == f && it.kind == "sr" } }.toSet()
                                else ais
                                saveAis(keep + m.file); toast("AI aktif")
                            } else toast(AiLut.NO_SUPPORT)
                        }
                    }.start()
                }
            }
        }
    }
}

/** Panel pengaturan Foto Live: nyala saat dibuka, suara, dan durasi klip. */
@Composable
fun LiveSheet(state: CameraState) {
    val c = LocalContext.current
    val p = AiLut.prefs(c)
    var def by remember { mutableStateOf(AiLut.liveDefault(c)) }
    var aud by remember { mutableStateOf(AiLut.liveAudio(c)) }
    var half by remember { mutableStateOf(AiLut.liveHalfMs(c)) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetRow("Foto Live", state.liveOn) {
            state.liveOn = !state.liveOn
        }
        SheetRow("Nyalakan saat aplikasi dibuka", def) {
            def = !def; p.edit().putBoolean("live_default", def).apply()
        }
        SheetRow("Rekam suara", aud) {
            aud = !aud; p.edit().putBoolean("live_audio", aud).apply()
        }
        Text("KILATAN RANA", color = Color.Gray, fontSize = 12.sp)
        val blinkNow = remember { mutableStateOf(AiLut.blinks(c)) }
        listOf(1 to "Kedip 1x", 2 to "Kedip 2x").forEach { (n, label) ->
            SheetRow(label, blinkNow.value == n) {
                blinkNow.value = n
                p.edit().putInt("blink", n).apply()
            }
        }
        BlinkSpeedRows()
        Text("DURASI KLIP", color = Color.Gray, fontSize = 12.sp)
        listOf(1000L to "2 detik", 1500L to "3 detik", 2000L to "4 detik").forEach { (ms, label) ->
            SheetRow(label, half == ms) {
                half = ms; p.edit().putInt("live_half", ms.toInt()).apply()
            }
        }
    }
}
