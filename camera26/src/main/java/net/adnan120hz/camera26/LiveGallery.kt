package net.adnan120hz.camera26

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private data class Photo(val uri: Uri, val live: Boolean)

@Composable
fun LiveGallery(onClose: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf<Photo?>(null) }
    val permission = if (android.os.Build.VERSION.SDK_INT >= 33) "android.permission.READ_MEDIA_IMAGES"
        else "android.permission.READ_EXTERNAL_STORAGE"
    var reload by remember { mutableStateOf(0) }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { reload++ }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (context.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(permission)
        }
    }
    val photos by produceState(emptyList<Photo>(), reload) {
        value = withContext(Dispatchers.IO) { loadPhotos(context) }
    }
    BackHandler { if (selected != null) selected = null else onClose() }

    Box(Modifier.fillMaxSize().background(GlassBackdropBrush).safeDrawingPadding()) {
        val photo = selected
        if (photo == null) {
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize().padding(top = 48.dp)) {
                items(photos) { item ->
                    Box(Modifier.aspectRatio(1f).padding(1.dp).clickable { selected = item }) {
                        Picture(item.uri, 320, ContentScale.Crop)
                        if (item.live) Text("LIVE", color = Color.White, modifier = Modifier.padding(4.dp))
                    }
                }
            }
            if (photos.isEmpty()) Text("Belum ada foto", color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else {
            Viewer(photo)
        }
        Text(
            "Galeri HP", color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .background(GlassPillBrush).border(1.dp, GlassRim, androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable { openSystemGallery(context, selected?.uri) }.padding(horizontal = 16.dp, vertical = 10.dp)
        )
        Text(
            "Tutup", color = Color.White,
            modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                .background(GlassPillBrush).border(1.dp, GlassRim, androidx.compose.foundation.shape.RoundedCornerShape(50))
                .clickable { if (selected != null) selected = null else onClose() }.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun Picture(uri: Uri, size: Int, scale: ContentScale) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) { decode(context, uri, size) }
    }
    bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = scale) }
}

@Composable
private fun Viewer(photo: Photo) {
    val context = LocalContext.current
    var pressed by remember { mutableStateOf(false) }
    val clip by produceState<File?>(null, photo.uri) {
        value = if (photo.live) withContext(Dispatchers.IO) { extractClip(context, photo.uri) } else null
    }
    Box(Modifier.fillMaxSize().pointerInput(photo.uri) {
        detectTapGestures(onPress = {
            pressed = true
            tryAwaitRelease()
            pressed = false
        })
    }) {
        Picture(photo.uri, 2048, ContentScale.Fit)
        val video = clip
        if (pressed && video != null) {
            AndroidView(
                factory = {
                    VideoView(it).apply {
                        setVideoPath(video.absolutePath)
                        setOnPreparedListener { player -> player.isLooping = true; start() }
                    }
                },
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (photo.live) {
            Text("Tahan untuk memutar", color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

private fun loadPhotos(context: Context): List<Photo> = runCatching {
    val list = mutableListOf<Photo>()
    val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    context.contentResolver.query(
        collection,
        arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME),
        null, null,
        "${MediaStore.Images.Media.DATE_ADDED} DESC"
    )?.use { c ->
        while (c.moveToNext() && list.size < 200) {
            list.add(Photo(ContentUris.withAppendedId(collection, c.getLong(0)), c.getString(1)?.endsWith("_MP.jpg") == true))
        }
    }
    list
}.getOrDefault(emptyList())

private fun decode(context: Context, uri: Uri, size: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / inSampleSize > size) inSampleSize *= 2
    }
    val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: return@runCatching null
    val degrees = context.contentResolver.openInputStream(uri)?.use {
        when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } ?: 0f
    if (degrees == 0f) bitmap else Bitmap.createBitmap(
        bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true
    )
}.getOrNull()

/** Video live ada di akhir file; panjangnya tercatat di XMP (MicroVideoOffset). */
private fun extractClip(context: Context, uri: Uri): File? = runCatching {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
    val head = String(bytes, 0, minOf(bytes.size, 131072), Charsets.ISO_8859_1)
    val length = Regex("MicroVideoOffset=\"(\\d+)\"").find(head)?.groupValues?.get(1)?.toInt()
        ?: return@runCatching null
    File(context.cacheDir, "gallery_live.mp4").apply {
        outputStream().use { it.write(bytes, bytes.size - length, length) }
    }
}.getOrNull()

/** Buka foto terpilih, atau aplikasi galeri bawaan bila belum memilih. */
private fun openSystemGallery(context: Context, uri: Uri?) {
    val intent = if (uri != null) {
        android.content.Intent(android.content.Intent.ACTION_VIEW)
            .setDataAndType(uri, "image/*")
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    } else {
        android.content.Intent.makeMainSelectorActivity(
            android.content.Intent.ACTION_MAIN, android.content.Intent.CATEGORY_APP_GALLERY
        )
    }
    runCatching { context.startActivity(intent) }.onFailure {
        android.widget.Toast.makeText(context, "Galeri HP tidak ditemukan", android.widget.Toast.LENGTH_SHORT).show()
    }
}
