package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.auth.EmailOtpAuthClient
import com.example.data.auth.EmailOtpSendResult
import com.example.data.auth.EmailOtpVerifyResult
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassEntrance
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassLogoHalo
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusErrorContainer
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusSuccessContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun EmailOtpLoginScreen(
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var emailInput by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var isOtpStep by remember { mutableStateOf(false) }
    var maskedTarget by remember { mutableStateOf("") }
    var resendCountdown by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (isOtpStep && !isLoading) {
            isOtpStep = false
            otpCode = ""
            errorMessage = null
            statusMessage = null
        } else if (!isLoading) {
            onBack()
        }
    }

    LaunchedEffect(resendCountdown) {
        if (resendCountdown > 0) {
            delay(1000L)
            resendCountdown -= 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = GlassPureWhite.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, GlassBorderCool)
            ) {
                IconButton(
                    onClick = {
                        if (isOtpStep && !isLoading) {
                            isOtpStep = false
                            otpCode = ""
                            errorMessage = null
                            statusMessage = null
                        } else if (!isLoading) {
                            onBack()
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("email_auth_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Email Login",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(28.dp))

        GlassEntrance {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                shape = RoundedCornerShape(28.dp),
                showEdgeLight = true,
                elevation = 18.dp,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GlassLogoHalo(size = 86.dp, animatedRing = true) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_studio_emblem),
                            contentDescription = "Lufash AI Logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Text(
                        text = if (isOtpStep) "Verify Email OTP" else "Sign In with Email",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (isOtpStep) {
                            "Enter the 6-digit verification code sent to $maskedTarget"
                        } else {
                            "Enter your Gmail or email address to receive a 6-digit verification code directly inside Lufash AI."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = StatusSuccessContainer,
                            border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = statusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusSuccess,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = StatusErrorContainer,
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusError,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentViolet,
                        unfocusedBorderColor = GlassBorderCool,
                        focusedContainerColor = GlassPureWhite.copy(alpha = 0.90f),
                        unfocusedContainerColor = GlassPureWhite.copy(alpha = 0.65f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentBlue
                    )

                    if (!isOtpStep) {
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = {
                                emailInput = it
                                errorMessage = null
                            },
                            label = { Text("Gmail or Email Address", color = TextSecondary) },
                            placeholder = { Text("you@gmail.com", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_address_input")
                        )

                        GlassGradientButton(
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                isLoading = true
                                scope.launch {
                                    when (val result = EmailOtpAuthClient.sendOtp(emailInput)) {
                                        is EmailOtpSendResult.Sent -> {
                                            isLoading = false
                                            otpCode = ""
                                            maskedTarget = result.maskedEmail
                                            resendCountdown = result.resendAfterSeconds
                                            statusMessage = "6-digit verification code sent to ${result.maskedEmail}."
                                            isOtpStep = true
                                        }

                                        is EmailOtpSendResult.Failure -> {
                                            isLoading = false
                                            if (result.retryAfterSeconds > 0) {
                                                resendCountdown = result.retryAfterSeconds
                                            }
                                            errorMessage = result.message
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            height = 52.dp,
                            showEdgeLight = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_continue_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TextOnGradient,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Sending OTP...", color = TextOnGradient)
                            } else {
                                Text(
                                    text = "Continue",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextOnGradient
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { input ->
                                otpCode = input.filter { it.isDigit() }.take(6)
                                errorMessage = null
                            },
                            label = { Text("6-Digit OTP", color = TextSecondary) },
                            placeholder = { Text("Enter 6-digit code", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            colors = fieldColors,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_otp_code_input")
                        )

                        GlassGradientButton(
                            onClick = {
                                errorMessage = null
                                statusMessage = null
                                isLoading = true
                                scope.launch {
                                    when (val result = EmailOtpAuthClient.verifyOtpAndSignIn(emailInput, otpCode)) {
                                        is EmailOtpVerifyResult.Success -> {
                                            isLoading = false
                                            onAuthSuccess()
                                        }

                                        is EmailOtpVerifyResult.Failure -> {
                                            isLoading = false
                                            errorMessage = result.message
                                        }
                                    }
                                }
                            },
                            enabled = !isLoading,
                            height = 52.dp,
                            showEdgeLight = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("email_verify_otp_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = TextOnGradient,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Verifying...", color = TextOnGradient)
                            } else {
                                Text(
                                    text = "Verify OTP",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextOnGradient
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    isOtpStep = false
                                    otpCode = ""
                                    errorMessage = null
                                    statusMessage = null
                                },
                                enabled = !isLoading,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Change Email", color = TextSecondary)
                            }

                            OutlinedButton(
                                onClick = {
                                    errorMessage = null
                                    statusMessage = null
                                    isLoading = true
                                    scope.launch {
                                        when (val result = EmailOtpAuthClient.sendOtp(emailInput)) {
                                            is EmailOtpSendResult.Sent -> {
                                                isLoading = false
                                                otpCode = ""
                                                maskedTarget = result.maskedEmail
                                                resendCountdown = result.resendAfterSeconds
                                                statusMessage = "A new 6-digit code was sent to ${result.maskedEmail}."
                                            }

                                            is EmailOtpSendResult.Failure -> {
                                                isLoading = false
                                                if (result.retryAfterSeconds > 0) {
                                                    resendCountdown = result.retryAfterSeconds
                                                }
                                                errorMessage = result.message
                                            }
                                        }
                                    }
                                },
                                enabled = !isLoading && resendCountdown == 0,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = GlassPureWhite.copy(alpha = 0.72f)
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (resendCountdown == 0) AccentViolet.copy(alpha = 0.45f) else GlassBorderCool
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("email_resend_otp_button")
                            ) {
                                Text(
                                    text = if (resendCountdown > 0) "Resend in ${resendCountdown}s" else "Resend OTP",
                                    color = if (resendCountdown == 0) AccentViolet else TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
