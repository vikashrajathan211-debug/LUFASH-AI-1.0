package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.auth.AdminAuthClient
import com.example.data.auth.AdminLoginResult
import com.example.data.auth.onGoogleSignInClicked
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.GlassLogoHalo
import com.example.ui.components.WaterDropletAccent
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentIndigoAdmin
import com.example.ui.theme.AccentIndigoDeep
import com.example.ui.theme.AccentPink
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onGoogleAuthSuccess: () -> Unit,
    onContinueWithMobile: () -> Unit,
    onContinueWithEmail: () -> Unit,
    onContinueAsGuest: () -> Unit,
    onAdminAuthSuccess: () -> Unit = onGoogleAuthSuccess,
    initialError: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember(initialError) { mutableStateOf(initialError) }

    var adminName by remember { mutableStateOf("") }
    var adminMobile by remember { mutableStateOf("") }
    var adminCode by remember { mutableStateOf("") }
    var showAdminCode by remember { mutableStateOf(false) }
    var isAdminSigningIn by remember { mutableStateOf(false) }
    var adminError by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle pearl-washed top hero mist (keeps original artwork whisper-light on white glass)
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
            contentScale = ContentScale.Crop,
            alpha = 0.08f
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to GlassPureWhite.copy(alpha = 0.25f),
                            0.45f to Color.Transparent,
                            1.0f to Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                GlassEntrance {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        // Official Lufash AI Logo framed in a 3D crystal halo with subtle liquid ring & water droplets
                        Box(contentAlignment = Alignment.Center) {
                            WaterDropletAccent(
                                dropletCount = 3,
                                modifier = Modifier.size(152.dp)
                            )
                            GlassLogoHalo(
                                size = 114.dp,
                                animatedRing = true
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_studio_emblem),
                                    contentDescription = "Lufash AI Logo",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Surface(
                            shape = CircleShape,
                            color = GlassPureWhite.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, GlassBrushes.specularBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = AccentViolet,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "MY AI STUDIO · VIDEO ENGINE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentIndigoDeep
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Lufash AI",
                            style = MaterialTheme.typography.displaySmall,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // User Login Frosted Glass Card
                GlassEntrance(delayMillis = 70) {
                    GlassCard(
                        shape = RoundedCornerShape(28.dp),
                        showEdgeLight = true,
                        elevation = 18.dp,
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Welcome Back",
                                style = MaterialTheme.typography.headlineMedium,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "Sign in to sync your creations, track live AI video renders, and unlock cloud studio tools.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )

                            if (!authError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = StatusErrorContainer,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.28f))
                                ) {
                                    Text(
                                        text = authError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusError,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))

                            // Prominent Continue with Google gradient button
                            GlassGradientButton(
                                onClick = {
                                    if (isSigningIn || isAdminSigningIn) return@GlassGradientButton
                                    authError = null
                                    isSigningIn = true
                                    onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isSigningIn = false
                                            onGoogleAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isSigningIn = false
                                            authError = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isSigningIn = false
                                        }
                                    )
                                },
                                enabled = !isSigningIn && !isAdminSigningIn,
                                showEdgeLight = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("continue_with_google_button")
                            ) {
                                if (isSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = TextOnGradient,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "Signing in...",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextOnGradient
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AccountCircle,
                                        contentDescription = null,
                                        tint = TextOnGradient,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Continue with Google",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextOnGradient
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Continue with Mobile Number glass button
                            OutlinedButton(
                                onClick = onContinueWithMobile,
                                enabled = !isSigningIn && !isAdminSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("continue_with_mobile_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, GlassBorderCool),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = GlassPureWhite.copy(alpha = 0.72f),
                                    contentColor = TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.PhoneAndroid,
                                    contentDescription = null,
                                    containerSize = 32.dp,
                                    iconSize = 17.dp,
                                    tint = AccentBlue,
                                    gradient = GlassBrushes.iconSoftCyanBlue,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Continue with Mobile Number",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Continue with Email glass button
                            OutlinedButton(
                                onClick = onContinueWithEmail,
                                enabled = !isSigningIn && !isAdminSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("continue_with_email_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, GlassBorderCool),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = GlassPureWhite.copy(alpha = 0.72f),
                                    contentColor = TextPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.Email,
                                    contentDescription = null,
                                    containerSize = 32.dp,
                                    iconSize = 17.dp,
                                    tint = AccentPink,
                                    gradient = GlassBrushes.iconSoftVioletPink,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Continue with Email",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Subtle glass separator
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = GlassBorderSubtle
                                )
                                Text(
                                    text = "OR",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextMuted,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                                HorizontalDivider(
                                    modifier = Modifier.weight(1f),
                                    color = GlassBorderSubtle
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Continue as Guest glass button
                            OutlinedButton(
                                onClick = onContinueAsGuest,
                                enabled = !isSigningIn && !isAdminSigningIn,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("continue_as_guest_button"),
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, GlassBorderSubtle),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = GlassPureWhite.copy(alpha = 0.45f),
                                    contentColor = TextPrimary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Continue as Guest",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MovieCreation,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Guest mode previews the studio UI without cloud saves or AI credits.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Separate Visually Distinct Admin Login Frosted Glass Card
                GlassEntrance(delayMillis = 140) {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_login_section"),
                        shape = RoundedCornerShape(28.dp),
                        backgroundBrush = GlassBrushes.adminCardSheen,
                        borderBrush = GlassBrushes.adminBorder,
                        borderWidth = 1.25.dp,
                        shadowTint = AccentIndigoAdmin.copy(alpha = 0.16f),
                        spotTint = AccentViolet.copy(alpha = 0.18f),
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GlassIconBadge(
                                    icon = Icons.Filled.Shield,
                                    contentDescription = null,
                                    containerSize = 32.dp,
                                    iconSize = 17.dp,
                                    tint = AccentIndigoAdmin,
                                    gradient = GlassBrushes.iconSoftCyanBlue,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                Text(
                                    text = stringResource(R.string.admin_login_badge),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = AccentIndigoAdmin
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = stringResource(R.string.admin_login_title),
                                style = MaterialTheme.typography.headlineSmall,
                                color = AccentIndigoDeep,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = stringResource(R.string.admin_login_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center
                            )

                            if (!adminError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_login_error"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = StatusErrorContainer,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.3f))
                                ) {
                                    Text(
                                        text = adminError.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusError,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))

                            val fieldColors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentIndigoAdmin,
                                unfocusedBorderColor = GlassBorderCool,
                                focusedLabelColor = AccentIndigoAdmin,
                                unfocusedLabelColor = TextSecondary,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                cursorColor = AccentViolet,
                                focusedContainerColor = GlassPureWhite.copy(alpha = 0.90f),
                                unfocusedContainerColor = GlassPureWhite.copy(alpha = 0.65f)
                            )

                            OutlinedTextField(
                                value = adminName,
                                onValueChange = {
                                    adminName = it.take(80)
                                    adminError = null
                                },
                                label = { Text(stringResource(R.string.admin_name_label)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = AccentIndigoAdmin
                                    )
                                },
                                singleLine = true,
                                enabled = !isAdminSigningIn && !isSigningIn,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Text,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_name_input")
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = adminMobile,
                                onValueChange = {
                                    adminMobile = it.take(20)
                                    adminError = null
                                },
                                label = { Text(stringResource(R.string.admin_mobile_label)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.PhoneAndroid,
                                        contentDescription = null,
                                        tint = AccentIndigoAdmin
                                    )
                                },
                                singleLine = true,
                                enabled = !isAdminSigningIn && !isSigningIn,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Next
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_mobile_input")
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                                value = adminCode,
                                onValueChange = {
                                    adminCode = it.take(64)
                                    adminError = null
                                },
                                label = { Text(stringResource(R.string.admin_code_label)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = AccentIndigoAdmin
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showAdminCode = !showAdminCode },
                                        modifier = Modifier.testTag("admin_code_visibility_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showAdminCode) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = stringResource(
                                                if (showAdminCode) R.string.admin_code_toggle_hide else R.string.admin_code_toggle_show
                                            ),
                                            tint = TextSecondary
                                        )
                                    }
                                },
                                visualTransformation = if (showAdminCode) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                enabled = !isAdminSigningIn && !isSigningIn,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.NumberPassword,
                                    imeAction = ImeAction.Done
                                ),
                                shape = RoundedCornerShape(14.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_code_input")
                            )

                            Spacer(modifier = Modifier.height(18.dp))

                            GlassGradientButton(
                                onClick = {
                                    adminError = null
                                    isAdminSigningIn = true
                                    scope.launch {
                                        when (
                                            val result = AdminAuthClient.loginAsAdmin(
                                                adminName = adminName,
                                                mobileNumber = adminMobile,
                                                adminCode = adminCode
                                            )
                                        ) {
                                            is AdminLoginResult.Success -> {
                                                adminCode = ""
                                                isAdminSigningIn = false
                                                onAdminAuthSuccess()
                                            }
                                            is AdminLoginResult.Failure -> {
                                                isAdminSigningIn = false
                                                adminError = result.message
                                            }
                                        }
                                    }
                                },
                                enabled = !isAdminSigningIn && !isSigningIn,
                                brush = GlassBrushes.adminAction,
                                glowColor = AccentIndigoAdmin.copy(alpha = 0.28f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_login_button")
                            ) {
                                if (isAdminSigningIn) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = TextOnGradient,
                                        strokeWidth = 2.5.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.admin_login_loading),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextOnGradient
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Shield,
                                        contentDescription = null,
                                        tint = TextOnGradient,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = stringResource(R.string.admin_login_button),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextOnGradient
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
