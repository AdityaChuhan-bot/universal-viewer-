package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.ui.PlayerView
import com.example.model.FidelityLevel
import com.example.model.ViewerFileItem
import com.example.model.ViewerKind
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassFidelityBadge
import com.example.ui.components.GlassHeader
import com.example.ui.components.GlassIconButton
import com.example.ui.theme.MonoSmallStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

private val playbackSpeeds = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoViewerScreen(
    file: ViewerFileItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    preferHardwareDecode: Boolean = true,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val videoHazeState = remember { HazeState() }
    val isAudio = file.viewerKind == ViewerKind.AUDIO

    val mediaUri = remember(file.uriString, file.localFilePath) {
        when {
            file.uriString != null -> Uri.parse(file.uriString).takeIf { it.scheme == "content" || it.scheme == "file" }
            file.localFilePath != null -> Uri.fromFile(File(file.localFilePath))
            else -> null
        }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(true) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var isSeekable by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableStateOf(1) }
    var isFullscreen by remember { mutableStateOf(false) }
    var errorMessage by remember(file.id) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(file.id, mediaUri, preferHardwareDecode) {
        val renderers = DefaultRenderersFactory(context.applicationContext)
            .setEnableDecoderFallback(true)
            .setMediaCodecSelector { mime, secure, tunneling ->
                val codecs = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, secure, tunneling)
                if (preferHardwareDecode) codecs else codecs.sortedBy { !it.softwareOnly }
            }
        ExoPlayer.Builder(context.applicationContext, renderers).build().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            setHandleAudioBecomingNoisy(true)
        }
    }

    DisposableEffect(exoPlayer) {
        if (mediaUri == null) {
            errorMessage = "No valid local media file path or URI available."
            isBuffering = false
        }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                isSeekable = exoPlayer.isCurrentMediaItemSeekable
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                errorMessage = "Playback failed (${error.errorCodeName}). The file may be damaged or this device may not support its codecs."
            }
        }
        exoPlayer.addListener(listener)
        if (mediaUri != null) {
            errorMessage = null
            isBuffering = true
            exoPlayer.setMediaItem(MediaItem.fromUri(mediaUri))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Auto-pause on app backgrounding to preserve battery & hardware decoder slots
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Update playback timeline at lightweight 4 Hz interval while playing
    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            isSeekable = exoPlayer.isCurrentMediaItemSeekable
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            delay(if (isPlaying) 250L else 600L)
        }
    }

    DisposableEffect(isFullscreen) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val w = (view.context as? Activity)?.window
            if (w != null) {
                WindowCompat.getInsetsController(w, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(videoHazeState)
                .clickable(enabled = !isAudio) { isFullscreen = !isFullscreen },
            contentAlignment = Alignment.Center,
        ) {
            if (errorMessage != null) {
                GlassCard(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .padding(24.dp)
                        .testTag("video_error_card"),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(34.dp),
                        )
                        Text(
                            text = if (isAudio) "Unable to play audio" else "Unable to play video",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (mediaUri != null) Button(onClick = {
                            errorMessage = null
                            isBuffering = true
                            exoPlayer.prepare()
                            exoPlayer.play()
                        }) { Text("Retry") }
                    }
                }
            } else if (isAudio) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(32.dp)) {
                    Icon(Icons.Outlined.AudioFile, contentDescription = null, tint = Color.White, modifier = Modifier.size(100.dp))
                    Text(file.name, color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("Local audio · ${file.extension}", color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
                    if (isBuffering) CircularProgressIndicator()
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = false
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { playerView ->
                        if (playerView.player !== exoPlayer) {
                            playerView.player = exoPlayer
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("video_player_surface"),
                )
                if (isBuffering) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        AnimatedVisibility(
            visible = !isFullscreen,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            GlassHeader(
                title = file.name,
                subtitle = "${file.extension} · ${file.sizeLabel}",
                leadingIcon = Icons.AutoMirrored.Outlined.ArrowBack,
                onBackClick = onBack,
                backContentDescription = "Back",
                badgeContent = {
                    GlassFidelityBadge(
                        fidelity = if (errorMessage != null) FidelityLevel.EXCLUDED else file.fidelity,
                        compact = true,
                    )
                },
                hazeState = videoHazeState,
                actions = {
                    if (!isAudio) GlassIconButton(
                        icon = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = "Toggle fullscreen",
                        onClick = { isFullscreen = !isFullscreen },
                        size = 40.dp,
                        modifier = Modifier.testTag("video_fullscreen_toggle"),
                    )
                },
            )
        }

        AnimatedVisibility(
            visible = !isFullscreen && errorMessage == null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            GlassCard(
                shape = RoundedCornerShape(20.dp),
                elevated = true,
                hazeState = videoHazeState,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = (scrubMs ?: positionMs).coerceIn(0L, safeDuration).toFloat(),
                        enabled = isSeekable && durationMs > 0L,
                        onValueChange = { target -> scrubMs = target.toLong() },
                        onValueChangeFinished = {
                            scrubMs?.let { exoPlayer.seekTo(it); positionMs = it }
                            scrubMs = null
                        },
                        valueRange = 0f..safeDuration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("video_seek_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${formatDuration(scrubMs ?: positionMs)} / ${formatDuration(durationMs)}",
                            style = MonoSmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassIconButton(
                                icon = Icons.Outlined.Replay10,
                                contentDescription = "Rewind 10 seconds",
                                onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) },
                                size = 40.dp,
                            )
                            GlassIconButton(
                                icon = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                onClick = {
                                    if (exoPlayer.isPlaying) exoPlayer.pause()
                                    else {
                                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                            exoPlayer.seekTo(0L)
                                        }
                                        exoPlayer.play()
                                    }
                                },
                                size = 44.dp,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("video_play_pause_button"),
                            )
                            GlassIconButton(
                                icon = Icons.Outlined.Forward10,
                                contentDescription = "Forward 10 seconds",
                                onClick = {
                                    val nextPos = (exoPlayer.currentPosition + 10_000L)
                                        .coerceAtMost(durationMs.coerceAtLeast(0L))
                                    exoPlayer.seekTo(nextPos)
                                },
                                size = 40.dp,
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val currentSpeed = playbackSpeeds[speedIndex]
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .clickable {
                                        speedIndex = (speedIndex + 1) % playbackSpeeds.size
                                        exoPlayer.setPlaybackSpeed(playbackSpeeds[speedIndex])
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("video_speed_button"),
                            ) {
                                Text(
                                    text = "${currentSpeed}x",
                                    style = MonoSmallStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            GlassIconButton(
                                icon = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = if (isMuted) "Unmute" else "Mute",
                                onClick = {
                                    isMuted = !isMuted
                                    exoPlayer.volume = if (isMuted) 0f else 1f
                                },
                                size = 40.dp,
                                modifier = Modifier.testTag("video_mute_button"),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
