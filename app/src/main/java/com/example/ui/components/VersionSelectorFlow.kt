package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ai.VideoModelRegistry
import com.example.data.local.CompatibilityVerdict
import com.example.data.local.MobileDeviceCapabilityReport
import com.example.data.local.MobileDeviceCapabilityScanner
import com.example.data.network.LiveConnectivityState
import com.example.ui.permissions.AppPermissionHelper
import com.example.ui.permissions.PermissionAccessState
import com.example.ui.theme.AccentContainer
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compact, normal clipboard-style version selector for the home screen.
 * Preserves the Blue-Purple 3D Liquid Glass design without rendering a large dashboard.
 */
@Composable
fun VersionClipboardBar(
    hasConfirmedVersion: Boolean,
    selectedEngineId: String,
    connectivity: LiveConnectivityState,
    mobileCapability: MobileDeviceCapabilityReport?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isServer = selectedEngineId == VideoModelRegistry.ENGINE_SERVER_ID
    val statusDotColor = when {
        !hasConfirmedVersion -> AccentViolet
        isServer && connectivity.isServerOnline -> StatusSuccess
        isServer -> StatusError
        mobileCapability?.verdict == CompatibilityVerdict.COMPATIBLE -> StatusSuccess
        mobileCapability?.verdict == CompatibilityVerdict.PARTIALLY_COMPATIBLE -> StatusWarning
        else -> StatusError
    }
    val subtitleText = when {
        !hasConfirmedVersion -> "Tap to choose Server or Mobile Device"
        isServer && connectivity.isServerOnline -> "Connected · Server Online"
        isServer -> "SERVER OFFLINE"
        mobileCapability == null -> "Tap to scan device compatibility"
        else -> "${mobileCapability.verdict.label} · On-device only"
    }

    GlassCard(
        shape = RoundedCornerShape(20.dp),
        elevation = 12.dp,
        showEdgeLight = !hasConfirmedVersion,
        borderBrush = if (hasConfirmedVersion) GlassBrushes.specularBorder else GlassBrushes.activeCrystalBorder,
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("version_clipboard_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassIconBadge(
                icon = Icons.Filled.Assignment,
                contentDescription = null,
                containerSize = 44.dp,
                iconSize = 22.dp,
                tint = AccentViolet,
                gradient = GlassBrushes.iconSoftBlueViolet,
                shape = RoundedCornerShape(14.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (!hasConfirmedVersion) {
                        "SELECT YOUR VERSION"
                    } else if (isServer) {
                        "LUFASH 1.0.0 — SERVER"
                    } else {
                        "LUFASH 1.0.0 — MOBILE DEVICE"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (hasConfirmedVersion) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (hasConfirmedVersion) statusDotColor else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AccentContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, GlassPureWhite.copy(alpha = 0.85f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasConfirmedVersion) "Switch" else "Open",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = AccentViolet
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open version selector",
                        tint = AccentViolet,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact expandable Liquid Glass dropdown selector:
 * Collapsed:  LUFASH 1.0.0 — SELECT ENGINE  ▼
 * Expanded:   Vertical 2-option menu (SERVER / MOBILE DEVICE)
 * One tap selects, closes dropdown, and triggers compatibility/connection checks.
 */
@Composable
fun EngineDropdownSelector(
    hasConfirmedVersion: Boolean,
    selectedEngineId: String,
    connectivity: LiveConnectivityState,
    mobileCapability: MobileDeviceCapabilityReport?,
    onSelectServer: () -> Unit,
    onSelectMobile: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val isServer = selectedEngineId == VideoModelRegistry.ENGINE_SERVER_ID
    val labelText = when {
        !hasConfirmedVersion -> "LUFASH 1.0.0 — SELECT ENGINE"
        isServer -> "LUFASH 1.0.0 — SERVER"
        else -> "LUFASH 1.0.0 — MOBILE DEVICE"
    }
    val statusDotColor = when {
        !hasConfirmedVersion -> AccentViolet
        isServer && connectivity.isServerOnline -> StatusSuccess
        isServer -> StatusError
        mobileCapability?.verdict == CompatibilityVerdict.COMPATIBLE -> StatusSuccess
        mobileCapability?.verdict == CompatibilityVerdict.PARTIALLY_COMPATIBLE -> StatusWarning
        mobileCapability?.verdict == CompatibilityVerdict.EXPERIMENTAL_MODE -> StatusWarning
        else -> StatusError
    }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(16.dp),
            color = GlassPureWhite.copy(alpha = 0.88f),
            shadowElevation = 8.dp,
            border = BorderStroke(
                width = 1.25.dp,
                brush = if (expanded || !hasConfirmedVersion) GlassBrushes.activeCrystalBorder else GlassBrushes.specularBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("engine_dropdown_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = labelText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (hasConfirmedVersion) TextPrimary else AccentViolet,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (expanded) "▲" else "▼",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = AccentViolet,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }

        androidx.compose.material3.DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = GlassPureWhite,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .testTag("engine_dropdown_menu")
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cloud,
                            contentDescription = null,
                            tint = AccentViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "LUFASH 1.0.0 — SERVER",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (hasConfirmedVersion && isServer) AccentViolet else TextPrimary
                            )
                            Text(
                                text = if (connectivity.isServerOnline) "Online" else "SERVER OFFLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (connectivity.isServerOnline) StatusSuccess else StatusError
                            )
                        }
                    }
                },
                onClick = {
                    expanded = false
                    onSelectServer()
                },
                modifier = Modifier.testTag("engine_dropdown_option_server")
            )
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            tint = AccentViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "LUFASH 1.0.0 — MOBILE DEVICE",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (hasConfirmedVersion && !isServer) AccentViolet else TextPrimary
                            )
                            Text(
                                text = mobileCapability?.verdict?.label ?: "On-device scan required",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (mobileCapability?.verdict) {
                                    CompatibilityVerdict.COMPATIBLE -> StatusSuccess
                                    CompatibilityVerdict.PARTIALLY_COMPATIBLE,
                                    CompatibilityVerdict.EXPERIMENTAL_MODE -> StatusWarning
                                    else -> StatusError
                                }
                            )
                        }
                    }
                },
                onClick = {
                    expanded = false
                    onSelectMobile()
                },
                modifier = Modifier.testTag("engine_dropdown_option_mobile")
            )
        }
    }
}

