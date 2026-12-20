package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoCreation
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.permissions.rememberProtectedVideoDownload
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentContainer
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VideoStageBlack
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun VideoPreviewScreen(
    viewModel: StudioViewModel,
    creation: VideoCreation?,
    onBack: () -> Unit,
    onGenerateAgain: () -> Unit
) {
    val context = LocalContext.current

    if (creation == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(shape = RoundedCornerShape(24.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("No video selected for preview", color = TextSecondary)
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, GlassBorderCool),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Return", color = TextPrimary)
                    }
                }
            }
        }
        return
    }

    val mediaUriString = remember(creation) { viewModel.resolveVideoUri(context, creation) }
    var isPlaying by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playbackError by remember(mediaUriString) { mutableStateOf<String?>(null) }
    val triggerProtectedDownload = rememberProtectedVideoDownload { item ->
        viewModel.downloadCreation(context, item)
    }

    val exoPlayer = remember(mediaUriString) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            if (!mediaUriString.isNullOrBlank()) {
                setMediaItem(MediaItem.fromUri(Uri.parse(mediaUriString)))
                prepare()
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                val codecHint = DeviceCompatibilityScanner.checkResolutionPlaybackSupport(creation.resolution)
                playbackError = buildString {
                    append(
                        when (error.errorCode) {
                            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                                "This device could not decode the ${creation.resolution} video format."
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                                "Network interrupted while loading the video."
                            else -> "Video playback encountered an error (${error.errorCodeName})."
                        }
                    )
                    if (!codecHint.isNullOrBlank()) {
                        append(" ")
                        append(codecHint)
                    }
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(VideoStageBlack)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    update = { it.player = exoPlayer },
                    modifier = Modifier.fillMaxSize()
                )
                IconButton(
                    onClick = { isFullscreen = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FullscreenExit,
                        contentDescription = "Exit Fullscreen",
                        tint = TextOnGradient
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack) {
                    GlassIconBadge(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        containerSize = 38.dp,
                        iconSize = 20.dp,
                        tint = TextPrimary,
                        gradient = GlassBrushes.cardSheen,
                        shape = CircleShape
                    )
                }
                Text(
                    text = "Video Preview",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GlassPureWhite.copy(alpha = 0.86f),
                border = BorderStroke(1.dp, GlassBorderCool)
            ) {
                Text(
                    text = "${creation.durationSeconds}s · ${creation.resolution}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AccentViolet,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Media3 ExoPlayer Stage framed cleanly inside a floating glass bezel
        val ratio = VideoAspectRatio.safeFromLabel(creation.aspectRatio).ratioFloat
        GlassEntrance {
            GlassCard(
                shape = RoundedCornerShape(24.dp),
                showEdgeLight = true,
                contentPadding = PaddingValues(8.dp),
                elevation = 18.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio.coerceIn(0.65f, 1.85f))
                        .clip(RoundedCornerShape(18.dp))
                        .background(VideoStageBlack),
                    contentAlignment = Alignment.Center
                ) {
                    if (!mediaUriString.isNullOrBlank()) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    player = exoPlayer
                                    useController = true
                                }
                            },
                            update = { it.player = exoPlayer },
                            modifier = Modifier.fillMaxSize()
                        )
                        if (playbackError != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(VideoStageBlack.copy(alpha = 0.88f))
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = playbackError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextOnGradient
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            playbackError = null
                                            exoPlayer.prepare()
                                            exoPlayer.play()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, GlassPureWhite.copy(alpha = 0.6f)),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("preview_retry_playback_button")
                                    ) {
                                        Text("Retry Playback", color = TextOnGradient)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Video URI unavailable",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextOnGradient.copy(alpha = 0.78f)
                        )
                    }
                }
            }
        }

        // Playback Controls Row (Play/Pause + Fullscreen)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassGradientButton(
                onClick = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                height = 52.dp,
                shape = RoundedCornerShape(16.dp),
                showEdgeLight = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("preview_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = TextOnGradient
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPlaying) "Pause" else "Play",
                    color = TextOnGradient,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            OutlinedButton(
                onClick = { isFullscreen = true },
                modifier = Modifier
                    .height(52.dp)
                    .testTag("preview_fullscreen_button"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, GlassBorderCool),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = GlassPureWhite.copy(alpha = 0.82f),
                    contentColor = TextPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Fullscreen,
                    contentDescription = "Fullscreen Preview",
                    tint = TextPrimary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Fullscreen", fontWeight = FontWeight.SemiBold)
            }
        }

        // Metadata Glass Card
        GlassEntrance(delayMillis = 50) {
            GlassCard(
                shape = RoundedCornerShape(22.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = creation.title.ifBlank { "Generated Video" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                    Text(
                        text = creation.prompt,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AccentContainer.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = "${creation.engineName} · ${creation.aspectRatio} · ${creation.quality}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = AccentViolet,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // Quality Control Report Glass Card
        if (creation.verifiedDurationSeconds != null ||
            creation.verifiedWidth != null ||
            creation.verifiedHasAudio != null ||
            creation.temporalMotionScore != null ||
            creation.qualityWarnings.isNotEmpty()
        ) {
            GlassEntrance(delayMillis = 70) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp),
                    modifier = Modifier.testTag("preview_quality_report_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Quality Control Verification",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        creation.verifiedDurationSeconds?.let { actualSec ->
                            val matchLabel = when (creation.verifiedDurationMatches) {
                                true -> "Exact match"
                                false -> "Mismatch"
                                null -> "Unverified"
                            }
                            Text(
                                text = "Duration: ${actualSec}s (requested ${creation.durationSeconds}s) · $matchLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (creation.verifiedDurationMatches == false) {
                                    com.example.ui.theme.StatusError
                                } else {
                                    TextSecondary
                                }
                            )
                        }
                        if (creation.verifiedWidth != null && creation.verifiedHeight != null) {
                            val fpsPart = creation.verifiedFps?.let { " · $it FPS" }.orEmpty()
                            Text(
                                text = "Resolution: ${creation.verifiedWidth}×${creation.verifiedHeight}$fpsPart",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        creation.verifiedHasAudio?.let { hasAudio ->
                            Text(
                                text = "Audio track: ${if (hasAudio) "Present" else "Not present"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        creation.temporalMotionScore?.let { score ->
                            val motionLabel = if (creation.likelyStaticOrZoomOnly == true) {
                                "Low variation — check for static/zoom-only output"
                            } else {
                                "Temporal frame motion detected"
                            }
                            Text(
                                text = "Motion check: $motionLabel (score $score)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (creation.likelyStaticOrZoomOnly == true) {
                                    com.example.ui.theme.StatusWarning
                                } else {
                                    com.example.ui.theme.StatusSuccess
                                }
                            )
                        }
                        if (creation.providerTaskId.isNotBlank()) {
                            Text(
                                text = "Provider Task ID: ${creation.providerTaskId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = com.example.ui.theme.TextMuted
                            )
                        }
                        creation.qualityWarnings.forEach { warn ->
                            Text(
                                text = "Warning: $warn",
                                style = MaterialTheme.typography.labelSmall,
                                color = com.example.ui.theme.StatusWarning
                            )
                        }
                    }
                }
            }
        }

        // Action Buttons: Download, Save to My Creations, Generate Again
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { triggerProtectedDownload(creation) },
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("preview_download_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, GlassBorderCool),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = GlassPureWhite.copy(alpha = 0.82f),
                    contentColor = AccentBlue
                ),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Download", fontWeight = FontWeight.SemiBold)
            }

            if (creation.id.isBlank()) {
                Button(
                    onClick = { viewModel.saveCreationToLibrary(creation) },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("preview_save_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentContainer,
                        contentColor = AccentViolet
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        OutlinedButton(
            onClick = onGenerateAgain,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("preview_generate_again_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.42f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = GlassPureWhite.copy(alpha = 0.78f),
                contentColor = AccentViolet
            )
        ) {
            Icon(Icons.Filled.Replay, contentDescription = null, tint = AccentViolet)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Generate Again", color = AccentViolet, fontWeight = FontWeight.SemiBold)
        }
    }
}
