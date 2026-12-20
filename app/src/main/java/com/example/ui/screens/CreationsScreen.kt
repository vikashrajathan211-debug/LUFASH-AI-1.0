package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.GenerationMode
import com.example.data.model.VideoCreation
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.permissions.rememberProtectedVideoDownload
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassMistRose
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CreationsUiState
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun CreationsScreen(
    viewModel: StudioViewModel,
    creationsState: CreationsUiState,
    onBack: () -> Unit,
    onOpenPreview: (VideoCreation) -> Unit,
    onRequestSignIn: (String) -> Unit,
    onGoToCreate: () -> Unit,
    guestId: String? = null,
    onUpgradeToGoogle: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var pendingDelete by remember { mutableStateOf<VideoCreation?>(null) }
    val triggerProtectedDownload = rememberProtectedVideoDownload { item ->
        viewModel.downloadCreation(context, item)
    }

    pendingDelete?.let { creation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = GlassPureWhite,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete Project?", color = TextPrimary) },
            text = {
                Text(
                    "Remove \"${creation.title}\" from My Creations? This also removes its cached local file.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteCreation(context, creation)
                        pendingDelete = null
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Delete", color = StatusError, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("creations_back_button")
                ) {
                    GlassIconBadge(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Studio",
                        containerSize = 38.dp,
                        iconSize = 20.dp,
                        tint = TextPrimary,
                        gradient = GlassBrushes.cardSheen,
                        shape = CircleShape
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "My Creations",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Personal library of rendered AI video projects",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        when (creationsState) {
            CreationsUiState.GuestLocked -> {
                item {
                    GlassEntrance {
                        GlassCard(
                            shape = RoundedCornerShape(24.dp),
                            borderBrush = Brush.linearGradient(
                                listOf(
                                    GlassPureWhite,
                                    AccentPink.copy(alpha = 0.36f),
                                    AccentLavender.copy(alpha = 0.28f)
                                )
                            ),
                            contentPadding = PaddingValues(22.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_creations),
                                    contentDescription = "Locked Guest Library",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(16.dp)),
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.85f
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = GlassMistRose,
                                    border = BorderStroke(1.dp, AccentPink.copy(alpha = 0.32f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Lock,
                                            contentDescription = null,
                                            tint = AccentPink,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "GUEST MODE RESTRICTION",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = AccentPink
                                        )
                                    }
                                }
                                Text(
                                    text = "Sign in to access saved creations",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Guest accounts can preview the studio interface, but personal cloud video libraries and private projects require Google authentication.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                GlassGradientButton(
                                    onClick = { onRequestSignIn("My Creations Library") },
                                    height = 52.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    showEdgeLight = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("creations_guest_signin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        tint = TextOnGradient,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Continue with Google",
                                        color = TextOnGradient,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            CreationsUiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AccentViolet)
                    }
                }
            }

            is CreationsUiState.Error -> {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = StatusErrorContainer,
                        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.30f))
                    ) {
                        Text(
                            text = creationsState.message,
                            color = StatusError,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            is CreationsUiState.Success -> {
                if (!guestId.isNullOrBlank()) {
                    item {
                        GlassCard(
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            elevation = 8.dp
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Guest Library · ${com.example.data.auth.GuestSessionManager.formatShortGuestId(guestId)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Saved on this device. Connect Google anytime to back up.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                if (onUpgradeToGoogle != null) {
                                    TextButton(
                                        onClick = onUpgradeToGoogle,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("creations_backup_google_button")
                                    ) {
                                        Text("Back Up", color = AccentViolet, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                val items = creationsState.items
                if (items.isEmpty()) {
                    item {
                        GlassEntrance {
                            GlassCard(
                                shape = RoundedCornerShape(24.dp),
                                contentPadding = PaddingValues(22.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_empty_creations),
                                        contentDescription = "Empty Video Library",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                            .clip(RoundedCornerShape(16.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Text(
                                        text = "Your studio reel is empty",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Generated videos saved from the preview player will appear here for playback and MP4 export.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    GlassGradientButton(
                                        onClick = onGoToCreate,
                                        shape = RoundedCornerShape(16.dp),
                                        height = 50.dp,
                                        showEdgeLight = true,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Open Generation Studio",
                                            color = TextOnGradient,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(items, key = { it.id }) { creation ->
                        CreationLibraryCard(
                            creation = creation,
                            onPreview = { onOpenPreview(creation) },
                            onDownload = { triggerProtectedDownload(creation) },
                            onDelete = { pendingDelete = creation }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreationLibraryCard(
    creation: VideoCreation,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onPreview),
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(0.dp),
        elevation = 14.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp)
                .background(
                    Brush.linearGradient(
                        listOf(
                            AccentBlue.copy(alpha = 0.14f),
                            AccentViolet.copy(alpha = 0.14f),
                            AccentPink.copy(alpha = 0.10f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_creations),
                contentDescription = creation.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.72f
            )
            Surface(
                shape = CircleShape,
                color = GlassPureWhite.copy(alpha = 0.90f),
                border = BorderStroke(1.5.dp, GlassBrushes.secondaryAccent),
                shadowElevation = 6.dp
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Preview Video",
                    tint = AccentViolet,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(28.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GlassPureWhite.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, GlassPureWhite),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = GenerationMode.safeValueOf(creation.mode).shortTitle.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AccentViolet,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = GlassPureWhite.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, GlassPureWhite),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = "${creation.durationSeconds}s · ${creation.aspectRatio} · ${creation.resolution}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = creation.title.ifBlank { "Untitled Video" },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = creation.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row {
                IconButton(onClick = onDownload) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "Download ${creation.title}",
                        tint = AccentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete ${creation.title}",
                        tint = StatusError,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}
