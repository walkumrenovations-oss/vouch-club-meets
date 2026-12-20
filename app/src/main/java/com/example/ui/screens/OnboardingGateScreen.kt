package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ClubConstants
import com.example.data.DeviceLocationHelper
import com.example.data.LiveDeviceSnapshot
import com.example.ui.components.LiveCameraPreview
import com.example.ui.components.MemberAvatar
import com.example.ui.components.ZeroBotsBadge
import com.example.ui.components.captureVerificationPhoto
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingGateScreen(
    initialName: String,
    initialPhotoUrl: String?,
    isBusy: Boolean,
    onSignOut: () -> Unit,
    onSubmit: (
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        verificationCode: String,
        verificationHash: String,
        deviceSnapshot: LiveDeviceSnapshot
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(0) } // 0 = City & Device, 1 = Human Camera Check, 2 = Pledge & Profile

    // Step 1: Device & Live City
    var deviceSnapshot by remember { mutableStateOf<LiveDeviceSnapshot?>(null) }
    var manualCity by remember { mutableStateOf("") }
    var locationBusy by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    val deviceLabel = remember { DeviceLocationHelper.getDeviceLabel() }
    val manufacturer = remember { DeviceLocationHelper.getDeviceManufacturer() }
    val osVersion = remember { DeviceLocationHelper.getOsVersion() }
    val installId = remember(context) { DeviceLocationHelper.getOrCreateInstallId(context) }

    fun runLocationFetch() {
        locationBusy = true
        locationError = null
        scope.launch {
            val result = DeviceLocationHelper.fetchLiveLocation(context)
            locationBusy = false
            result.onSuccess { snap ->
                deviceSnapshot = snap
                manualCity = snap.city
            }.onFailure { err ->
                locationError = err.localizedMessage ?: "Unable to obtain GPS fix."
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            runLocationFetch()
        } else {
            locationError = "Location permission is needed to lock your live device to your city club."
        }
    }

    // Step 2: Live CameraX Human Verification
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }
    val livenessPrompt = remember { ClubConstants.LIVENESS_PROMPTS[Random.nextInt(ClubConstants.LIVENESS_PROMPTS.size)] }
    val verificationCode = remember { (1000 + Random.nextInt(9000)).toString() }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    var capturedSelfiePath by remember { mutableStateOf<String?>(null) }
    var capturedHash by remember { mutableStateOf("") }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }

    // Step 3: Profile & Meetup Pledge Consent
    var displayName by remember { mutableStateOf(initialName.take(40)) }
    var ageText by remember { mutableStateOf("26") }
    var bio by remember { mutableStateOf("") }
    var neighborhood by remember { mutableStateOf("") }
    var intentTag by remember { mutableStateOf(ClubConstants.INTENT_OPTIONS.first()) }
    var selectedPhotoUrl by remember { mutableStateOf(initialPhotoUrl) }
    var pledgeChecked by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUrl = uri.toString()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .widthIn(max = 600.dp)
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) {
                    IconButton(
                        onClick = { step -= 1 },
                        modifier = Modifier.testTag("onboarding_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back step"
                        )
                    }
                }
                Column {
                    Text(
                        text = "Entry Gate · Step ${step + 1} of 3",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = when (step) {
                            0 -> "Lock Device & City"
                            1 -> "Prove You Are Human"
                            else -> "Meetup Pledge & Pass"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("onboarding_sign_out_button")
            ) {
                Text("Sign out", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { (step + 1) / 3f },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
        )
        Spacer(modifier = Modifier.height(16.dp))

        AnimatedContent(
            targetState = step,
            label = "onboarding_step",
            modifier = Modifier.weight(1f)
        ) { currentStep ->
            when (currentStep) {
                0 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Decorative banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_verify_seal),
                            contentDescription = "Live human verification seal artwork",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC101012))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ZeroBotsBadge()
                            Text(
                                text = "Real device & live city only. No VPN ghosts or bots.",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                    }

                    // Detected hardware device card
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = "Logged-In Device Session",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Text(
                                text = "$deviceLabel · $manufacturer",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$osVersion · ID ${installId.take(12)}...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Your active device model is shown only to club members and matched partners while you use Vouch.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Live GPS Button
                    Button(
                        onClick = {
                            val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (hasFine || hasCoarse) {
                                runLocationFetch()
                            } else {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        enabled = !locationBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("fetch_live_gps_button")
                    ) {
                        if (locationBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(imageVector = Icons.Rounded.GpsFixed, contentDescription = null)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Verify Live Foreground Location")
                        }
                    }

                    if (!locationError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = locationError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (deviceSnapshot != null) {
                        val snap = deviceSnapshot!!
                        val isWarning = snap.isMockLocation || (snap.fromHardwareGps && snap.accuracyMeters > 500.0)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isWarning) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Location status",
                                    tint = if (isWarning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = buildString {
                                            append(if (snap.isMockLocation) "Mock / Emulator GPS: " else if (snap.fromHardwareGps) "GPS Locked: " else "City Pin Locked: ")
                                            append(snap.city)
                                            if (snap.country.isNotBlank()) append(" · ${snap.country}")
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isWarning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                    )
                                    Text(
                                        text = "%.4f, %.4f (±%.0fm · %s · %ds ago)".format(
                                            snap.latitude, snap.longitude, snap.accuracyMeters, snap.provider, snap.fixAgeSeconds
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (snap.isMockLocation) {
                                        Text(
                                            text = "Heads up: This device/emulator is reporting a simulated location. If it's wrong, type your real city & state below and tap Pin Exact City.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = manualCity,
                        onValueChange = { manualCity = it.take(60) },
                        label = { Text("Exact city & state") },
                        placeholder = { Text("e.g., Jacksonville, FL") },
                        leadingIcon = { Icon(Icons.Rounded.LocationCity, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("city_input_field")
                    )

                    OutlinedButton(
                        onClick = {
                            val q = manualCity.trim()
                            if (q.length < 2) {
                                locationError = "Enter your city and state (for example, Jacksonville, FL)."
                                return@OutlinedButton
                            }
                            locationBusy = true
                            locationError = null
                            scope.launch {
                                val res = DeviceLocationHelper.geocodeCity(context, q)
                                locationBusy = false
                                res.onSuccess { pin ->
                                    deviceSnapshot = pin
                                    manualCity = pin.city
                                }.onFailure { err ->
                                    locationError = err.localizedMessage ?: "City lookup failed."
                                }
                            }
                        },
                        enabled = !locationBusy && manualCity.trim().length >= 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pin_exact_city_button")
                    ) {
                        Icon(imageVector = Icons.Rounded.LocationCity, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Pin Exact City Coordinates")
                    }

                    Text(
                        text = "Vouch only shows verified humans inside this city & state. Foreground location only while using the app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val resolvedCity = manualCity.trim()
                            if (resolvedCity.length < 2) {
                                locationError = "Please capture your live GPS or enter your exact city & state first."
                                return@Button
                            }
                            val current = deviceSnapshot
                            val matchesCurrent = current != null &&
                                current.city.equals(resolvedCity, ignoreCase = true) &&
                                (current.latitude != 0.0 || current.longitude != 0.0)
                            if (matchesCurrent) {
                                step = 1
                            } else {
                                locationBusy = true
                                locationError = null
                                scope.launch {
                                    val geocoded = DeviceLocationHelper.geocodeCity(context, resolvedCity)
                                    locationBusy = false
                                    geocoded.onSuccess { pin ->
                                        deviceSnapshot = pin
                                        manualCity = pin.city
                                        step = 1
                                    }.onFailure { err ->
                                        locationError = err.localizedMessage
                                            ?: "Could not verify coordinates for $resolvedCity. Try \"City, State\" (e.g. Jacksonville, FL)."
                                    }
                                }
                            }
                        },
                        enabled = !locationBusy && manualCity.trim().length >= 2,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("step1_continue_button")
                    ) {
                        Text("Continue to Human Check")
                    }
                }

                1 -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "LIVE HUMAN LIVENESS CHALLENGE · CODE #$verificationCode",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = livenessPrompt,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Take a live camera photo now. No AI, no stock uploads, no bots allowed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(330.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(
                                width = 2.dp,
                                color = if (capturedHash.isNotBlank()) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(26.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (capturedSelfiePath != null) {
                            AsyncImage(
                                model = capturedSelfiePath,
                                contentDescription = "Captured live human verification selfie",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Live proof hashed · #${capturedHash.take(8)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        } else if (hasCameraPermission) {
                            LiveCameraPreview(
                                useFrontCamera = true,
                                imageCapture = imageCapture,
                                modifier = Modifier.fillMaxSize()
                            )
                            // Oval face framing guide
                            Box(
                                modifier = Modifier
                                    .size(width = 190.dp, height = 240.dp)
                                    .border(2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f), CircleShape)
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "Camera access is required to prove you are a live human — never a bot or AI.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                    modifier = Modifier.testTag("grant_camera_button")
                                ) {
                                    Text("Enable Live Camera")
                                }
                            }
                        }
                    }

                    if (!cameraError.isNullOrBlank()) {
                        Text(
                            text = cameraError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (capturedSelfiePath == null && hasCameraPermission) {
                        Button(
                            onClick = {
                                cameraError = null
                                capturing = true
                                captureVerificationPhoto(
                                    context = context,
                                    imageCapture = imageCapture,
                                    onCaptured = { file, hash ->
                                        capturing = false
                                        capturedSelfiePath = file.absolutePath
                                        capturedHash = hash
                                    },
                                    onError = { msg ->
                                        capturing = false
                                        cameraError = msg
                                    }
                                )
                            },
                            enabled = !capturing,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("capture_selfie_button")
                        ) {
                            if (capturing) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Capture Live Human Proof")
                            }
                        }
                    } else if (capturedSelfiePath != null) {
                        OutlinedButton(
                            onClick = {
                                capturedSelfiePath = null
                                capturedHash = ""
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("retake_selfie_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Retake Live Proof")
                        }
                    }

                    Button(
                        onClick = { step = 2 },
                        enabled = capturedHash.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("step2_continue_button")
                    ) {
                        Text("Continue to Meetup Pledge")
                    }
                }

                else -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Profile photo picker row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MemberAvatar(
                            displayName = displayName.ifBlank { "V" },
                            photoUrl = selectedPhotoUrl,
                            size = 68.dp
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Club Card Photo (100% Free)", style = MaterialTheme.typography.titleSmall)
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pick_profile_photo_button")
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Choose Photo")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it.take(40) },
                            label = { Text("First Name / Display") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("display_name_input")
                        )
                        OutlinedTextField(
                            value = ageText,
                            onValueChange = { ageText = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Age (18+)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .widthIn(min = 90.dp, max = 110.dp)
                                .testTag("age_input")
                        )
                    }

                    OutlinedTextField(
                        value = neighborhood,
                        onValueChange = { neighborhood = it.take(60) },
                        label = { Text("Neighborhood (optional)") },
                        placeholder = { Text("e.g., Midtown, Downtown") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(300) },
                        label = { Text("What kind of real meetup are you looking for?") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bio_input")
                    )

                    Text(
                        text = "Primary Intent",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ClubConstants.INTENT_OPTIONS.forEach { option ->
                            FilterChip(
                                selected = intentTag == option,
                                onClick = { intentTag = option },
                                label = { Text(option, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }

                    // Mandatory Meetup Pledge & Lifetime Ban Consent Box
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (pledgeChecked) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.5.dp,
                                if (pledgeChecked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                RoundedCornerShape(18.dp)
                            )
                            .clickable { pledgeChecked = !pledgeChecked }
                            .testTag("meetup_pledge_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = pledgeChecked,
                                onCheckedChange = { pledgeChecked = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.tertiary,
                                    uncheckedColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("meetup_pledge_checkbox")
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Mandatory No-AI / No-Games Meetup Pledge",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (pledgeChecked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stringResource(R.string.pledge_checkbox_text),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (!formError.isNullOrBlank()) {
                        Text(
                            text = formError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Button(
                        onClick = {
                            val age = ageText.toIntOrNull() ?: 0
                            val snap = deviceSnapshot
                            when {
                                snap == null -> formError = "Missing device & city verification."
                                displayName.trim().length < 2 -> formError = "Please enter at least 2 characters for your name."
                                age !in 18..99 -> formError = "You must be 18 or older to join Vouch."
                                capturedHash.isBlank() -> formError = "Live human camera proof is required."
                                !pledgeChecked -> formError = "You must check the Meetup Pledge consent box to enter."
                                else -> {
                                    formError = null
                                    onSubmit(
                                        displayName,
                                        age,
                                        bio,
                                        intentTag,
                                        neighborhood,
                                        selectedPhotoUrl,
                                        verificationCode,
                                        capturedHash,
                                        snap
                                    )
                                }
                            }
                        },
                        enabled = pledgeChecked && !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("enter_club_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Text(
                                text = "Enter ${deviceSnapshot?.city ?: "City"} Club (100% Free)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}