private enum class VersionFlowStep {
    SELECT_VERSION,
    PERMISSION_EXPLANATION,
    PERMISSION_DENIED,
    SCANNING,
    RESULT
}

/**
 * Complete liquid-glass flow:
 * SELECT VERSION -> PERMISSION EXPLANATION & REQUEST -> UNIVERSAL DEVICE SCAN -> RESULT -> OPEN ENGINE.
 */
@Composable
fun VersionSelectionFlowDialog(
    initialEngineId: String?,
    onDismiss: () -> Unit,
    onConfirmEngine: (engineId: String, report: MobileDeviceCapabilityReport?) -> Unit,
    onOpenServerSettings: () -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableStateOf(VersionFlowStep.SELECT_VERSION) }
    var pendingEngineId by remember { mutableStateOf(initialEngineId ?: VideoModelRegistry.ENGINE_SERVER_ID) }
    var scanReport by remember { mutableStateOf<MobileDeviceCapabilityReport?>(null) }
    var deniedPermissionNote by remember { mutableStateOf("") }
    var limitedModeSkippedScan by remember { mutableStateOf(false) }

    val runtimePermissionToRequest: String? = remember(pendingEngineId) {
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> Manifest.permission.WRITE_EXTERNAL_STORAGE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> Manifest.permission.POST_NOTIFICATIONS
            else -> null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val perm = runtimePermissionToRequest
        if (perm != null) {
            AppPermissionHelper.markPermissionRequested(context, perm)
        }
        if (granted) {
            limitedModeSkippedScan = false
            step = VersionFlowStep.SCANNING
        } else {
            deniedPermissionNote = when (perm) {
                Manifest.permission.WRITE_EXTERNAL_STORAGE ->
                    "Legacy storage access was denied. Exporting MP4 files on Android 9 and earlier requires storage access."
                Manifest.permission.POST_NOTIFICATIONS ->
                    "Notification permission was denied. Render completion alerts will be disabled, though you can still scan compatibility in limited mode."
                else -> "A requested permission was denied."
            }
            step = VersionFlowStep.PERMISSION_DENIED
        }
    }

    LaunchedEffect(step) {
        if (step == VersionFlowStep.SCANNING) {
            val report = withContext(Dispatchers.Default) {
                MobileDeviceCapabilityScanner.scan(context.applicationContext)
            }
            scanReport = report
            step = VersionFlowStep.RESULT
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            GlassCard(
                shape = RoundedCornerShape(26.dp),
                elevation = 20.dp,
                showEdgeLight = true,
                borderBrush = GlassBrushes.activeCrystalBorder,
                contentPadding = PaddingValues(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "version_flow_step"
                ) { currentStep ->
                    when (currentStep) {
                        VersionFlowStep.SELECT_VERSION -> SelectVersionStep(
                            onSelectServer = {
                                pendingEngineId = VideoModelRegistry.ENGINE_SERVER_ID
                                limitedModeSkippedScan = false
                                step = VersionFlowStep.PERMISSION_EXPLANATION
                            },
                            onSelectMobile = {
                                pendingEngineId = VideoModelRegistry.ENGINE_MOBILE_ID
                                limitedModeSkippedScan = false
                                step = VersionFlowStep.PERMISSION_EXPLANATION
                            },
                            onCancel = onDismiss
                        )

                        VersionFlowStep.PERMISSION_EXPLANATION -> PermissionExplanationStep(
                            isServer = pendingEngineId == VideoModelRegistry.ENGINE_SERVER_ID,
                            needsLegacyStorage = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q,
                            needsNotifications = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                            onContinue = {
                                val perm = runtimePermissionToRequest
                                if (perm == null) {
                                    limitedModeSkippedScan = false
                                    step = VersionFlowStep.SCANNING
                                } else {
                                    val state = AppPermissionHelper.checkPermissionState(context, perm)
                                    if (state == PermissionAccessState.GRANTED) {
                                        limitedModeSkippedScan = false
                                        step = VersionFlowStep.SCANNING
                                    } else {
                                        permissionLauncher.launch(perm)
                                    }
                                }
                            },
                            onBack = { step = VersionFlowStep.SELECT_VERSION }
                        )

                        VersionFlowStep.PERMISSION_DENIED -> PermissionDeniedStep(
                            explanation = deniedPermissionNote,
                            canContinueLimited = runtimePermissionToRequest != Manifest.permission.WRITE_EXTERNAL_STORAGE,
                            onRetry = {
                                val perm = runtimePermissionToRequest
                                if (perm != null) {
                                    permissionLauncher.launch(perm)
                                } else {
                                    step = VersionFlowStep.SCANNING
                                }
                            },
                            onContinueLimited = {
                                limitedModeSkippedScan = true
                                step = VersionFlowStep.RESULT
                            },
                            onCancel = { step = VersionFlowStep.SELECT_VERSION }
                        )

                        VersionFlowStep.SCANNING -> ScanningDeviceStep(
                            isServer = pendingEngineId == VideoModelRegistry.ENGINE_SERVER_ID
                        )

                        VersionFlowStep.RESULT -> CompatibilityResultStep(
                            isServer = pendingEngineId == VideoModelRegistry.ENGINE_SERVER_ID,
                            report = scanReport,
                            scanSkippedDueToDenial = limitedModeSkippedScan,
                            onOpenEngine = {
                                onConfirmEngine(pendingEngineId, scanReport)
                            },
                            onRescan = {
                                limitedModeSkippedScan = false
                                step = VersionFlowStep.SCANNING
                            },
                            onOpenServerSettings = {
                                onConfirmEngine(pendingEngineId, scanReport)
                                onOpenServerSettings()
                            },
                            onSwitchVersion = { step = VersionFlowStep.SELECT_VERSION }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectVersionStep(
    onSelectServer: () -> Unit,
    onSelectMobile: () -> Unit,
    onCancel: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            text = "SELECT YOUR VERSION",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary
        )
        Text(
            text = "Choose how Lufash AI should generate your videos.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        SimpleVersionOptionCard(
            icon = Icons.Filled.Cloud,
            title = "LUFASH 1.0.0 — SERVER",
            description = "Generate videos using the user's own connected Lufash AI server.",
            onClick = onSelectServer,
            testTag = "version_option_server"
        )

        SimpleVersionOptionCard(
            icon = Icons.Filled.PhoneAndroid,
            title = "LUFASH 1.0.0 — MOBILE DEVICE",
            description = "Generate videos directly on the user's compatible mobile device.",
            onClick = onSelectMobile,
            testTag = "version_option_mobile"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("version_selector_cancel")
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SimpleVersionOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = GlassPureWhite.copy(alpha = 0.88f),
        shadowElevation = 6.dp,
        border = BorderStroke(1.25.dp, GlassBrushes.activeCrystalBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassIconBadge(
                icon = icon,
                contentDescription = null,
                containerSize = 46.dp,
                iconSize = 23.dp,
                tint = AccentViolet,
                gradient = GlassBrushes.iconSoftBlueViolet,
                shape = RoundedCornerShape(14.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = TextPrimary
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = AccentViolet
            )
        }
    }
}

@Composable
private fun PermissionExplanationStep(
    isServer: Boolean,
    needsLegacyStorage: Boolean,
    needsNotifications: Boolean,
    onContinue: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GlassIconBadge(
                icon = Icons.Filled.Security,
                contentDescription = null,
                containerSize = 42.dp,
                iconSize = 20.dp,
                tint = AccentViolet,
                gradient = GlassBrushes.iconSoftBlueViolet,
                shape = RoundedCornerShape(13.dp)
            )
            Text(
                text = "Permissions & Compatibility",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }

        Text(
            text = if (isServer) {
                "Before opening LUFASH 1.0.0 — SERVER, we request only the permissions genuinely needed:"
            } else {
                "Before scanning your phone for LUFASH 1.0.0 — MOBILE DEVICE, we request only the permissions genuinely needed:"
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        PermissionBullet(
            title = "Reference Images & Media",
            detail = "Uses Android's zero-permission Photo Picker when you select images. No broad gallery permission is requested."
        )
        PermissionBullet(
            title = "MP4 Export & Local Files",
            detail = if (needsLegacyStorage) {
                "Requests storage access on Android 9 and earlier to save exported MP4 videos."
            } else {
                "Uses scoped app storage and Android MediaStore automatically (no broad storage permission needed)."
            }
        )
        PermissionBullet(
            title = "Camera (On Demand Only)",
            detail = "Never requested during setup. Requested only if you choose to capture a new reference photo."
        )
        if (needsNotifications) {
            PermissionBullet(
                title = "Render Notifications (Optional)",
                detail = "Used only to alert you when a video generation task finishes."
            )
        }

        Spacer(modifier = Modifier.height(4.dp))
        GlassGradientButton(
            onClick = onContinue,
            height = 50.dp,
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("permission_continue_and_scan_button")
        ) {
            Text(
                text = "Continue & Scan Device",
                color = TextOnGradient,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }
        TextButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Back", color = TextSecondary)
        }
    }
}

@Composable
private fun PermissionBullet(title: String, detail: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GlassPureWhite.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun PermissionDeniedStep(
    explanation: String,
    canContinueLimited: Boolean,
    onRetry: () -> Unit,
    onContinueLimited: () -> Unit,
    onCancel: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = StatusWarning,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "Permission Not Granted",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
        }
        Text(
            text = explanation,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Text(
            text = "Device compatibility scanning was not completed.",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = StatusWarning
        )
        GlassGradientButton(
            onClick = onRetry,
            height = 48.dp,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("permission_retry_button")
        ) {
            Text("Retry Permission", color = TextOnGradient, fontWeight = FontWeight.Bold)
        }
        if (canContinueLimited) {
            OutlinedButton(
                onClick = onContinueLimited,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("permission_limited_mode_button")
            ) {
                Text("Continue in Limited Mode", color = AccentViolet)
            }
        }
        TextButton(
            onClick = onCancel,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Back to Version Selector", color = TextSecondary)
        }
    }
}

@Composable
private fun ScanningDeviceStep(isServer: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CircularProgressIndicator(
            color = AccentViolet,
            strokeWidth = 3.dp,
            modifier = Modifier.size(38.dp)
        )
        Text(
            text = "Scanning Device Compatibility",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = TextPrimary
        )
        Text(
            text = if (isServer) {
                "Checking Android version, video decoding, and runtime requirements..."
            } else {
                "Inspecting manufacturer, model, Android version, CPU, RAM, GPU, storage, thermal state, and codecs..."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
    }
}

@Composable
private fun CompatibilityResultStep(
    isServer: Boolean,
    report: MobileDeviceCapabilityReport?,
    scanSkippedDueToDenial: Boolean,
    onOpenEngine: () -> Unit,
    onRescan: () -> Unit,
    onOpenServerSettings: () -> Unit,
    onSwitchVersion: () -> Unit
) {
    val verdict = when {
        scanSkippedDueToDenial || report == null -> CompatibilityVerdict.NOT_COMPATIBLE
        isServer -> report.serverVerdict
        else -> report.verdict
    }
    val verdictColor = when (verdict) {
        CompatibilityVerdict.COMPATIBLE -> StatusSuccess
        CompatibilityVerdict.PARTIALLY_COMPATIBLE,
        CompatibilityVerdict.EXPERIMENTAL_MODE -> StatusWarning
        CompatibilityVerdict.NOT_COMPATIBLE -> StatusError
    }
    val verdictBg = when (verdict) {
        CompatibilityVerdict.COMPATIBLE -> StatusSuccessContainer
        CompatibilityVerdict.PARTIALLY_COMPATIBLE,
        CompatibilityVerdict.EXPERIMENTAL_MODE -> StatusWarningContainer
        CompatibilityVerdict.NOT_COMPATIBLE -> StatusErrorContainer
    }
    val verdictIcon = when (verdict) {
        CompatibilityVerdict.COMPATIBLE -> Icons.Filled.CheckCircle
        CompatibilityVerdict.PARTIALLY_COMPATIBLE,
        CompatibilityVerdict.EXPERIMENTAL_MODE -> Icons.Filled.WarningAmber
        CompatibilityVerdict.NOT_COMPATIBLE -> Icons.Filled.ErrorOutline
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isServer) "LUFASH 1.0.0 — SERVER" else "LUFASH 1.0.0 — MOBILE DEVICE",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = AccentViolet
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = verdictBg.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("compatibility_verdict_banner")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = verdictIcon,
                    contentDescription = null,
                    tint = verdictColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (scanSkippedDueToDenial) "Scan Incomplete (Limited Mode)" else verdict.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = verdictColor
                    )
                    Text(
                        text = when {
                            scanSkippedDueToDenial -> "Permission was declined, so compatibility scanning did not finish. You can retry scanning anytime."
                            report == null -> "Unable to read hardware capabilities."
                            isServer -> report.serverCompatibilityMessage
                            else -> report.compatibilityMessage
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                }
            }
        }

        if (report != null && !scanSkippedDueToDenial) {
            ResultDetailRow("Device", report.deviceModel)
            ResultDetailRow("Android", report.androidVersion)
            ResultDetailRow("Browser APIs", report.browserCompatibility)
            ResultDetailRow("CPU", "${report.cpuArchitecture} · ${report.cpuCores} cores")
            ResultDetailRow("RAM", "${report.availableRamLabel} free / ${report.totalRamLabel}")
            ResultDetailRow("GPU", "${report.gpuLabel} · Vulkan: ${if (report.vulkanSupported) "Yes" else "No"}")
            ResultDetailRow("NNAPI / NPU", report.nnapiLabel)
            ResultDetailRow("WebGPU", report.webGpuStatus)
            ResultDetailRow("WebAssembly", report.webAssemblyStatus)
            ResultDetailRow("ONNX Runtime Web", report.onnxRuntimeWebStatus)
            ResultDetailRow("Storage", report.availableStorageLabel)
            ResultDetailRow("Thermal", report.thermalStatus)
            ResultDetailRow("Codecs", report.codecSummary)
            if (!isServer) {
                ResultDetailRow("RAM Profile", "${report.ramProfile.label} (${report.ramProfile.ramBandLabel} — optimization only)")
                ResultDetailRow("Safe AI Budget", "${report.dynamicQualityPlan.safeAiBudgetLabel} (OS reserve: ${report.dynamicQualityPlan.osHeadroomReserveLabel})")
                ResultDetailRow(
                    "Enhanced Mode",
                    if (report.enhancedModeEnabled) "Enabled (all 6 hardware tests passed)"
                    else "Not enabled (${report.selfTestReport.summary})"
                )
                ResultDetailRow("Category", "${report.tier.label} (not guaranteed)")
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        GlassGradientButton(
            onClick = onOpenEngine,
            height = 50.dp,
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("open_selected_engine_button")
        ) {
            Text(
                text = if (isServer) "Open LUFASH 1.0.0 — SERVER" else "Open LUFASH 1.0.0 — MOBILE DEVICE",
                color = TextOnGradient,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isServer) {
                OutlinedButton(
                    onClick = onOpenServerSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Configure Server", color = AccentViolet, maxLines = 1)
                }
            } else {
                OutlinedButton(
                    onClick = onRescan,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Rescan Device", color = AccentViolet, maxLines = 1)
                }
            }
            OutlinedButton(
                onClick = onSwitchVersion,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Switch", color = TextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ResultDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextSecondary,
            modifier = Modifier.width(106.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
