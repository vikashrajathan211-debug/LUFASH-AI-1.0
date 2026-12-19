package com.example.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.auth.attemptAutoSignIn
import com.example.data.auth.onGoogleSignInClicked
import com.example.data.auth.signOutUser
import com.example.data.model.SessionMode
import com.example.ui.components.CinematicStudioBackground
import com.example.ui.screens.CreationsScreen
import com.example.ui.screens.EmailOtpLoginScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PhoneOtpLoginScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.VideoPreviewScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable

@Serializable data object WorkspaceRoute
@Serializable data object CreationsRoute
@Serializable data object ProfileRoute
@Serializable data object PlayerRoute
@Serializable data object LinkPhoneRoute

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var firebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var customTokenEmail by remember { mutableStateOf("") }
    var isGuestMode by remember { mutableStateOf(false) }
    var showPhoneLogin by remember { mutableStateOf(false) }
    var showEmailLogin by remember { mutableStateOf(false) }
    var authRefreshTick by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            firebaseUser = auth.currentUser
            if (auth.currentUser != null) {
                isGuestMode = false
                showPhoneLogin = false
                showEmailLogin = false
            } else {
                customTokenEmail = ""
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(firebaseUser?.uid, authRefreshTick) {
        val user = firebaseUser
        if (user == null) {
            customTokenEmail = ""
        } else if (!user.email.isNullOrBlank()) {
            customTokenEmail = user.email.orEmpty()
        } else {
            customTokenEmail = try {
                val tokenResult = user.getIdToken(false).await()
                (tokenResult.claims["email"] as? String).orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        }
    }

    LaunchedEffect(Unit) {
        if (firebaseUser == null && !isGuestMode) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    firebaseUser = Firebase.auth.currentUser
                    isGuestMode = false
                },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val sessionMode: SessionMode = remember(firebaseUser, customTokenEmail, isGuestMode, authRefreshTick) {
        val user = firebaseUser
        when {
            user != null -> user.toAuthenticatedSession(fallbackEmail = customTokenEmail)
            isGuestMode -> SessionMode.Guest
            else -> SessionMode.Unauthenticated
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Persistent live animated studio background behind every screen
        CinematicStudioBackground(modifier = Modifier.fillMaxSize())

        when (sessionMode) {
            SessionMode.Unauthenticated, SessionMode.Loading -> {
                when {
                    showPhoneLogin -> {
                        PhoneOtpLoginScreen(
                            isLinkingMode = false,
                            onBack = { showPhoneLogin = false },
                            onAuthSuccess = {
                                firebaseUser = Firebase.auth.currentUser
                                isGuestMode = false
                                showPhoneLogin = false
                            }
                        )
                    }

                    showEmailLogin -> {
                        EmailOtpLoginScreen(
                            onBack = { showEmailLogin = false },
                            onAuthSuccess = {
                                firebaseUser = Firebase.auth.currentUser
                                isGuestMode = false
                                showEmailLogin = false
                            }
                        )
                    }

                    else -> {
                        LoginScreen(
                            onGoogleAuthSuccess = {
                                firebaseUser = Firebase.auth.currentUser
                                isGuestMode = false
                            },
                            onContinueWithMobile = {
                                showPhoneLogin = true
                            },
                            onContinueWithEmail = {
                                showEmailLogin = true
                            },
                            onContinueAsGuest = {
                                isGuestMode = true
                            }
                        )
                    }
                }
            }

            is SessionMode.Guest, is SessionMode.Authenticated -> {
                val uid = (sessionMode as? SessionMode.Authenticated)?.uid
                val sessionKey = uid ?: "guest_preview"

                key(sessionKey) {
                    val studioViewModel: StudioViewModel = viewModel(
                        key = sessionKey,
                        factory = StudioViewModel.provideFactory(currentUserId = uid)
                    )

                    MainStudioScaffold(
                        sessionMode = sessionMode,
                        viewModel = studioViewModel,
                        onRefreshAuthProfile = {
                            firebaseUser = Firebase.auth.currentUser
                            authRefreshTick += 1
                        },
                        onSignInFromGuest = { onSuccess, onError ->
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    firebaseUser = Firebase.auth.currentUser
                                    isGuestMode = false
                                    onSuccess()
                                },
                                onAuthError = onError,
                                scope = scope,
                                onAuthCancelled = { onError("") }
                            )
                        },
                        onSignOut = {
                            if (sessionMode is SessionMode.Guest) {
                                isGuestMode = false
                            } else {
                                signOutUser(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = {
                                        firebaseUser = null
                                        isGuestMode = false
                                        showPhoneLogin = false
                                        showEmailLogin = false
                                    }
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MainStudioScaffold(
    sessionMode: SessionMode,
    viewModel: StudioViewModel,
    onRefreshAuthProfile: () -> Unit,
    onSignInFromGuest: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val workspace by viewModel.workspace.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val creationsState by viewModel.creationsState.collectAsStateWithLifecycle()
    val jobsState by viewModel.jobsState.collectAsStateWithLifecycle()
    val guestPrompt by viewModel.guestPrompt.collectAsStateWithLifecycle()
    val activePreview by viewModel.activePreviewCreation.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    if (guestPrompt.visible) {
        GuestSignInPromptDialog(
            featureName = guestPrompt.featureName,
            onDismiss = viewModel::dismissGuestPrompt,
            onSignInWithGoogle = {
                onSignInFromGuest(
                    { viewModel.dismissGuestPrompt() },
                    { /* error or cancelled handled gracefully */ }
                )
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            NavHost(
                navController = navController,
                startDestination = WorkspaceRoute,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
            ) {
                composable<WorkspaceRoute> {
                    WorkspaceScreen(
                        viewModel = viewModel,
                        sessionMode = sessionMode,
                        workspace = workspace,
                        generationState = generationState,
                        onNavigateToPreview = { navController.navigate(PlayerRoute) },
                        onOpenCreations = { navController.navigate(CreationsRoute) },
                        onOpenSettings = { navController.navigate(ProfileRoute) },
                        onOpenProfile = { navController.navigate(ProfileRoute) }
                    )
                }

                composable<CreationsRoute> {
                    CreationsScreen(
                        viewModel = viewModel,
                        creationsState = creationsState,
                        onBack = { navController.popBackStack() },
                        onOpenPreview = { creation ->
                            viewModel.openCreationInPreview(creation)
                            navController.navigate(PlayerRoute)
                        },
                        onRequestSignIn = { feature -> viewModel.requestGuestPrompt(feature) },
                        onGoToCreate = {
                            navController.popBackStack(WorkspaceRoute, inclusive = false)
                        }
                    )
                }

                composable<ProfileRoute> {
                    ProfileSettingsScreen(
                        sessionMode = sessionMode,
                        engines = workspace.availableEngines,
                        selectedEngineId = workspace.selectedEngineId,
                        recentJobs = jobsState,
                        onBack = { navController.popBackStack() },
                        onSelectEngine = viewModel::selectEngine,
                        onLinkPhoneClick = { navController.navigate(LinkPhoneRoute) },
                        onSignInClick = {
                            onSignInFromGuest({}, {})
                        },
                        onSignOutClick = onSignOut
                    )
                }

                composable<LinkPhoneRoute> {
                    PhoneOtpLoginScreen(
                        isLinkingMode = true,
                        onBack = { navController.popBackStack() },
                        onAuthSuccess = {
                            onRefreshAuthProfile()
                            navController.popBackStack()
                        }
                    )
                }

                composable<PlayerRoute> {
                    VideoPreviewScreen(
                        viewModel = viewModel,
                        creation = activePreview,
                        onBack = { navController.popBackStack() },
                        onGenerateAgain = {
                            viewModel.resetGenerationState()
                            navController.popBackStack(WorkspaceRoute, inclusive = false)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GuestSignInPromptDialog(
    featureName: String,
    onDismiss: () -> Unit,
    onSignInWithGoogle: () -> Unit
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
                    imageVector = Icons.Filled.Lock,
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
                text = "Sign In Required",
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$featureName is unavailable in Guest Mode.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Sign in to unlock AI video generation and your cloud My Creations library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSignInWithGoogle,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = StudioBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Continue with Google",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Keep Exploring", color = TextSecondary)
            }
        }
    )
}

private fun FirebaseUser.toAuthenticatedSession(
    fallbackEmail: String = ""
): SessionMode.Authenticated =
    SessionMode.Authenticated(
        uid = uid,
        displayName = displayName.orEmpty(),
        email = email.orEmpty().ifBlank { fallbackEmail },
        photoUrl = photoUrl?.toString(),
        phoneNumber = phoneNumber.orEmpty()
    )
