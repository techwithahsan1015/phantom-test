package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GameMode
import com.example.data.PhantomRepository
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.isFirebaseInitialized
import com.example.data.performSignOut
import com.example.ui.PhantomViewModel
import com.example.ui.components.TacticalBackground
import com.example.ui.screens.ArBattleScreen
import com.example.ui.screens.ArenaCalibrationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraPermissionScreen
import com.example.ui.screens.CreateRoomScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.JoinRoomScreen
import com.example.ui.screens.LeaderboardScreen
import com.example.ui.screens.LobbyScreen
import com.example.ui.screens.MatchResultScreen
import com.example.ui.screens.OfflinePracticeShell
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.AbyssVoid
import com.example.ui.theme.GlassPanel
import com.example.ui.theme.IceWhite
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OnNeonDark
import com.example.ui.theme.PhantomStrikeTheme
import com.example.ui.theme.SteelSlate
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppScreen {
    DASHBOARD,
    PROFILE,
    LEADERBOARD,
    CREATE_ROOM,
    JOIN_ROOM,
    LOBBY,
    CAMERA_PERMISSION,
    CALIBRATION,
    BATTLE,
    MATCH_RESULT,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            PhantomStrikeTheme {
                PhantomAppRoot()
            }
        }
    }
}

@Composable
private fun PhantomAppRoot() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseInitialized(context) }
    var splashDone by rememberSaveable { mutableStateOf(false) }
    var offlineMode by rememberSaveable { mutableStateOf(false) }
    var currentUser by remember {
        mutableStateOf(
            if (firebaseReady) {
                try { Firebase.auth.currentUser } catch (_: Exception) { null }
            } else {
                null
            }
        )
    }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            return@DisposableEffect onDispose {}
        }
        val auth = try {
            Firebase.auth
        } catch (_: Exception) {
            return@DisposableEffect onDispose {}
        }
        val listener = FirebaseAuth.AuthStateListener { a ->
            currentUser = a.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    if (!splashDone) {
        SplashScreen(onFinished = { splashDone = true })
    } else if (offlineMode) {
        OfflinePracticeShell(onExitOffline = { offlineMode = false })
    } else if (currentUser == null) {
        AuthScreen(
            firebaseReady = firebaseReady,
            onAuthSuccess = {
                currentUser = if (firebaseReady) {
                    try { Firebase.auth.currentUser } catch (_: Exception) { null }
                } else {
                    null
                }
            },
            onPlayOfflinePractice = { offlineMode = true }
        )
    } else {
        val user = currentUser!!
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                displayNameHint = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    displayNameHint: String?
) {
    val vm: PhantomViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                PhantomViewModel(
                    repository = PhantomRepository(db),
                    currentUserId = currentUserId,
                    displayNameHint = displayNameHint
                )
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val historyState by vm.matchHistoryState.collectAsStateWithLifecycle()
    val leaderboardState by vm.leaderboardState.collectAsStateWithLifecycle()
    val myRoomsState by vm.myRoomsState.collectAsStateWithLifecycle()
    val activeRoom by vm.activeRoom.collectAsStateWithLifecycle()
    val roomPlayers by vm.roomPlayers.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val battleHud by vm.battleState.collectAsStateWithLifecycle()
    val lastResult by vm.lastResult.collectAsStateWithLifecycle()
    val cameraGranted by vm.cameraGranted.collectAsStateWithLifecycle()
    val pendingMode by vm.pendingBattleMode.collectAsStateWithLifecycle()
    val activeRoomCode by vm.activeRoomCode.collectAsStateWithLifecycle()
    val isBusy by vm.isBusy.collectAsStateWithLifecycle()
    val toastMessage by vm.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearToast()
        }
    }

    val profile = (profileState as? UiState.Success)?.data
        ?: UserProfile(id = currentUserId, userId = currentUserId, callsign = displayNameHint ?: "Operator")
    val activeRooms = (myRoomsState as? UiState.Success)?.data.orEmpty()

    var screen by rememberSaveable { mutableStateOf(AppScreen.DASHBOARD) }
    var showOnboarding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(profileState) {
        val loaded = (profileState as? UiState.Success)?.data
        if (loaded != null && !loaded.onboardingDone && screen == AppScreen.DASHBOARD) {
            showOnboarding = true
        }
    }

    fun launchArenaFlow(mode: GameMode, roomCode: String = "") {
        vm.setPendingMode(mode)
        if (roomCode.isNotBlank()) vm.attachToRoom(roomCode)
        screen = AppScreen.CAMERA_PERMISSION
    }

    fun enterBattle() {
        vm.startBattle(mode = pendingMode, roomCode = activeRoomCode)
        screen = AppScreen.BATTLE
    }

    if (showOnboarding) {
        OnboardingScreen(
            onComplete = {
                showOnboarding = false
                vm.markOnboardingDone()
            }
        )
        return
    }

    val showBottomBar = screen in listOf(
        AppScreen.DASHBOARD,
        AppScreen.LEADERBOARD,
        AppScreen.PROFILE
    )

    when (screen) {
        AppScreen.CREATE_ROOM -> CreateRoomScreen(
            isBusy = isBusy,
            onCreate = { mode, maxPlayers ->
                vm.createRoom(mode, maxPlayers) { screen = AppScreen.LOBBY }
            },
            onBack = { screen = AppScreen.DASHBOARD }
        )

        AppScreen.JOIN_ROOM -> JoinRoomScreen(
            isBusy = isBusy,
            activeRooms = activeRooms,
            onJoin = { code -> vm.joinRoom(code) { screen = AppScreen.LOBBY } },
            onBack = { screen = AppScreen.DASHBOARD }
        )

        AppScreen.LOBBY -> LobbyScreen(
            room = activeRoom,
            players = roomPlayers,
            currentUserId = currentUserId,
            isCalibrated = anchor.qrLocked,
            onCopyCode = { code -> vm.showToast("Room code $code copied") },
            onToggleReady = { vm.toggleReady() },
            onCalibrate = { screen = AppScreen.CAMERA_PERMISSION },
            onStartMatch = {
                vm.startRoomMatch {
                    screen = AppScreen.CAMERA_PERMISSION
                }
            },
            onLeave = { vm.leaveCurrentRoom { screen = AppScreen.DASHBOARD } }
        )

        AppScreen.CAMERA_PERMISSION -> CameraPermissionScreen(
            onPermissionResult = { granted ->
                vm.setCameraGranted(granted)
                screen = AppScreen.CALIBRATION
            },
            onContinueSimulated = {
                vm.setCameraGranted(false)
                screen = AppScreen.CALIBRATION
            },
            onBack = {
                screen = if (activeRoomCode.isNotBlank()) AppScreen.LOBBY else AppScreen.DASHBOARD
            }
        )

        AppScreen.CALIBRATION -> ArenaCalibrationScreen(
            cameraEnabled = cameraGranted,
            initialAnchor = anchor,
            onSaveAnchor = { yaw, pitch, scale, locked ->
                vm.updateCalibration(yaw, pitch, scale, locked)
            },
            onDeployBattle = { enterBattle() },
            onBack = {
                screen = if (activeRoomCode.isNotBlank()) AppScreen.LOBBY else AppScreen.DASHBOARD
            }
        )

        AppScreen.BATTLE -> ArBattleScreen(
            hud = battleHud,
            hapticsEnabled = profile.hapticsEnabled,
            overlayIntensity = profile.arOverlayIntensity / 100f,
            targetScale = anchor.scaleFactor,
            onFire = { x, y -> vm.fireAt(x, y) },
            onToggleAim = { vm.toggleAim() },
            onReload = { vm.triggerReload() },
            onExitBattle = { vm.endBattleEarly() },
            onMatchComplete = { screen = AppScreen.MATCH_RESULT },
            onSelectWeapon = { vm.selectWeapon(it) }
        )

        AppScreen.MATCH_RESULT -> MatchResultScreen(
            summary = lastResult,
            onPlayAgain = { enterBattle() },
            onReturnLobby = { screen = AppScreen.LOBBY },
            onBackDashboard = {
                vm.stopBattleLoop()
                screen = AppScreen.DASHBOARD
            }
        )

        AppScreen.SETTINGS -> SettingsScreen(
            profile = profile,
            cameraGranted = cameraGranted,
            onSaveSettings = { sound, haptics, intensity ->
                vm.updateSettings(sound, haptics, intensity)
            },
            onSignOut = {
                performSignOut(
                    credentialManager = credentialManager,
                    scope = scope
                )
            },
            onBack = { screen = AppScreen.DASHBOARD }
        )

        AppScreen.DASHBOARD,
        AppScreen.LEADERBOARD,
        AppScreen.PROFILE -> Scaffold(
            containerColor = AbyssVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = GlassPanel,
                        contentColor = IceWhite,
                        actionColor = NeonCyan
                    )
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    NavigationBar(
                        containerColor = GlassPanel,
                        contentColor = IceWhite,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = OnNeonDark,
                            selectedTextColor = NeonCyan,
                            indicatorColor = NeonCyan,
                            unselectedIconColor = SteelSlate,
                            unselectedTextColor = SteelSlate
                        )
                        NavigationBarItem(
                            selected = screen == AppScreen.DASHBOARD,
                            onClick = { screen = AppScreen.DASHBOARD },
                            icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                            label = { Text("HOME", style = MaterialTheme.typography.labelSmall) },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_home")
                        )
                        NavigationBarItem(
                            selected = false,
                            onClick = { launchArenaFlow(GameMode.PRACTICE) },
                            icon = { Icon(Icons.Default.MyLocation, contentDescription = "Play AR") },
                            label = { Text("PLAY", style = MaterialTheme.typography.labelSmall) },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_play")
                        )
                        NavigationBarItem(
                            selected = screen == AppScreen.LEADERBOARD,
                            onClick = { screen = AppScreen.LEADERBOARD },
                            icon = { Icon(Icons.Default.EmojiEvents, contentDescription = "Ranks") },
                            label = { Text("RANKS", style = MaterialTheme.typography.labelSmall) },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_ranks")
                        )
                        NavigationBarItem(
                            selected = screen == AppScreen.PROFILE,
                            onClick = { screen = AppScreen.PROFILE },
                            icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                            label = { Text("PROFILE", style = MaterialTheme.typography.labelSmall) },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_profile")
                        )
                    }
                }
            }
        ) { innerPadding ->
            TacticalBackground(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                ) {
                    when (screen) {
                        AppScreen.DASHBOARD -> DashboardScreen(
                            profile = profile,
                            activeRooms = activeRooms,
                            onPlayNow = { launchArenaFlow(GameMode.PRACTICE) },
                            onPracticeMode = { launchArenaFlow(GameMode.PRACTICE) },
                            onCreateRoom = { screen = AppScreen.CREATE_ROOM },
                            onJoinRoom = { screen = AppScreen.JOIN_ROOM },
                            onOpenCalibration = { screen = AppScreen.CAMERA_PERMISSION },
                            onOpenLeaderboard = { screen = AppScreen.LEADERBOARD },
                            onOpenProfile = { screen = AppScreen.PROFILE },
                            onOpenSettings = { screen = AppScreen.SETTINGS },
                            onSelectMode = { mode ->
                                if (mode.isMultiplayer) {
                                    screen = AppScreen.CREATE_ROOM
                                } else {
                                    launchArenaFlow(mode)
                                }
                            },
                            onResumeRoom = { code ->
                                vm.attachToRoom(code)
                                screen = AppScreen.LOBBY
                            }
                        )

                        AppScreen.LEADERBOARD -> LeaderboardScreen(
                            leaderboardState = leaderboardState,
                            currentUserId = currentUserId
                        )

                        AppScreen.PROFILE -> ProfileScreen(
                            profile = profile,
                            historyState = historyState,
                            isBusy = isBusy,
                            onSaveIdentity = { callsign, avatar -> vm.updateIdentity(callsign, avatar) }
                        )

                        else -> Unit
                    }
                }
            }
        }
    }
}
