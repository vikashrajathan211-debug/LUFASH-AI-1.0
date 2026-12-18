package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.example.data.ai.EngineInfo
import com.example.data.model.JobStatus
import com.example.data.model.SessionMode
import com.example.data.model.VideoGenerationJob
import com.example.ui.permissions.AppPermissionHelper
import com.example.ui.permissions.PermissionAccessState
import com.example.ui.permissions.PermissionRationaleDialog
import com.example.ui.permissions.PermissionSettingsDialog
import com.example.ui.theme.AmberRim
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletBright
import com.example.ui.theme.VioletContainer
import com.example.ui.theme.VioletPrimary

@Composable
fun ProfileSettingsScreen(
    sessionMode: SessionMode,
    engines: List<EngineInfo>,
    selectedEngineId: String,
    recentJobs: List<VideoGenerationJob>,
    onBack: () -> Unit,
    onSelectEngine: (String) -> Unit,
    onLinkPhoneClick: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    val context = LocalContext.current
    var notifState by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AppPermissionHelper.checkPermissionState(context, Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionAccessState.GRANTED
            }
        )
    }
    var showNotifRationale by remember { mutableStateOf(false) }
    var showNotifSettings by remember { mutableStateOf(false) }

    val refreshNotifState = {
        notifState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AppPermissionHelper.checkPermissionState(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            PermissionAccessState.GRANTED
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refreshNotifState()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        AppPermissionHelper.markNotificationPromptHandled(context)
        refreshNotifState()
    }

    if (showNotifRationale) {
        PermissionRationaleDialog(
            icon = Icons.Filled.NotificationsActive,
            title = "Allow Render Notifications?",
            message = "Lufash AI notifies you when a video render finishes or fails while you are in another screen.",
            confirmLabel = "Allow",
            dismissLabel = "Not Now",
            onConfirm = {
                showNotifRationale = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    AppPermissionHelper.markPermissionRequested(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onDismiss = { showNotifRationale = false }
        )
    }

    if (showNotifSettings) {
        PermissionSettingsDialog(
            title = "Enable Notifications in Settings",
            message = "Notification permission was permanently denied. Open Android App Settings → Notifications to allow Lufash AI render alerts.",
            onOpenSettings = {
                showNotifSettings = false
                AppPermissionHelper.openAppPermissionSettings(context)
            },
            onDismiss = { showNotifSettings = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Studio",
                        tint = TextPrimary
                    )
                }
                Text(
                    text = "Settings & Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }
        }

        // Account Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = StudioCharcoal,
                border = BorderStroke(
                    1.dp,
                    if (sessionMode is SessionMode.Guest) AmberRim.copy(alpha = 0.45f) else StudioBorder
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (sessionMode) {
                            is SessionMode.Authenticated -> {
                                if (!sessionMode.photoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = sessionMode.photoUrl,
                                        contentDescription = "User avatar",
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = VioletContainer,
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.AccountCircle,
                                                contentDescription = null,
                                                tint = VioletBright,
                                                modifier = Modifier.size(32.dp)
                                            )
                                        }
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sessionMode.displayName.ifBlank {
                                            sessionMode.email.ifBlank {
                                                sessionMode.phoneNumber.ifBlank { "Lufash Creator" }
                                            }
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = listOf(sessionMode.email, sessionMode.phoneNumber)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                            .ifBlank { "Verified Account" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }

                            else -> {
                                Surface(
                                    shape = CircleShape,
                                    color = AmberRim.copy(alpha = 0.16f),
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Visibility,
                                            contentDescription = "Guest Account",
                                            tint = AmberRim,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Guest",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = TextPrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = AmberRim.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = "PREVIEW ONLY",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AmberRim,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Sign in with Google to save creations and run cloud video generation.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    if (sessionMode is SessionMode.Guest) {
                        Button(
                            onClick = onSignInClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("profile_signin_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VioletPrimary,
                                contentColor = StudioBlack
                            )
                        ) {
                            Icon(Icons.Filled.AccountCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Continue with Google",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_exit_guest_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Text("Return to Login Screen", color = TextSecondary)
                        }
                    } else if (sessionMode is SessionMode.Authenticated) {
                        if (sessionMode.phoneNumber.isBlank()) {
                            OutlinedButton(
                                onClick = onLinkPhoneClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_link_phone_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, VioletPrimary.copy(alpha = 0.5f))
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    tint = VioletBright
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Link Mobile Number", color = VioletBright)
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOutClick,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("profile_logout_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = StatusError
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign Out", color = StatusError)
                        }
                    }
                }
            }
        }

        // Hybrid Brain & Modular Engine Architecture Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = StudioCharcoal,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Hub,
                            contentDescription = null,
                            tint = VioletBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Modular Backend Architecture",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Text(
                        text = "Hybrid Brain Orchestrator routes Prompt & Vision Intelligence through Firebase AI Logic, dispatches video renders via the modular AI Model Router, and validates outputs before Firestore storage.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    engines.forEach { engine ->
                        val isSelected = engine.id == selectedEngineId
                        Surface(
                            onClick = { onSelectEngine(engine.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("engine_option_${engine.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) VioletContainer else StudioPanelElevated,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) VioletPrimary else StudioBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (engine.isConfigured) {
                                        Icons.Filled.CheckCircle
                                    } else {
                                        Icons.Filled.WarningAmber
                                    },
                                    contentDescription = null,
                                    tint = if (engine.isConfigured) StatusSuccess else AmberRim,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isSelected) VioletBright else TextPrimary
                                    )
                                    Text(
                                        text = engine.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (isSelected) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = VioletPrimary.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = VioletBright,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = StudioPanel
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = VioletBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Connect VIDEO_BACKEND_URL to link your private Lufash 1.0 video generation backend.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // App Permissions & Privacy Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = StudioCharcoal,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = VioletBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "App Permissions & Alerts",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = StudioPanelElevated
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Render Notifications",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                val statusText = when (notifState) {
                                    PermissionAccessState.GRANTED -> "Allowed · Alerts enabled for finished renders"
                                    PermissionAccessState.PERMANENTLY_DENIED -> "Blocked in Android Settings"
                                    else -> "Not enabled · Optional render completion alerts"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            if (notifState != PermissionAccessState.GRANTED) {
                                OutlinedButton(
                                    onClick = {
                                        if (notifState == PermissionAccessState.PERMANENTLY_DENIED) {
                                            showNotifSettings = true
                                        } else {
                                            showNotifRationale = true
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, VioletPrimary.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("profile_notification_permission_button")
                                ) {
                                    Text(
                                        text = if (notifState == PermissionAccessState.PERMANENTLY_DENIED) {
                                            "Settings"
                                        } else {
                                            "Allow"
                                        },
                                        color = VioletBright
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Notifications enabled",
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = "Image uploads use the zero-permission Android Photo Picker; Lufash AI does not request camera, microphone, contacts, SMS, or location access.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Recent Generation Jobs Status (Authenticated users)
        if (sessionMode is SessionMode.Authenticated && recentJobs.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = StudioCharcoal,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Recent Render Jobs",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        recentJobs.take(5).forEach { job ->
                            val status = JobStatus.safeValueOf(job.status)
                            val badgeColor = when (status) {
                                JobStatus.COMPLETED -> StatusSuccess
                                JobStatus.FAILED -> StatusError
                                JobStatus.PROCESSING -> VioletBright
                                JobStatus.WAITING, JobStatus.QUEUED -> AmberRim
                            }
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = StudioPanelElevated
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = job.prompt.take(45),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "${job.engineName} · ${job.durationSeconds}s · ${job.resolution}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = status.displayLabel.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeColor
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
