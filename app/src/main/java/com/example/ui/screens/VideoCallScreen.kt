package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.CallSession
import com.example.ui.components.FreeForeverBadge
import com.example.ui.components.LiveCameraPreview
import com.example.ui.components.LiveDevicePill
import com.example.ui.components.MemberAvatar
import kotlinx.coroutines.delay

@Composable
fun VideoCallScreen(
    partnerName: String,
    partnerPhoto: String?,
    partnerDevice: String,
    myDevice: String,
    callSession: CallSession?,
    onHangUp: () -> Unit
) {
    BackHandler { onHangUp() }

    val context = LocalContext.current
    var hasCamera by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCamera = grants[Manifest.permission.CAMERA] == true || hasCamera
        hasMic = grants[Manifest.permission.RECORD_AUDIO] == true || hasMic
    }

    LaunchedEffect(Unit) {
        if (!hasCamera || !hasMic) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    var micMuted by remember { mutableStateOf(false) }
    var cameraOff by remember { mutableStateOf(false) }
    var useFront by remember { mutableStateOf(true) }
    var secondsElapsed by remember { mutableIntStateOf(0) }

    val status = callSession?.status ?: "ringing"
    LaunchedEffect(status) {
        if (status == "connected") {
            while (true) {
                delay(1000L)
                secondsElapsed += 1
            }
        }
    }

    val timerText = remember(secondsElapsed, status) {
        when (status) {
            "connected" -> "%02d:%02d".format(secondsElapsed / 60, secondsElapsed % 60)
            "ended" -> "Call Ended"
            "declined" -> "Call Declined"
            else -> "Ringing…"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0D))
    ) {
        if (hasCamera && !cameraOff) {
            LiveCameraPreview(
                useFrontCamera = useFront,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                MemberAvatar(displayName = partnerName, photoUrl = partnerPhoto, size = 128.dp)
            }
        }

        // Gradient readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.68f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.82f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top call status header
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FreeForeverBadge()
                Text(
                    text = partnerName,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Text(
                    text = timerText,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (status == "connected") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                )
                LiveDevicePill(deviceLabel = "$partnerDevice ↔ $myDevice")
                if (!hasCamera || !hasMic) {
                    Button(
                        onClick = {
                            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        }
                    ) {
                        Text("Allow Camera & Mic")
                    }
                }
            }

            // Bottom call controls
            Surface(
                shape = RoundedCornerShape(36.dp),
                color = Color.Black.copy(alpha = 0.65f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (micMuted) Color.White else Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = { micMuted = !micMuted },
                            modifier = Modifier.testTag("call_mute_button")
                        ) {
                            Icon(
                                imageVector = if (micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = if (micMuted) "Unmute microphone" else "Mute microphone",
                                tint = if (micMuted) Color.Black else Color.White
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (cameraOff) Color.White else Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = { cameraOff = !cameraOff },
                            modifier = Modifier.testTag("call_camera_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (cameraOff) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                                contentDescription = if (cameraOff) "Turn camera on" else "Turn camera off",
                                tint = if (cameraOff) Color.Black else Color.White
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier.size(54.dp)
                    ) {
                        IconButton(
                            onClick = { useFront = !useFront },
                            modifier = Modifier.testTag("call_switch_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cameraswitch,
                                contentDescription = "Switch camera",
                                tint = Color.White
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(58.dp)
                    ) {
                        IconButton(
                            onClick = onHangUp,
                            modifier = Modifier.testTag("call_hangup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "End free video call",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
