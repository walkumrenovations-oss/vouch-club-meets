package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.performSignOut
import com.example.data.ClubRepository
import com.example.data.ClubRoutes
import com.example.data.DeviceLocationHelper
import com.example.data.LiveDeviceSnapshot
import com.example.data.UiState
import com.example.ui.VouchViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BannedScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.LiveDeviceScreen
import com.example.ui.screens.MatchesScreen
import com.example.ui.screens.OnboardingGateScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.VideoCallScreen
import com.example.ui.theme.VouchTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            VouchTheme(darkTheme = true) {
                VouchRootApp()
            }
        }
    }
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val CLUB_TABS = listOf(
    NavTab(ClubRoutes.DISCOVER, "Discover", Icons.Rounded.Explore, Icons.Outlined.Explore),
    NavTab(ClubRoutes.MATCHES, "Matches", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NavTab(ClubRoutes.LIVE, "Live", Icons.Rounded.Radar, Icons.Outlined.Radar),
    NavTab(ClubRoutes.PASS, "My Pass", Icons.Rounded.Badge, Icons.Outlined.Badge)
)

@Composable
private fun VouchRootApp() {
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
            AuthenticatedClubShell(
                currentUserId = user.uid,
                currentUserName = user.displayName.orEmpty(),
                currentUserEmail = user.email,
                currentUserPhotoUrl = user.photoUrl?.toString()
            )
        }
    }
}

