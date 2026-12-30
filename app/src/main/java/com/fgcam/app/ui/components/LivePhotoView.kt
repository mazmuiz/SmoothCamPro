package com.fgcam.app.ui.components

import android.net.Uri
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/** Still-photo surface that plays its companion MP4 while the user presses and holds. */
@Composable
fun LivePhotoView(
    photoUri: Uri,
    motionVideoUri: Uri?,
    modifier: Modifier = Modifier,
    onPlaybackChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    val player = remember(motionVideoUri) {
        motionVideoUri?.let {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(it))
                repeatMode = ExoPlayer.REPEAT_MODE_ONE
                prepare()
                playWhenReady = false
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }
    Box(
        modifier = modifier.pointerInput(player) {
            detectTapGestures(
                onPress = {
                    if (player != null) {
                        playing = true
                        onPlaybackChanged(true)
                        player.seekTo(0)
                        player.play()
                        tryAwaitRelease()
                        player.pause()
                        playing = false
                        onPlaybackChanged(false)
                    }
                }
            )
        }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                    // A still thumbnail is provided by the host/gallery behind this view.
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { it.player = player }
        )
    }
}
