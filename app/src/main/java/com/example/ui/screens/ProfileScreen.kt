package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Visibility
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.example.data.ai.EngineInfo
import com.example.data.auth.GuestSessionManager
import com.example.data.device.CompatibilityStatus
import com.example.data.device.DeviceCompatibilityScanner
import com.example.data.model.JobStatus
import com.example.data.model.SessionMode
import com.example.data.model.VideoGenerationJob
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.permissions.AppPermissionHelper
import com.example.ui.permissions.PermissionAccessState
import com.example.ui.permissions.PermissionRationaleDialog
import com.example.ui.permissions.PermissionSettingsDialog
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentContainer
import com.example.ui.theme.AccentIndigoAdmin
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassMistRose
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ProfileSettingsScreen(
    sessionMode: SessionMode,
    engines: List<EngineInfo>,
    selectedEngineId: String,
    recentJobs: List<VideoGenerationJob>,
    onBack: () -> Unit,
    onSelectEngine: (String) -> Unit,
    onLinkPhoneClick: () -> Unit,
    onOpenDeviceCompatibility: () -> Unit = {},
    onOpenLocalModels: () -> Unit = {},
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onOpenLoginScreen: () -> Unit = {},
    onRetryJob: ((VideoGenerationJob) -> Unit)? = null,
    onSaveServerUrl: (String) -> Result<String> = { Result.success(it) }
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

    val isAdminSession = (sessionMode as? SessionMode.Authenticated)?.isAdmin == true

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
                    modifier = Modifier.testTag("profile_back_button")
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
                Text(
                    text = "Settings & Profile",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
            }
        }

        // Account Card
        item {
            GlassEntrance {
                GlassCard(
                    shape = RoundedCornerShape(24.dp),
                    backgroundBrush = if (isAdminSession) GlassBrushes.adminCardSheen else GlassBrushes.cardSheen,
                    borderBrush = when {
                        isAdminSession -> GlassBrushes.adminBorder
                        sessionMode is SessionMode.Guest -> Brush.linearGradient(
                            listOf(GlassPureWhite, AccentPink.copy(alpha = 0.36f), AccentLavender.copy(alpha = 0.25f))
                        )
                        else -> GlassBrushes.specularBorder
                    },
                    contentPadding = PaddingValues(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
                                                .size(58.dp)
                                                .clip(CircleShape)
                                                .border(2.dp, GlassBrushes.secondaryAccent, CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        GlassIconBadge(
                                            icon = if (sessionMode.isAdmin) Icons.Filled.Shield else Icons.Filled.AccountCircle,
                                            contentDescription = null,
                                            containerSize = 58.dp,
                                            iconSize = 30.dp,
                                            tint = if (sessionMode.isAdmin) AccentIndigoAdmin else AccentViolet,
                                            gradient = GlassBrushes.iconSoftBlueViolet,
                                            shape = CircleShape
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = sessionMode.adminName.ifBlank {
                                                    sessionMode.displayName.ifBlank {
                                                        sessionMode.email.ifBlank {
                                                            sessionMode.phoneNumber.ifBlank { "Lufash Creator" }
                                                        }
                                                    }
                                                },
                                                style = MaterialTheme.typography.titleLarge,
                                                color = TextPrimary
                                            )
                                            if (sessionMode.isAdmin) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(GlassBrushes.adminAction)
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                        .testTag("profile_admin_badge")
                                                ) {
                                                    Text(
                                                        text = "ADMIN",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = TextOnGradient
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (sessionMode.isAdmin) {
                                                listOf("Administrator Session", sessionMode.email)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                            } else {
                                                listOf(sessionMode.email, sessionMode.phoneNumber)
                                                    .filter { it.isNotBlank() }
                                                    .joinToString(" · ")
                                                    .ifBlank { "Verified Account" }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }

                                else -> {
                                    val guestId = (sessionMode as? SessionMode.Guest)?.guestId.orEmpty()
                                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                                    var guestIdCopied by remember { mutableStateOf(false) }

                                    GlassIconBadge(
                                        icon = Icons.Outlined.Visibility,
                                        contentDescription = "Guest Account",
                                        containerSize = 58.dp,
                                        iconSize = 28.dp,
                                        tint = AccentViolet,
                                        gradient = GlassBrushes.iconSoftVioletPink,
                                        shape = CircleShape
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "Guest User",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = TextPrimary
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = AccentContainer.copy(alpha = 0.80f),
                                                border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.30f))
                                            ) {
                                                Text(
                                                    text = "GUEST MODE",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = AccentViolet,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Full video studio access. Upgrade to Google anytime without losing your projects.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        if (guestId.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "ID: ${GuestSessionManager.formatShortGuestId(guestId)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = AccentBlue,
                                                    modifier = Modifier.testTag("profile_guest_id_text")
                                                )
                                                IconButton(
                                                    onClick = {
                                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString(guestId))
                                                        guestIdCopied = true
                                                    },
                                                    modifier = Modifier.testTag("profile_copy_guest_id_button")
                                                ) {
                                                    Icon(
                                                        imageVector = if (guestIdCopied) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                                        contentDescription = "Copy Guest ID",
                                                        tint = if (guestIdCopied) StatusSuccess else AccentViolet,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (sessionMode is SessionMode.Guest) {
                            GlassGradientButton(
                                onClick = onSignInClick,
                                height = 52.dp,
                                shape = RoundedCornerShape(16.dp),
                                showEdgeLight = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_signin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountCircle,
                                    contentDescription = null,
                                    tint = TextOnGradient,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Upgrade with Google (Keep Projects)",
                                    color = TextOnGradient,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenLoginScreen,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("profile_exit_guest_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, GlassBorderCool),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = GlassPureWhite.copy(alpha = 0.72f),
                                    contentColor = TextSecondary
                                )
                            ) {
                                Text("Sign In / Other Options", color = TextSecondary)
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
                                    border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.42f)),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = GlassPureWhite.copy(alpha = 0.78f),
                                        contentColor = AccentViolet
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = AccentViolet
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Link Mobile Number", color = AccentViolet, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(
                                onClick = onSignOutClick,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("profile_logout_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StatusError.copy(alpha = 0.40f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = StatusErrorContainer.copy(alpha = 0.72f),
                                    contentColor = StatusError
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = StatusError
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (sessionMode.isAdmin) "Sign Out & Revoke Admin Session" else "Sign Out",
                                    color = StatusError,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hybrid Brain & Modular Engine Architecture Card
        item {
            GlassEntrance(delayMillis = 40) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassIconBadge(
                                icon = Icons.Filled.Hub,
                                contentDescription = null,
                                containerSize = 36.dp,
                                iconSize = 18.dp,
                                tint = AccentBlue,
                                gradient = GlassBrushes.iconSoftCyanBlue
                            )
                            Text(
                                text = "LUFASH 1.0.0 — Two-Engine Settings",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                        }

                        Text(
                            text = "Choose strictly between your self-hosted LUFASH 1.0.0 — SERVER and on-device LUFASH 1.0.0 — MOBILE DEVICE. Zero third-party providers or subscriptions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        var serverUrlInput by remember {
                            mutableStateOf(com.example.data.backend.ServerConfigStore.getCustomOverrideUrl(context))
                        }
                        var serverKeyInput by remember {
                            mutableStateOf(com.example.data.backend.ServerConfigStore.getServerAccessKey(context))
                        }
                        var serverUrlStatus by remember { mutableStateOf<String?>(null) }

                        androidx.compose.material3.OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = { Text("Lufash Server URL (https://...)") },
                            placeholder = { Text("Leave blank to use default build URL") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_url_input")
                        )

                        androidx.compose.material3.OutlinedTextField(
                            value = serverKeyInput,
                            onValueChange = { serverKeyInput = it },
                            label = { Text("Server Credential / Token (Optional)") },
                            placeholder = { Text("Stored privately on device only") },
                            singleLine = true,
                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("server_access_key_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val res = onSaveServerUrl(serverUrlInput)
                                    if (res.isSuccess) {
                                        com.example.data.backend.ServerConfigStore.saveServerAccessKey(context, serverKeyInput)
                                    }
                                    serverUrlStatus = res.fold(
                                        onSuccess = { if (it.isBlank()) "Cleared custom server URL." else "Saved server settings — checking status..." },
                                        onFailure = { it.localizedMessage ?: "Invalid URL." }
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("save_server_url_button")
                            ) {
                                Text("Save Server Settings")
                            }
                            if (serverUrlInput.isNotBlank() || serverKeyInput.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        serverUrlInput = ""
                                        serverKeyInput = ""
                                        com.example.data.backend.ServerConfigStore.saveServerAccessKey(context, "")
                                        onSaveServerUrl("")
                                        serverUrlStatus = "Reset to default — checking status..."
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("clear_server_url_button")
                                ) {
                                    Text("Reset")
                                }
                            }
                        }

                        serverUrlStatus?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentViolet
                            )
                        }

                        engines.forEach { engine ->
                            val isSelected = engine.id == selectedEngineId
                            Surface(
                                onClick = { onSelectEngine(engine.id) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("engine_option_${engine.id}"),
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) AccentContainer.copy(alpha = 0.78f) else GlassPureWhite.copy(alpha = 0.74f),
                                shadowElevation = if (isSelected) 6.dp else 1.dp,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    brush = if (isSelected) GlassBrushes.activeCrystalBorder else Brush.linearGradient(
                                        listOf(GlassPureWhite, GlassBorderCool)
                                    )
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
                                        tint = if (engine.isConfigured) StatusSuccess else StatusWarning,
                                        modifier = Modifier.size(19.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = engine.displayName,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (isSelected) AccentViolet else TextPrimary
                                        )
                                        Text(
                                            text = engine.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    if (isSelected) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = GlassPureWhite.copy(alpha = 0.90f),
                                            border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.28f))
                                        ) {
                                            Text(
                                                text = "ACTIVE",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = AccentViolet,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = GlassPureWhite.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, GlassBorderCool)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = AccentViolet,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Server credentials stay strictly on your self-hosted backend. No fake offline video generation is ever substituted.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Local AI Models & Hardware Acceleration Entry Card
        item {
            GlassEntrance(delayMillis = 50) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassIconBadge(
                                icon = Icons.Filled.OfflineBolt,
                                contentDescription = null,
                                containerSize = 36.dp,
                                iconSize = 18.dp,
                                tint = AccentViolet,
                                gradient = GlassBrushes.iconSoftBlueViolet
                            )
                            Column {
                                Text(
                                    text = "Local AI Models & Hardware",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "MediaTek/GPU probe, runtime matrix & offline model storage",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Text(
                            text = "Inspect actual GPU/Vulkan/RAM budget, tiled 720p chunk planning, and import or verify quantized offline weights without requiring any cloud GPU server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        OutlinedButton(
                            onClick = onOpenLocalModels,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = GlassPureWhite.copy(alpha = 0.88f),
                                contentColor = AccentViolet
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_open_local_models_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OfflineBolt,
                                contentDescription = null,
                                tint = AccentViolet,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Open Local AI Models",
                                color = AccentViolet,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Smart Device Compatibility Scanner Entry Card
        item {
            val quickReport = remember(context) {
                DeviceCompatibilityScanner.scanDevice(context)
            }
            val (badgeBg, badgeFg) = when (quickReport.overallCompatibility.status) {
                CompatibilityStatus.COMPATIBLE -> StatusSuccessContainer to StatusSuccess
                CompatibilityStatus.LIMITED -> StatusWarningContainer to StatusWarning
                CompatibilityStatus.UNSUPPORTED -> StatusErrorContainer to StatusError
            }
            GlassEntrance(delayMillis = 60) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    containerSize = 36.dp,
                                    iconSize = 18.dp,
                                    tint = AccentBlue,
                                    gradient = GlassBrushes.iconSoftCyanBlue
                                )
                                Column {
                                    Text(
                                        text = "Device Compatibility",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${quickReport.deviceDetected.summary} · ${quickReport.screenSizeClass.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = badgeBg,
                                border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = quickReport.overallCompatibility.status.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "Local-only check for Android version, screen, RAM, graphics, storage, codecs, and playback smoothness.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        OutlinedButton(
                            onClick = onOpenDeviceCompatibility,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = GlassPureWhite.copy(alpha = 0.88f),
                                contentColor = AccentViolet
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_open_device_scanner_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhoneAndroid,
                                contentDescription = null,
                                tint = AccentViolet,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Scan Device",
                                color = AccentViolet,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // App Permissions & Privacy Card
        item {
            GlassEntrance(delayMillis = 70) {
                GlassCard(
                    shape = RoundedCornerShape(22.dp),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassIconBadge(
                                icon = Icons.Filled.Shield,
                                contentDescription = null,
                                containerSize = 36.dp,
                                iconSize = 18.dp,
                                tint = AccentViolet,
                                gradient = GlassBrushes.iconSoftVioletPink
                            )
                            Text(
                                text = "App Permissions & Alerts",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = GlassPureWhite.copy(alpha = 0.74f),
                            border = BorderStroke(1.dp, GlassBorderCool)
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
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, AccentViolet.copy(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = GlassPureWhite.copy(alpha = 0.90f),
                                            contentColor = AccentViolet
                                        ),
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
                                            color = AccentViolet,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Notifications enabled",
                                        tint = StatusSuccess,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Image selection uses the zero-permission Android Photo Picker. Camera, microphone, SMS, contacts, and location are not requested because Lufash AI does not record media directly, and Admin Login never grants device permissions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Recent Generation Jobs Status (Both Guest and Authenticated users)
        if (recentJobs.isNotEmpty()) {
            item {
                GlassEntrance(delayMillis = 100) {
                    GlassCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Recent Render Jobs",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary
                            )
                            recentJobs.take(8).forEach { job ->
                                val status = JobStatus.safeValueOf(job.status)
                                val (badgeBg, badgeColor) = when (status) {
                                    JobStatus.COMPLETED -> StatusSuccessContainer to StatusSuccess
                                    JobStatus.FAILED -> StatusErrorContainer to StatusError
                                    JobStatus.CANCELLED -> StatusWarningContainer to StatusWarning
                                    JobStatus.PROCESSING -> AccentContainer to AccentViolet
                                    JobStatus.WAITING, JobStatus.QUEUED -> StatusWarningContainer to StatusWarning
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = GlassPureWhite.copy(alpha = 0.74f),
                                    border = BorderStroke(1.dp, GlassBorderCool)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 10.dp)
                                            ) {
                                                Text(
                                                    text = job.prompt.take(45),
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = "${job.engineName} · ${job.durationSeconds}s · ${job.resolution}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = badgeBg
                                            ) {
                                                Text(
                                                    text = status.displayLabel.uppercase(),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = badgeColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (status == JobStatus.FAILED && onRetryJob != null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = job.errorMessage.take(64).ifBlank { "Render failed." },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StatusError,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { onRetryJob(job) },
                                                    modifier = Modifier.testTag("retry_job_${job.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Refresh,
                                                        contentDescription = "Retry Job",
                                                        tint = AccentViolet,
                                                        modifier = Modifier.size(18.dp)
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
        }
    }
}