@Composable
private fun AuthenticatedClubShell(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String?,
    currentUserPhotoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: VouchViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) { "APPLICATION_KEY missing" }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                VouchViewModel(
                    repository = ClubRepository(db),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    initialPhotoUrl = currentUserPhotoUrl
                )
            }
        }
    )

    val profileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val deviceState by viewModel.myDeviceState.collectAsStateWithLifecycle()
    val cityMembersState by viewModel.cityMembersState.collectAsStateWithLifecycle()
    val matchesState by viewModel.matchesState.collectAsStateWithLifecycle()
    val reportsState by viewModel.myReportsState.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCallState.collectAsStateWithLifecycle()
    val sharedLocationsState by viewModel.allSharedLocationsState.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val activeLiveLocationsState by viewModel.activeMatchLiveLocationsState.collectAsStateWithLifecycle()
    val activeMatchCallsState by viewModel.activeMatchCallsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    val doSignOut: () -> Unit = {
        performSignOut(credentialManager, scope)
    }

    var pendingGpsUpdate by remember { mutableStateOf<LiveDeviceSnapshot?>(null) }

    val runLiveRefresh: () -> Unit = {
        scope.launch {
            viewModel.showBanner("Checking fresh high-accuracy GPS…")
            val result = DeviceLocationHelper.fetchLiveLocation(context)
            result.onSuccess { snap ->
                val curProfile = (profileState as? UiState.Success)?.data
                val curDevice = (deviceState as? UiState.Success)?.data
                val jumpKm = if (curDevice != null && (curDevice.latitude != 0.0 || curDevice.longitude != 0.0)) {
                    DeviceLocationHelper.haversineKm(curDevice.latitude, curDevice.longitude, snap.latitude, snap.longitude)
                } else 0.0

                val suspiciousJump = curProfile != null && (jumpKm > 80.0 || snap.isMockLocation)
                if (suspiciousJump) {
                    pendingGpsUpdate = snap
                } else {
                    viewModel.refreshLiveLocation(snap)
                }
            }.onFailure { err ->
                viewModel.showBanner(err.localizedMessage ?: "Unable to obtain a fresh GPS fix. Use 'Correct City'.")
            }
        }
    }

    val runCorrectCity: (String) -> Unit = { cityQuery ->
        scope.launch {
            val res = DeviceLocationHelper.geocodeCity(context, cityQuery)
            res.onSuccess { snap ->
                viewModel.refreshLiveLocation(snap)
            }.onFailure { err ->
                viewModel.showBanner(err.localizedMessage ?: "Could not verify coordinates for $cityQuery.")
            }
        }
    }

    pendingGpsUpdate?.let { candidate ->
        val curCity = (profileState as? UiState.Success)?.data?.city.orEmpty().ifBlank { "current city" }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingGpsUpdate = null },
            title = { Text("Verify Location Change") },
            text = {
                Text(
                    text = buildString {
                        if (candidate.isMockLocation) {
                            append("This device/emulator is reporting a mock/simulated location:\n")
                        } else {
                            append("GPS jumped over 50 miles from $curCity to:\n")
                        }
                        append("\n${candidate.city}")
                        if (candidate.country.isNotBlank()) append(" (${candidate.country})")
                        append("\n%.4f, %.4f (±%.0fm)".format(candidate.latitude, candidate.longitude, candidate.accuracyMeters))
                        append("\n\nDo you want to keep $curCity or switch to ${candidate.city}?")
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    pendingGpsUpdate = null
                    viewModel.refreshLiveLocation(candidate)
                }) {
                    Text("Switch to ${candidate.city}")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingGpsUpdate = null }) {
                    Text("Keep $curCity")
                }
            }
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) runLiveRefresh()
        else viewModel.showBanner("Location permission required to refresh your city lock.")
    }

    val requestRefreshLocation: () -> Unit = {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            runLiveRefresh()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is UiState.Success -> {
            val myProfile = pState.data
            if (myProfile == null || !myProfile.humanVerified || !myProfile.pledgeAccepted) {
                OnboardingGateScreen(
                    initialName = currentUserName,
                    initialPhotoUrl = currentUserPhotoUrl,
                    isBusy = isBusy,
                    onSignOut = doSignOut,
                    onSubmit = { name, age, bio, intent, neighborhood, photoUrl, code, hash, snap ->
                        viewModel.completeOnboarding(
                            displayName = name,
                            age = age,
                            bio = bio,
                            intentTag = intent,
                            neighborhood = neighborhood,
                            photoUrl = photoUrl,
                            verificationCode = code,
                            verificationHash = hash,
                            deviceSnapshot = snap
                        )
                    }
                )
            } else if (myProfile.accountStatus == "banned") {
                BannedScreen(onSignOut = doSignOut)
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showChrome = currentRoute in CLUB_TABS.map { it.route }
                val myDevice = (deviceState as? UiState.Success)?.data
                val matchesList = (matchesState as? UiState.Success)?.data.orEmpty()

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (showChrome && !useRail) {
                                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                    CLUB_TABS.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(tab.route) {
                                                    popUpTo(ClubRoutes.DISCOVER) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("nav_${tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (showChrome && useRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                                ) {
                                    CLUB_TABS.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                navController.navigate(tab.route) {
                                                    popUpTo(ClubRoutes.DISCOVER) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) }
                                        )
                                    }
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = ClubRoutes.DISCOVER,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(ClubRoutes.DISCOVER) {
                                    DiscoverScreen(
                                        myProfile = myProfile,
                                        membersState = cityMembersState,
                                        onConnect = { other ->
                                            viewModel.connectAndOpenChat(myProfile, other) { matchId ->
                                                navController.navigate(ClubRoutes.chat(matchId))
                                            }
                                        },
                                        onProposeMeetup = { other, spot, time ->
                                            viewModel.connectAndOpenChat(
                                                myProfile = myProfile,
                                                other = other,
                                                initialMeetupSpot = spot,
                                                initialMeetupTime = time
                                            ) { matchId ->
                                                navController.navigate(ClubRoutes.chat(matchId))
                                            }
                                        },
                                        onReport = { other, reason, details ->
                                            viewModel.submitReport(other.userId, other.displayName, reason, details)
                                        },
                                        onRefreshLocation = requestRefreshLocation
                                    )
                                }

                                composable(ClubRoutes.MATCHES) {
                                    MatchesScreen(
                                        currentUserId = currentUserId,
                                        matchesState = matchesState,
                                        incomingCall = incomingCall,
                                        onOpenChat = { match ->
                                            viewModel.setActiveMatch(match.id)
                                            navController.navigate(ClubRoutes.chat(match.id))
                                        },
                                        onAcceptCall = { match, call ->
                                            viewModel.setActiveMatch(match.id)
                                            viewModel.updateCallStatus(match.id, call.id, "connected")
                                            navController.navigate(ClubRoutes.call(match.id, call.id))
                                        },
                                        onDeclineCall = { match, call ->
                                            viewModel.updateCallStatus(match.id, call.id, "declined")
                                        }
                                    )
                                }

                                composable(ClubRoutes.LIVE) {
                                    LiveDeviceScreen(
                                        currentUserId = currentUserId,
                                        myProfile = myProfile,
                                        myDevice = myDevice,
                                        sharedLocationsState = sharedLocationsState,
                                        isBusy = isBusy,
                                        onRefreshLocation = requestRefreshLocation,
                                        onCorrectCity = runCorrectCity,
                                        onToggleVisibility = { viewModel.toggleLiveVisibility(it) },
                                        onOpenChat = { match ->
                                            viewModel.setActiveMatch(match.id)
                                            navController.navigate(ClubRoutes.chat(match.id))
                                        }
                                    )
                                }

                                composable(ClubRoutes.PASS) {
                                    ProfileScreen(
                                        myProfile = myProfile,
                                        reportsState = reportsState,
                                        onUpdateProfile = { name, age, bio, intent, hood, photo, status ->
                                            viewModel.updateProfile(name, age, bio, intent, hood, photo, status)
                                        },
                                        onSignOut = doSignOut
                                    )
                                }

                                composable(ClubRoutes.CHAT) { entry ->
                                    val matchId = entry.arguments?.getString("matchId").orEmpty()
                                    LaunchedEffect(matchId) { viewModel.setActiveMatch(matchId) }
                                    val match = matchesList.firstOrNull { it.id == matchId }
                                    if (match == null) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator()
                                        }
                                    } else {
                                        ChatScreen(
                                            currentUserId = currentUserId,
                                            match = match,
                                            myDevice = myDevice,
                                            myCity = myProfile.city,
                                            messagesState = activeMessagesState,
                                            liveLocationsState = activeLiveLocationsState,
                                            onBack = { navController.popBackStack() },
                                            onSendText = { viewModel.sendTextMessage(match, it) },
                                            onSendMedia = { isVideo, uri -> viewModel.sendMediaMessage(match, isVideo, uri) },
                                            onSendMeetupInvite = { spot, time ->
                                                viewModel.sendMeetupInvite(match, spot, time, "Let's meet up at $spot!")
                                            },
                                            onRespondMeetup = { msgId, accept ->
                                                viewModel.respondToMeetup(match, msgId, accept)
                                            },
                                            onToggleLiveShare = { enabled ->
                                                scope.launch {
                                                    val fallbackSnap = LiveDeviceSnapshot(
                                                        installDeviceId = myDevice?.installDeviceId ?: DeviceLocationHelper.getOrCreateInstallId(context),
                                                        manufacturer = myDevice?.deviceManufacturer ?: DeviceLocationHelper.getDeviceManufacturer(),
                                                        model = myDevice?.deviceModel ?: DeviceLocationHelper.getDeviceModel(),
                                                        deviceLabel = myProfile.deviceLabel,
                                                        osVersion = myDevice?.osVersion ?: DeviceLocationHelper.getOsVersion(),
                                                        latitude = myDevice?.latitude ?: 0.0,
                                                        longitude = myDevice?.longitude ?: 0.0,
                                                        accuracyMeters = myDevice?.accuracyMeters ?: 100.0,
                                                        city = myProfile.city,
                                                        cityKey = myProfile.cityKey,
                                                        capturedAtMillis = System.currentTimeMillis(),
                                                        fromHardwareGps = false
                                                    )
                                                    val fresh = DeviceLocationHelper.fetchLiveLocation(context).getOrNull()
                                                    val useFresh = fresh != null && !fresh.isMockLocation && (
                                                        (myDevice == null || (myDevice.latitude == 0.0 && myDevice.longitude == 0.0)) ||
                                                            DeviceLocationHelper.haversineKm(myDevice.latitude, myDevice.longitude, fresh.latitude, fresh.longitude) <= 80.0
                                                        )
                                                    viewModel.setMatchLiveLocationShare(match, enabled, if (useFresh) fresh!! else fallbackSnap)
                                                }
                                            },
                                            onStartVideoCall = {
                                                viewModel.startVideoCall(match, myProfile.displayName, myProfile.deviceLabel) { callId ->
                                                    navController.navigate(ClubRoutes.call(match.id, callId))
                                                }
                                            },
                                            onReportPartner = { reason, details ->
                                                viewModel.submitReport(
                                                    match.partnerId(currentUserId),
                                                    match.partnerName(currentUserId),
                                                    reason,
                                                    details
                                                )
                                            }
                                        )
                                    }
                                }

                                composable(ClubRoutes.CALL) { entry ->
                                    val matchId = entry.arguments?.getString("matchId").orEmpty()
                                    val callId = entry.arguments?.getString("callId").orEmpty()
                                    LaunchedEffect(matchId) { viewModel.setActiveMatch(matchId) }
                                    val match = matchesList.firstOrNull { it.id == matchId }
                                    val calls = (activeMatchCallsState as? UiState.Success)?.data.orEmpty()
                                    val callSession = calls.firstOrNull { it.id == callId }
                                    VideoCallScreen(
                                        partnerName = match?.partnerName(currentUserId) ?: "Member",
                                        partnerPhoto = match?.partnerPhoto(currentUserId),
                                        partnerDevice = match?.partnerDevice(currentUserId) ?: "Device",
                                        myDevice = myProfile.deviceLabel,
                                        callSession = callSession,
                                        onHangUp = {
                                            if (callSession != null && callSession.status !in listOf("ended", "declined")) {
                                                viewModel.updateCallStatus(matchId, callId, "ended")
                                            }
                                            navController.popBackStack()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
