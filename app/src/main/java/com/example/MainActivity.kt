package com.example

import android.Manifest
import android.app.Application
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.security.AuthHelper
import com.example.security.configureAppCheck
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.MunaAITheme
import com.example.ui.theme.ObsidianBlack
import com.example.utils.PermissionsHelper
import com.example.viewmodel.MunaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        setContent {
            MunaAITheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = ObsidianBlack
                ) {
                    MunaRootApp()
                }
            }
        }
    }
}

@Composable
fun MunaRootApp() {
    val authFlow = remember { AuthHelper.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen()
    } else {
        key(user.uid) {
            val context = LocalContext.current
            val application = context.applicationContext as Application
            val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }
            val firestore = remember(databaseId) { FirebaseFirestore.getInstance(databaseId) }
            val viewModel: MunaViewModel = viewModel(
                key = user.uid,
                factory = MunaViewModel.factory(
                    application = application,
                    firestore = firestore,
                    auth = Firebase.auth,
                    user = user
                )
            )
            MunaAssistantApp(
                currentUser = user,
                viewModel = viewModel
            )
        }
    }
}

@Composable
fun MunaAssistantApp(
    currentUser: FirebaseUser,
    viewModel: MunaViewModel
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onMicPermissionResult(granted)
    }

    DisposableEffect(lifecycleOwner, currentUser.uid) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppPaused()
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    NavHost(
        navController = navController,
        startDestination = ROUTE_HOME,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() }
    ) {
        composable(ROUTE_HOME) {
            HomeScreen(
                uiState = uiState,
                onPowerToggle = viewModel::togglePower,
                onMicTapped = {
                    viewModel.onMicrophoneButtonTapped {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onOpenSettings = {
                    navController.navigate(ROUTE_SETTINGS) {
                        launchSingleTop = true
                    }
                },
                onRequestMicPermission = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenAppSettings = {
                    PermissionsHelper.openAppSettings(context)
                },
                onDismissRationale = viewModel::dismissPermissionRationale,
                onClearError = viewModel::clearError,
                onUploadDashboardLogo = viewModel::updateDashboardLogo,
                onUploadDashboardVideo = viewModel::updateDashboardVideo,
                onClearDashboardVideo = viewModel::clearDashboardVideo,
                onRestoreDashboardMedia = viewModel::restoreDefaultDashboardMedia
            )
        }

        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                uiState = uiState,
                onBack = { navController.popBackStack() },
                onSelectVoice = viewModel::updateVoice,
                onSelectLanguage = viewModel::updateLanguage,
                onToggleSoundEffects = viewModel::setSoundEffectsEnabled,
                onToggleAutoReconnect = viewModel::setAutoReconnectEnabled,
                onToggleAnimations = viewModel::setAnimationsEnabled,
                onPickDefaultAvatar = viewModel::updateCustomDefaultAvatar,
                onPickHappyAvatar = viewModel::updateCustomHappyAvatar,
                onResetAvatars = viewModel::resetAvatars,
                onRequestMicPermission = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onOpenAppSettings = {
                    PermissionsHelper.openAppSettings(context)
                },
                onSignOut = {
                    scope.launch {
                        viewModel.prepareForSignOut()
                        AuthHelper.signOut(context)
                    }
                }
            )
        }
    }
}
