package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.auth.CountryDialCode
import com.example.data.auth.PhoneAuthHelper
import com.example.data.auth.SUPPORTED_COUNTRY_CODES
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
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

@Composable
fun PhoneOtpLoginScreen(
    isLinkingMode: Boolean = false,
    onBack: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCountry by remember { mutableStateOf(SUPPORTED_COUNTRY_CODES.first()) }
    var countryDropdownExpanded by remember { mutableStateOf(false) }
    var phoneDigits by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }

    var verificationId by remember { mutableStateOf<String?>(null) }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var resendCountdown by remember { mutableIntStateOf(0) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var maskedTarget by remember { mutableStateOf("") }

    val isOtpStep = verificationId != null

    val resetToPhoneStep = {
        verificationId = null
        resendToken = null
        resendCountdown = 0
        otpCode = ""
        errorMessage = null
        statusMessage = null
    }

    BackHandler {
        if (isOtpStep && !isLoading) {
            resetToPhoneStep()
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
                            resetToPhoneStep()
                        } else if (!isLoading) {
                            onBack()
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.testTag("phone_auth_back_button")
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
                text = if (isLinkingMode) "Link Mobile Number" else "Mobile Number Login",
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
                        text = if (isOtpStep) {
                            "Verify OTP"
                        } else if (isLinkingMode) {
                            "Link Your Mobile Number"
                        } else {
                            "Sign In with Mobile"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (isOtpStep) {
                            "Enter the 6-digit verification code sent via SMS to $maskedTarget"
                        } else if (isLinkingMode) {
                            "Link your mobile number to preserve your existing projects and generation history."
                        } else {
                            "Enter your mobile number to receive a one-time verification code."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    if (!statusMessage.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_status_banner"),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_error_banner"),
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Surface(
                                    onClick = { if (!isLoading) countryDropdownExpanded = true },
                                    enabled = !isLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    color = GlassPureWhite.copy(alpha = 0.80f),
                                    border = BorderStroke(1.dp, GlassBorderCool),
                                    modifier = Modifier
                                        .height(56.dp)
                                        .testTag("country_code_selector")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${selectedCountry.isoCode} ${selectedCountry.dialCode}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = AccentViolet
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = "Select country code",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = countryDropdownExpanded,
                                    onDismissRequest = { countryDropdownExpanded = false },
                                    modifier = Modifier.background(GlassPureWhite)
                                ) {
                                    SUPPORTED_COUNTRY_CODES.forEach { country: CountryDialCode ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "${country.name} (${country.dialCode})",
                                                    color = if (country == selectedCountry) AccentViolet else TextPrimary
                                                )
                                            },
                                            onClick = {
                                                selectedCountry = country
                                                countryDropdownExpanded = false
                                                errorMessage = null
                                            }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = phoneDigits,
                                onValueChange = { input ->
                                    phoneDigits = input.filter { it.isDigit() }.take(selectedCountry.maxDigits)
                                    errorMessage = null
                                },
                                placeholder = {
                                    Text("Mobile number", color = TextMuted)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mobile_number_input")
                            )
                        }

                        GlassGradientButton(
                            onClick = {
                                val validationError = PhoneAuthHelper.validatePhoneNumber(selectedCountry, phoneDigits)
                                if (validationError != null) {
                                    errorMessage = validationError
                                    return@GlassGradientButton
                                }
                                val e164 = PhoneAuthHelper.formatE164(selectedCountry, phoneDigits)
                                maskedTarget = PhoneAuthHelper.maskPhoneNumber(e164)
                                errorMessage = null
                                statusMessage = null
                                isLoading = true

                                PhoneAuthHelper.sendOtpCode(
                                    context = context,
                                    e164PhoneNumber = e164,
                                    forceResendingToken = null,
                                    isLinkingMode = isLinkingMode,
                                    scope = scope,
                                    onCodeSent = { verId, token ->
                                        isLoading = false
                                        otpCode = ""
                                        verificationId = verId
                                        resendToken = token
                                        resendCountdown = PhoneAuthHelper.RESEND_COOLDOWN_SECONDS
                                        statusMessage = "6-digit SMS OTP sent to $maskedTarget."
                                    },
                                    onInstantAuthSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    }
                                )
                            },
                            enabled = !isLoading,
                            height = 52.dp,
                            showEdgeLight = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("phone_continue_button")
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
                                .testTag("otp_code_input")
                        )

                        GlassGradientButton(
                            onClick = {
                                val verId = verificationId ?: return@GlassGradientButton
                                errorMessage = null
                                statusMessage = null
                                isLoading = true
                                PhoneAuthHelper.verifyOtpCode(
                                    verificationId = verId,
                                    otpCode = otpCode,
                                    isLinkingMode = isLinkingMode,
                                    scope = scope,
                                    onSuccess = {
                                        isLoading = false
                                        onAuthSuccess()
                                    },
                                    onError = { msg ->
                                        isLoading = false
                                        errorMessage = msg
                                    }
                                )
                            },
                            enabled = !isLoading,
                            height = 52.dp,
                            showEdgeLight = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("verify_otp_button")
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
                                onClick = resetToPhoneStep,
                                enabled = !isLoading,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("change_number_button")
                            ) {
                                Text("Change Number", color = TextSecondary)
                            }

                            OutlinedButton(
                                onClick = {
                                    val e164 = PhoneAuthHelper.formatE164(selectedCountry, phoneDigits)
                                    errorMessage = null
                                    statusMessage = null
                                    isLoading = true
                                    PhoneAuthHelper.sendOtpCode(
                                        context = context,
                                        e164PhoneNumber = e164,
                                        forceResendingToken = resendToken,
                                        isLinkingMode = isLinkingMode,
                                        scope = scope,
                                        onCodeSent = { verId, token ->
                                            isLoading = false
                                            otpCode = ""
                                            verificationId = verId
                                            resendToken = token
                                            resendCountdown = PhoneAuthHelper.RESEND_COOLDOWN_SECONDS
                                            statusMessage = "A new 6-digit SMS OTP was sent to $maskedTarget."
                                        },
                                        onInstantAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        }
                                    )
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
                                    .testTag("resend_otp_button")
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
