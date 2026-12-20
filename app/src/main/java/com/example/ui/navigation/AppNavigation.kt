package com.example.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.material3.CircularProgressIndicator
import com.example.data.auth.AdminAuthClient
import com.example.data.auth.onGoogleSignInClicked
import com.example.data.auth.shouldForceSignOutOnTokenError
import com.example.data.auth.signOutUser
import com.example.data.model.SessionMode
import com.google.firebase.auth.FirebaseAuthException
import com.example.ui.components.CinematicStudioBackground
import com.example.ui.components.GlassBrushes
import com.example.ui.components.GlassGradientButton
import com.example.ui.components.GlassIconBadge
import com.example.ui.components.isLowPerformanceOrReducedMotion
import com.example.ui.screens.CreationsScreen
import com.example.ui.screens.DeviceCompatibilityScreen
import com.example.ui.screens.EmailOtpLoginScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.PhoneOtpLoginScreen
import com.example.ui.screens.ProfileSettingsScreen
import com.example.ui.screens.VideoPreviewScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.GlassBorderCool
import com.example.ui.theme.GlassPureWhite
import com.example.ui.theme.TextOnGradient
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable

@Serializable data object WorkspaceRoute
@Serializable data object CreationsRoute
@Serializable data object ProfileRoute
@Serializable data object PlayerRoute
@Serializable data object LinkPhoneRoute
@Serializable data object DeviceCompatibilityRoute

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var firebaseUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var authStateInitialized by remember { mutableStateOf(Firebase.auth.currentUser != null) }
    var customTokenEmail by remember { mutableStateOf("") }
    var isAdminSession by remember { mutableStateOf(false) }
    var adminDisplayName by remember { mutableStateOf("") }
    var sessionAuthMethod by remember { mutableStateOf("") }
    var sessionErrorNotice by remember { mutableStateOf<String?>(null) }
    var isGuestMode by remember { mutableStateOf(false) }
    var showPhoneLogin by remember { mutableStateOf(false) }
    var showEmailLogin by remember { mutableStateOf(false) }
    var authRefreshTick by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val current = auth.currentUser
            firebaseUser = current
            authStateInitialized = true
            if (current != null) {
                sessionErrorNotice = null
                isGuestMode = false
                showPhoneLogin = false
                showEmailLogin = false
            } else {
                customTokenEmail = ""
                isAdminSession = false
                adminDisplayName = ""
                sessionAuthMethod = ""
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(firebaseUser?.uid, authRefreshTick) {
        val user = firebaseUser
        if (user == null) {
            customTokenEmail = ""
            isAdminSession = false
            adminDisplayName = ""
            sessionAuthMethod = ""
        } else {
            val claims = try {
                // Firebase SDK automatically refreshes expired access tokens transparently.
                user.getIdToken(false).await().claims
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseAuthException) {
                if (shouldForceSignOutOnTokenError(e.errorCode)) {
                    sessionErrorNotice = "Your session expired or was revoked (${e.errorCode}). Please sign in again."
                    Firebase.auth.signOut()
                    return@LaunchedEffect
                }
                emptyMap()
            } catch (_: Exception) {
                // Never sign out on transient/offline errors — preserve persistent session.
                emptyMap()
            }
            customTokenEmail = if (!user.email.isNullOrBlank()) {
                user.email.orEmpty()
            } else {
                (claims["email"] as? String).orEmpty()
            }
            isAdminSession = AdminAuthClient.hasAdminRoleClaim(claims)
            adminDisplayName = (claims["admin_name"] as? String).orEmpty()
            sessionAuthMethod = (claims["owner_auth"] as? String).orEmpty()
        }
    }

    val sessionMode: SessionMode = remember(
        firebaseUser,
        authStateInitialized,
        customTokenEmail,
        isAdminSession,
        adminDisplayName,
        sessionAuthMethod,
        isGuestMode,
        authRefreshTick
    ) {
        val user = firebaseUser
        when {
            user != null -> user.toAuthenticatedSession(
                fallbackEmail = customTokenEmail,
                isAdmin = isAdminSession,
                adminName = adminDisplayName,
                authMethod = sessionAuthMethod
            )
            !authStateInitialized -> SessionMode.Loading
            isGuestMode -> SessionMode.Guest
            else -> SessionMode.Unauthenticated
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Persistent live animated white glass background behind every screen
        CinematicStudioBackground(modifier = Modifier.fillMaxSize())

        when (sessionMode) {
            SessionMode.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = AccentViolet,
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp
                    )
                }
            }

            SessionMode.Unauthenticated -> {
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
                            initialError = sessionErrorNotice,
                            onGoogleAuthSuccess = {
                                sessionErrorNotice = null
                                firebaseUser = Firebase.auth.currentUser
                                isGuestMode = false
                                authRefreshTick += 1
                            },
                            onContinueWithMobile = {
                                showPhoneLogin = true
                            },
                            onContinueWithEmail = {
                                showEmailLogin = true
                            },
                            onContinueAsGuest = {
                                isGuestMode = true
                            },
                            onAdminAuthSuccess = {
                                sessionErrorNotice = null
                                firebaseUser = Firebase.auth.currentUser
                                isGuestMode = false
                                authRefreshTick += 1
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
                                    sessionErrorNotice = null
                                    firebaseUser = Firebase.auth.currentUser
                                    isGuestMode = false
                                    authRefreshTick += 1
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
                                val wasAdmin = (sessionMode as? SessionMode.Authenticated)?.isAdmin == true
                                scope.launch {
                                    if (wasAdmin) {
                                        AdminAuthClient.revokeAdminSessionOnBackend()
                                    }
                                    signOutUser(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = {
                                            firebaseUser = null
                                            isAdminSession = false
                                            adminDisplayName = ""
                                            sessionAuthMethod = ""
                                            isGuestMode = false
                                            showPhoneLogin = false
                                            showEmailLogin = false
                                        }
                                    )
                                }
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
    val context = LocalContext.current
    val reducedMotion = remember(context) { isLowPerformanceOrReducedMotion(context) }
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

    val snackScope = rememberCoroutineScope()
    if (guestPrompt.visible) {
        GuestSignInPromptDialog(
            featureName = guestPrompt.featureName,
            onDismiss = viewModel::dismissGuestPrompt,
            onSignInWithGoogle = {
                onSignInFromGuest(
                    { viewModel.dismissGuestPrompt() },
                    { msg ->
                        if (msg.isNotBlank()) {
                            snackScope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }
                )
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = GlassPureWhite.copy(alpha = 0.96f),
                    contentColor = TextPrimary,
                    actionColor = AccentViolet,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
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
                enterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                initialScale = 0.97f
                            ) +
                            slideInHorizontally(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                initialOffsetX = { it / 18 }
                            )
                    }
                },
                exitTransition = {
                    if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                            scaleOut(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetScale = 0.98f
                            ) +
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                targetOffsetX = { -it / 26 }
                            )
                    }
                },
                popEnterTransition = {
                    if (reducedMotion) {
                        EnterTransition.None
                    } else {
                        fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                animationSpec = tween(260, easing = FastOutSlowInEasing),
                                initialScale = 0.98f
                            ) +
                            slideInHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                initialOffsetX = { -it / 26 }
                            )
                    }
                },
                popExitTransition = {
                    if (reducedMotion) {
                        ExitTransition.None
                    } else {
                        fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                            scaleOut(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetScale = 0.97f
                            ) +
                            slideOutHorizontally(
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                targetOffsetX = { it / 18 }
                            )
                    }
                },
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
                        onOpenDeviceCompatibility = { navController.navigate(DeviceCompatibilityRoute) },
                        onSignInClick = {
                            onSignInFromGuest({}, { msg ->
                                if (msg.isNotBlank()) {
                                    snackScope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            })
                        },
                        onSignOutClick = onSignOut
                    )
                }

                composable<DeviceCompatibilityRoute> {
                    DeviceCompatibilityScreen(
                        onBack = { navController.popBackStack() }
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
        containerColor = GlassPureWhite,
        shape = RoundedCornerShape(24.dp),
        icon = {
            GlassIconBadge(
                icon = Icons.Filled.Lock,
                contentDescription = null,
                containerSize = 48.dp,
                iconSize = 24.dp,
                tint = AccentViolet,
                gradient = GlassBrushes.iconSoftVioletPink,
                shape = RoundedCornerShape(16.dp)
            )
        },
        title = {
            Text(
                text = "Sign In Required",
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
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
            GlassGradientButton(
                onClick = onSignInWithGoogle,
                height = 48.dp,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = null,
                    tint = TextOnGradient,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Continue with Google",
                    color = TextOnGradient,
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
    fallbackEmail: String = "",
    isAdmin: Boolean = false,
    adminName: String = "",
    authMethod: String = ""
): SessionMode.Authenticated =
    SessionMode.Authenticated(
        uid = uid,
        displayName = displayName.orEmpty(),
        email = email.orEmpty().ifBlank { fallbackEmail },
        photoUrl = photoUrl?.toString(),
        phoneNumber = phoneNumber.orEmpty(),
        isAdmin = isAdmin,
        adminName = adminName,
        authMethod = authMethod
    )
