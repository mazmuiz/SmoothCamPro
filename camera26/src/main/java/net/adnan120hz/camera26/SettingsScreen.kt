package net.adnan120hz.camera26

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SettingsBg = Color(0xFF080B12)
private val SettingsCard = Color(0x992B3542)

/**
 * In-app Settings & Info screen: camera preference(s), developer credit,
 * links and licensing — opened from the control sheet, per product spec.
 */
@Composable
fun CameraSettingsScreen(state: CameraState, onBack: () -> Unit) {
    val context = LocalContext.current
    val versionName = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (e: Throwable) {
            null
        }
    } ?: "2.0.0"

    fun openUrl(url: String) {
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Throwable) {
            state.toast = "Tidak ada aplikasi untuk membuka tautan"
        }
    }

    // Latar padat, menutupi layar di bawahnya agar tidak ada teks yang tembus.
    Box(Modifier.fillMaxSize().background(Color(0xFF07090E))) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "‹",
                    color = Color.White,
                    fontSize = 30.sp,
                    modifier = Modifier.clickable { onBack() }.padding(end = 14.dp)
                )
                Text("Tentang", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(22.dp))

            SettingsSectionTitle("APLIKASI")
            SettingsCardBox {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("NexaCam", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Aplikasi ini 100% gratis.",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp
                    )
                }
            }

            SettingsSectionTitle("DIBUAT OLEH")
            SettingsCardBox {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("IzyStory", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }

            SettingsSectionTitle("KONTAK RESMI")
            SettingsCardBox {
                SettingsLinkRow("TikTok", "@izy.story") { openUrl("https://www.tiktok.com/@izy.story") }
                SettingsDivider()
                SettingsLinkRow("Telegram", "@IzyStory") { openUrl("https://t.me/IzyStory") }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Jika ada yang menjual aplikasi ini, laporkan ke akun Telegram resmi di atas. " +
                    "Akun atau aplikasi selain itu adalah clone atau fake.",
                color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp
            )

            SettingsSectionTitle("LISENSI")
            SettingsCardBox {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        "Berlisensi GPL v3 atau lebih baru. Basis kode: camera26 (© Adnan.120hz). " +
                            "Kontrol kamera mode Pro dari Open Camera (© Mark Harman). " +
                            "Komponen: AndroidX CameraX, Jetpack Compose, Kotlin (Apache 2.0), " +
                            "ML Kit Selfie Segmentation (Google).",
                        color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp
                    )
                }
            }

            SettingsSectionTitle("VERSI")
            SettingsCardBox {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Versi", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(versionName, color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text,
        color = Color.White.copy(alpha = 0.45f),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun SettingsCardBox(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(GlassPanelBrush)
            .border(1.dp, GlassRim, RoundedCornerShape(22.dp))
    ) {
        content()
    }
}

@Composable
private fun SettingsDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.08f))
    )
}

@Composable
private fun SettingsLinkRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
        Text("  ›", color = Color.White.copy(alpha = 0.4f), fontSize = 16.sp)
    }
}
