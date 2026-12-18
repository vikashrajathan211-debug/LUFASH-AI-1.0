package com.example.ui.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.data.auth.findActivity
import com.example.data.model.VideoCreation
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class PermissionAccessState {
    GRANTED,
    NOT_REQUESTED,
    DENIED_CAN_ASK,
    PERMANENTLY_DENIED
}

object AppPermissionHelper {
    private const val PREFS_NAME = "lufash_permission_prefs"
    private const val KEY_REQUESTED_PREFIX = "requested_"
    private const val KEY_NOTIF_GATE_HANDLED = "notif_gate_handled"

    fun needsPostNotificationsPermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU

    fun needsLegacyMediaWritePermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt < Build.VERSION_CODES.Q

    fun classifyPermissionState(
        isGranted: Boolean,
        shouldShowRationale: Boolean,
        hasRequestedBefore: Boolean
    ): PermissionAccessState = when {
        isGranted -> PermissionAccessState.GRANTED
        shouldShowRationale -> PermissionAccessState.DENIED_CAN_ASK
        hasRequestedBefore -> PermissionAccessState.PERMANENTLY_DENIED
        else -> PermissionAccessState.NOT_REQUESTED
    }

    fun checkPermissionState(context: Context, permission: String): PermissionAccessState {
        val granted = ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) return PermissionAccessState.GRANTED

        val activity = context.findActivity()
        val shouldShowRationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        val hasRequestedBefore = hasRequestedPermissionBefore(context, permission)
        return classifyPermissionState(
            isGranted = false,
            shouldShowRationale = shouldShowRationale,
            hasRequestedBefore = hasRequestedBefore
        )
    }

    fun hasRequestedPermissionBefore(context: Context, permission: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("$KEY_REQUESTED_PREFIX$permission", false)
    }

    fun markPermissionRequested(context: Context, permission: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean("$KEY_REQUESTED_PREFIX$permission", true).apply()
    }

    fun isNotificationPromptHandled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_NOTIF_GATE_HANDLED, false)
    }

    fun markNotificationPromptHandled(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_NOTIF_GATE_HANDLED, true).apply()
    }

    fun openAppPermissionSettings(context: Context): Boolean {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(detailsIntent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Settings.ACTION_SETTINGS).apply {
                    if (context !is Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }
}

@Composable
fun rememberRenderNotificationGate(
    onProceedGeneration: () -> Unit
): () -> Unit {
    val context = LocalContext.current
    var showRationale by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        AppPermissionHelper.markNotificationPromptHandled(context)
        onProceedGeneration()
    }

    if (showRationale) {
        PermissionRationaleDialog(
            icon = Icons.Filled.NotificationsActive,
            title = "Allow Render Notifications?",
            message = "Lufash AI runs AI video renders in the background. Allow notifications so you are alerted as soon as your video is ready.",
            confirmLabel = "Allow Notifications",
            dismissLabel = "Not Now",
            onConfirm = {
                showRationale = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    AppPermissionHelper.markPermissionRequested(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    )
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    AppPermissionHelper.markNotificationPromptHandled(context)
                    onProceedGeneration()
                }
            },
            onDismiss = {
                showRationale = false
                AppPermissionHelper.markNotificationPromptHandled(context)
                onProceedGeneration()
            }
        )
    }

    return {
        if (!AppPermissionHelper.needsPostNotificationsPermission()) {
            onProceedGeneration()
        } else {
            val state = AppPermissionHelper.checkPermissionState(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (state == PermissionAccessState.GRANTED ||
                state == PermissionAccessState.PERMANENTLY_DENIED ||
                AppPermissionHelper.isNotificationPromptHandled(context)
            ) {
                onProceedGeneration()
            } else {
                showRationale = true
            }
        }
    }
}

@Composable
fun rememberProtectedVideoDownload(
    onExportVideo: (VideoCreation) -> Unit
): (VideoCreation) -> Unit {
    val context = LocalContext.current
    var pendingCreation by remember { mutableStateOf<VideoCreation?>(null) }
    var showRationale by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val creation = pendingCreation
        pendingCreation = null
        if (granted && creation != null) {
            onExportVideo(creation)
        } else if (!granted) {
            val state = AppPermissionHelper.checkPermissionState(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            if (state == PermissionAccessState.PERMANENTLY_DENIED) {
                showSettingsDialog = true
            }
        }
    }

    if (showRationale && pendingCreation != null) {
        PermissionRationaleDialog(
            icon = Icons.Filled.Storage,
            title = "Storage Access Needed",
            message = "On Android 9 and earlier, Lufash AI needs storage permission to save exported MP4 videos into your Movies/MyAIStudio folder.",
            confirmLabel = "Continue",
            dismissLabel = "Cancel",
            onConfirm = {
                showRationale = false
                AppPermissionHelper.markPermissionRequested(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            },
            onDismiss = {
                showRationale = false
                pendingCreation = null
            }
        )
    }

    if (showSettingsDialog) {
        PermissionSettingsDialog(
            title = "Enable Storage Permission",
            message = "Storage access was previously denied. Open Android App Settings → Permissions → Storage to save videos to your gallery.",
            onOpenSettings = {
                showSettingsDialog = false
                AppPermissionHelper.openAppPermissionSettings(context)
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    return { creation ->
        if (!AppPermissionHelper.needsLegacyMediaWritePermission()) {
            onExportVideo(creation)
        } else {
            when (
                AppPermissionHelper.checkPermissionState(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            ) {
                PermissionAccessState.GRANTED -> onExportVideo(creation)
                PermissionAccessState.NOT_REQUESTED,
                PermissionAccessState.DENIED_CAN_ASK -> {
                    pendingCreation = creation
                    showRationale = true
                }
                PermissionAccessState.PERMANENTLY_DENIED -> {
                    showSettingsDialog = true
                }
            }
        }
    }
}

@Composable
fun PermissionRationaleDialog(
    icon: ImageVector,
    title: String,
    message: String,
    confirmLabel: String,
    dismissLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCharcoal,
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GoldBright.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = GoldBright,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = message,
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = StudioBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("permission_rationale_confirm")
            ) {
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("permission_rationale_dismiss")
            ) {
                Text(dismissLabel, color = TextSecondary)
            }
        }
    )
}

@Composable
fun PermissionSettingsDialog(
    title: String,
    message: String,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioCharcoal,
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = GoldBright.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = null,
                    tint = GoldBright,
                    modifier = Modifier
                        .padding(10.dp)
                        .size(22.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Text(
                text = message,
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = StudioBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("permission_open_settings_button")
            ) {
                Text(
                    text = "Open App Settings",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("permission_settings_dismiss")
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
