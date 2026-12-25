package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GeminiRepository
import com.example.data.SettingsRepository
import com.example.data.StudyRepository
import com.example.data.configureAppCheck
import com.example.service.AlarmScheduler
import com.example.service.DeviceControlHelper
import com.example.service.TtsManager
import com.example.ui.AppViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.screens.AssistantChatScreen
import com.example.ui.screens.CameraPreviewScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.PlannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TimerScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.AIStudyFlowTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class MainTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    PLANNER("planner", R.string.nav_planner, Icons.Rounded.CalendarMonth, Icons.Outlined.CalendarMonth),
    TIMER("timer", R.string.nav_timer, Icons.Rounded.Timer, Icons.Outlined.Timer),
    ASSISTANT("assistant", R.string.nav_assistant, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    TOOLS("tools", R.string.nav_tools, Icons.Rounded.Build, Icons.Outlined.Build),
}

private enum class OverlayScreen {
    NONE,
    CAMERA,
    PERMISSIONS,
    SETTINGS,
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent BEFORE Compose UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        // Warm up channels & read current battery level
        AlarmScheduler.ensureAlarmChannel(this)
        DeviceControlHelper.getBatteryStatus(this)
        TtsManager.ensureInitialized(this)

        enableEdgeToEdge()
        setContent {
            AIStudyFlowTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            val viewModel: AppViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        AppViewModel(
                            studyRepository = StudyRepository(db),
                            settingsRepository = SettingsRepository(app),
                            geminiRepository = GeminiRepository(),
                            currentUserId = user.uid,
                        )
                    }
                },
            )
            StudyFlowMainShell(
                viewModel = viewModel,
                userName = user.displayName ?: "Scholar",
                userEmail = user.email.orEmpty(),
            )
        }
    }
}

@Composable
private fun StudyFlowMainShell(
    viewModel: AppViewModel,
    userName: String,
    userEmail: String,
) {
    var selectedTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var overlay by remember { mutableStateOf(OverlayScreen.NONE) }
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()

    LaunchedEffect(prefs.speechRate, prefs.voicePitch, prefs.voiceLocale) {
        TtsManager.setSpeechRate(prefs.speechRate)
        TtsManager.setVoicePitch(prefs.voicePitch)
        TtsManager.setLocalePreference(prefs.voiceLocale)
    }

    LaunchedEffect(feedback) {
        feedback?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearFeedback()
        }
    }

    val backdropBrush = Brush.verticalGradient(
        0f to MaterialTheme.colorScheme.background,
        1f to MaterialTheme.colorScheme.surfaceContainerLowest,
    )

    if (overlay == OverlayScreen.CAMERA) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropBrush),
        ) {
            CameraPreviewScreen(onBack = { overlay = OverlayScreen.NONE })
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail && overlay == OverlayScreen.NONE) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail && overlay == OverlayScreen.NONE) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp),
                    ) {
                        when (overlay) {
                            OverlayScreen.PERMISSIONS -> PermissionsScreen(onBack = { overlay = OverlayScreen.NONE })
                            OverlayScreen.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                userEmail = userEmail,
                                onBack = { overlay = OverlayScreen.NONE },
                            )
                            OverlayScreen.CAMERA -> {}
                            OverlayScreen.NONE -> when (selectedTab) {
                                MainTab.DASHBOARD -> DashboardScreen(
                                    viewModel = viewModel,
                                    userName = userName,
                                    onNavigateToPermissions = { overlay = OverlayScreen.PERMISSIONS },
                                )
                                MainTab.PLANNER -> PlannerScreen(viewModel = viewModel)
                                MainTab.TIMER -> TimerScreen(viewModel = viewModel)
                                MainTab.ASSISTANT -> AssistantChatScreen(viewModel = viewModel)
                                MainTab.TOOLS -> ToolsScreen(
                                    viewModel = viewModel,
                                    onOpenCamera = { overlay = OverlayScreen.CAMERA },
                                    onOpenPermissions = { overlay = OverlayScreen.PERMISSIONS },
                                    onOpenSettings = { overlay = OverlayScreen.SETTINGS },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
