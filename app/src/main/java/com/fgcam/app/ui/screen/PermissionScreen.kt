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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.fgcam.app.ui.components.GlassButton
import com.fgcam.app.ui.components.IrisEmblem
import com.fgcam.app.ui.components.liquidGlass
import com.fgcam.app.ui.theme.*

/** Timeline izin: tiap langkah punya tombol sendiri. */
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
    var asking by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val activity = context as? Activity
        val permanently = result.any { (name, ok) ->
            !ok && activity?.shouldShowRequestPermissionRationale(name) == false
        }
        if (permanently) blocked = blocked + asking
        refresh++
    }
    fun granted(list: Array<String>): Boolean =
        refresh >= 0 && list.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    val pending = steps.firstOrNull { !granted(it.second) }
    val all = steps.all { granted(it.second) }

    Box(Modifier.fillMaxSize().background(FgCamBackground).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).padding(bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IrisEmblem()
            Text("GFCAM PRO — OBSIDIAN IRIS", style = FgCamTypography.titleSmall, color = FgCamAccent)
            steps.forEachIndexed { index, (name, list) ->
                val done = granted(list)
                Column(
                    Modifier.fillMaxWidth().liquidGlass(activeGlow = !done).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        if (done) "✓  $name DIIZINKAN" else "STEP 0${index + 1}  •  $name",
                        style = FgCamTypography.labelMedium,
                        color = if (done) FgCamSuccess else FgCamTextPrimary
                    )
                    if (!done && name in blocked) {
                        Text(
                            "Izin ditolak permanen. Buka pengaturan untuk mengizinkannya.",
                            style = FgCamTypography.labelSmall,
                            color = FgCamTextSecondary
                        )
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
            if (pending != null) {
                val (name, list) = pending
                val settings = name in blocked
                GlassButton(
                    text = if (settings) "BUKA PENGATURAN" else "IZINKAN $name",
                    active = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    onClick = {
                        if (settings) {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)))
                        } else {
                            asking = name
                            launcher.launch(list)
                        }
                    }
                )
            }
            GlassButton(
                text = "FINISH SETUP",
                active = all,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                onClick = { if (all) onFinish() }
            )
        }
    }
}
