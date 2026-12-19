package com.example.ui.components

import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private val VIDEO_SPEED_STEPS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

private object VideoPlaybackPositionStore {
    private val positions = mutableMapOf<String, Int>()
    fun save(path: String, positionMs: Int) {
        if (positionMs > 1000) positions[path] = positionMs
    }
    fun get(path: String): Int = positions[path] ?: 0
}

@Composable
fun NativeVideoPlayerSurface(
    videoPath: String,
    modifier: Modifier = Modifier,
    onControlsVisibilityChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val videoUri = remember(videoPath) {
        when {
            videoPath.startsWith("content://") || videoPath.startsWith("file://") -> Uri.parse(videoPath)
            else -> Uri.fromFile(File(videoPath))
        }
    }

    var isPlaying by remember(videoPath) { mutableStateOf(true) }
    var isPrepared by remember(videoPath) { mutableStateOf(false) }
    var isMuted by remember(videoPath) { mutableStateOf(false) }
    var isLooping by remember(videoPath) { mutableStateOf(false) }
    var speedIndex by remember(videoPath) { mutableIntStateOf(1) } // 1.0x
    var durationMs by remember(videoPath) { mutableIntStateOf(0) }
    var positionMs by remember(videoPath) { mutableIntStateOf(0) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }
    var showControls by remember { mutableStateOf(true) }
    var errorMessage by remember(videoPath) { mutableStateOf<String?>(null) }

    var mediaPlayerRef by remember(videoPath) { mutableStateOf<MediaPlayer?>(null) }
    var videoViewRef by remember(videoPath) { mutableStateOf<VideoView?>(null) }

    val applySpeedAndAudio = remember {
        { mp: MediaPlayer?, muted: Boolean, looping: Boolean, speed: Float ->
            if (mp != null) {
                runCatching {
                    val vol = if (muted) 0f else 1f
                    mp.setVolume(vol, vol)
                    mp.isLooping = looping
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        val params: PlaybackParams = mp.playbackParams
                        params.speed = speed
                        mp.playbackParams = params
                    }
                }
            }
        }
    }

    LaunchedEffect(videoViewRef, isPlaying, isPrepared, isSeeking) {
        while (isPrepared && !isSeeking) {
            val view = videoViewRef
            if (view != null) {
                val pos = runCatching { view.currentPosition }.getOrDefault(0)
                positionMs = pos
                if (durationMs > 0) {
                    seekFraction = (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                }
                VideoPlaybackPositionStore.save(videoPath, pos)
            }
            delay(250L)
        }
    }

    DisposableEffect(lifecycleOwner, videoPath) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    videoViewRef?.let { vv ->
                        VideoPlaybackPositionStore.save(videoPath, runCatching { vv.currentPosition }.getOrDefault(0))
                        if (vv.isPlaying) {
                            vv.pause()
                            isPlaying = false
                        }
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    runCatching { videoViewRef?.stopPlayback() }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            videoViewRef?.let { vv ->
                VideoPlaybackPositionStore.save(videoPath, runCatching { vv.currentPosition }.getOrDefault(0))
                runCatching { vv.stopPlayback() }
            }
            mediaPlayerRef = null
            videoViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                showControls = !showControls
                onControlsVisibilityChanged(showControls)
            }
            .testTag("native_video_player")
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    videoViewRef = this
                    setVideoURI(videoUri)
                    setOnPreparedListener { mp ->
                        mediaPlayerRef = mp
                        isPrepared = true
                        errorMessage = null
                        durationMs = mp.duration.coerceAtLeast(0)
                        val resumeAt = VideoPlaybackPositionStore.get(videoPath)
                        if (resumeAt in 1000 until (durationMs - 1000)) {
                            seekTo(resumeAt)
                        }
                        applySpeedAndAudio(mp, isMuted, isLooping, VIDEO_SPEED_STEPS[speedIndex])
                        start()
                        isPlaying = true
                    }
                    setOnCompletionListener {
                        if (!isLooping) {
                            isPlaying = false
                            positionMs = durationMs
                            seekFraction = 1f
                            showControls = true
                        }
                    }
                    setOnErrorListener { _, _, _ ->
                        errorMessage = "Unable to play this video format on this device."
                        isPrepared = false
                        isPlaying = false
                        true
                    }
                }
            },
            update = { view ->
                videoViewRef = view
            },
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
        )

        if (!isPrepared && errorMessage == null) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC18181C),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = showControls && errorMessage == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Center Play / Pause
                Surface(
                    shape = CircleShape,
                    color = Color(0xAA0E0E10),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(72.dp)
                        .clickable {
                            val view = videoViewRef ?: return@clickable
                            if (isPlaying) {
                                view.pause()
                                isPlaying = false
                            } else {
                                if (positionMs >= durationMs - 250 && durationMs > 0) {
                                    view.seekTo(0)
                                }
                                view.start()
                                applySpeedAndAudio(mediaPlayerRef, isMuted, isLooping, VIDEO_SPEED_STEPS[speedIndex])
                                isPlaying = true
                            }
                        }
                        .testTag("video_play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause video" else "Play video",
                            tint = Color.White,
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                // Bottom Playback Control Bar
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xCC121216),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 96.dp)
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Slider(
                            value = seekFraction,
                            onValueChange = { fraction ->
                                isSeeking = true
                                seekFraction = fraction
                                positionMs = (fraction * durationMs).toInt()
                            },
                            onValueChangeFinished = {
                                val target = (seekFraction * durationMs).toInt()
                                videoViewRef?.seekTo(target)
                                isSeeking = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("video_seek_slider")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${formatVideoDuration(positionMs)} / ${formatVideoDuration(durationMs)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color.White.copy(alpha = 0.9f),
                                fontWeight = FontWeight.Medium
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(36.dp)
                                        .clickable {
                                            speedIndex = (speedIndex + 1) % VIDEO_SPEED_STEPS.size
                                            applySpeedAndAudio(
                                                mediaPlayerRef,
                                                isMuted,
                                                isLooping,
                                                VIDEO_SPEED_STEPS[speedIndex]
                                            )
                                        }
                                        .testTag("video_speed_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = "${VIDEO_SPEED_STEPS[speedIndex]}x",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        isLooping = !isLooping
                                        applySpeedAndAudio(
                                            mediaPlayerRef,
                                            isMuted,
                                            isLooping,
                                            VIDEO_SPEED_STEPS[speedIndex]
                                        )
                                    },
                                    modifier = Modifier.testTag("video_loop_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = if (isLooping) "Disable loop" else "Enable loop",
                                        tint = if (isLooping) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .height(36.dp)
                                        .clickable {
                                            isMuted = !isMuted
                                            applySpeedAndAudio(
                                                mediaPlayerRef,
                                                isMuted,
                                                isLooping,
                                                VIDEO_SPEED_STEPS[speedIndex]
                                            )
                                        }
                                        .testTag("video_mute_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = if (isMuted) "Muted" else "Sound",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatVideoDuration(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
