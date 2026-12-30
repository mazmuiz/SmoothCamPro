package com.fgcam.app.ui.screen

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.fgcam.app.ui.components.GlassButton
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.theme.*

/**
 * Layar izin gaya iOS 13: judul besar, daftar berkelompok, dan tombol di bawah.
 * Logika izin tidak berubah dari versi sebelumnya.
 */
@Composable
fun PermissionScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val media = when {
        Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        Build.VERSION.SDK_INT >= 29 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
    val steps = listOf(
        "KAMERA" to arrayOf(Manifest.permission.CAMERA),
        "MIKROFON" to arrayOf(Manifest.permission.RECORD_AUDIO),
        "MEDIA" to media
    )
    var refresh by remember { mutableStateOf(0) }
    var blocked by remember { mutableStateOf(setOf<String>()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val activity = context as? Activity
        val permanentlyDenied = result.filter { (name, ok) ->
            !ok && activity?.shouldShowRequestPermissionRationale(name) == false
        }.keys
        if (permanentlyDenied.isNotEmpty()) {
            blocked = blocked + steps.filter { (_, list) -> list.any { it in permanentlyDenied } }.map { it.first }
        }
        refresh++
    }
    fun isGranted(permission: String): Boolean =
        refresh >= 0 && ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun granted(list: Array<String>): Boolean = list.all { isGranted(it) }

    val pending = steps.firstOrNull { !granted(it.second) }
    val all = steps.all { granted(it.second) }
    val missingAll = steps.flatMap { it.second.toList() }.distinct().filter { !isGranted(it) }.toTypedArray()

    Box(Modifier.fillMaxSize().background(FgCamBackground).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .padding(bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Judul besar ala iOS (large title)
            Text("Izin", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = FgCamTextPrimary)
            Text(
                "GoCam memerlukan izin berikut agar kamera, mikrofon, dan galeri dapat berfungsi.",
                style = FgCamTypography.labelMedium,
                color = FgCamTextSecondary
            )

            // Daftar berkelompok (inset grouped list)
            Column(Modifier.fillMaxWidth().liquidGlass(cornerRadius = 14.dp)) {
                steps.forEachIndexed { index, (name, list) ->
                    val done = granted(list)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape)
                                .background(if (done) FgCamSuccess else Color(0x33FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (done) "✓" else "${index + 1}", style = FgCamTypography.labelSmall, color = com.fgcam.app.ui.theme.FgCamTextPrimary)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(
                                name.lowercase().replaceFirstChar { it.uppercase() },
                                style = FgCamTypography.titleSmall,
                                color = FgCamTextPrimary
                            )
                            Text(
                                when {
                                    done -> "Diizinkan"
                                    name in blocked -> "Ditolak permanen. Buka Pengaturan untuk mengizinkan."
                                    else -> "Belum diizinkan"
                                },
                                style = FgCamTypography.labelSmall,
                                color = FgCamTextSecondary
                            )
                        }
                    }
                    if (index < steps.lastIndex) {
                        // Pemisah hairline, dimulai setelah ikon (seperti iOS)
                        Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(0.5.dp).background(Color(0x26FFFFFF)))
                    }
                }
            }
        }

        // Tombol aksi di bagian bawah layar (mudah dijangkau satu tangan)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (missingAll.isNotEmpty()) {
                GlassButton(
                    text = "Izinkan semua",
                    active = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    onClick = { launcher.launch(missingAll) }
                )
            }
            if (pending != null) {
                val (name, list) = pending
                val settings = name in blocked
                GlassButton(
                    text = if (settings) "Buka Pengaturan" else "Izinkan ${name.lowercase()}",
                    active = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    onClick = {
                        if (settings) {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                        } else {
                            launcher.launch(list)
                        }
                    }
                )
            }
            GlassButton(
                text = "Lanjutkan",
                active = all,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                onClick = { if (all) onFinish() }
            )
        }
    }
}
