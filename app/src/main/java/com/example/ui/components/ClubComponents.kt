package com.example.ui.components

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.DeviceLocationHelper
import com.example.data.LiveLocationShare
import com.example.data.MatchRoom
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ClubBadgePill(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = containerColor,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun VerifiedHumanBadge(modifier: Modifier = Modifier) {
    ClubBadgePill(
        label = "Verified Human",
        icon = Icons.Rounded.VerifiedUser,
        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.tertiary,
        modifier = modifier
    )
}

@Composable
fun ZeroBotsBadge(modifier: Modifier = Modifier) {
    ClubBadgePill(
        label = "No AI / Bots",
        icon = Icons.Rounded.Block,
        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
        contentColor = MaterialTheme.colorScheme.error,
        modifier = modifier
    )
}

@Composable
fun FreeForeverBadge(modifier: Modifier = Modifier) {
    ClubBadgePill(
        label = "100% Free",
        icon = Icons.Rounded.VolunteerActivism,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.secondary,
        modifier = modifier
    )
}

@Composable
fun PledgeBadge(modifier: Modifier = Modifier) {
    ClubBadgePill(
        label = "Meetup Pledge",
        icon = Icons.Rounded.Handshake,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier
    )
}

@Composable
fun LiveDevicePill(
    deviceLabel: String,
    city: String? = null,
    modifier: Modifier = Modifier
) {
    val text = if (!city.isNullOrBlank()) "$city · $deviceLabel" else deviceLabel
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary)
            )
            Icon(
                imageVector = if (!city.isNullOrBlank()) Icons.Rounded.LocationOn else Icons.Rounded.PhoneAndroid,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MemberAvatar(
    displayName: String,
    photoUrl: String?,
    size: Dp = 56.dp,
    borderColor: Color = MaterialTheme.colorScheme.secondary,
    modifier: Modifier = Modifier
) {
    val initials = remember(displayName) {
        displayName.trim().split(" ").filter { it.isNotBlank() }
            .take(2).joinToString("") { it.first().uppercase() }
            .ifBlank { "V" }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.primaryContainer
                    )
                )
            )
            .border(1.5.dp, borderColor.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "$displayName profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
fun LiveCameraPreview(
    useFrontCamera: Boolean,
    imageCapture: ImageCapture? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

    DisposableEffect(useFrontCamera, imageCapture, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val cameraProvider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val preferredSelector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                val selector = if (cameraProvider.hasCamera(preferredSelector)) {
                    preferredSelector
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                cameraProvider.unbindAll()
                if (imageCapture != null) {
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                } else {
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                }
            } catch (e: Exception) {
                Log.w("LiveCameraPreview", "Camera bind failed: ${e.message}", e)
            }
        }
        providerFuture.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            try {
                if (providerFuture.isDone) {
                    providerFuture.get().unbindAll()
                }
            } catch (_: Exception) {
            }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

fun captureVerificationPhoto(
    context: Context,
    imageCapture: ImageCapture,
    onCaptured: (File, String) -> Unit,
    onError: (String) -> Unit
) {
    val outFile = File(context.filesDir, "vouch_human_verify_${System.currentTimeMillis()}.jpg")
    val options = ImageCapture.OutputFileOptions.Builder(outFile).build()
    imageCapture.takePicture(
        options,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                try {
                    val bytes = outFile.readBytes()
                    val hash = DeviceLocationHelper.sha256Hex(bytes)
                    onCaptured(outFile, hash)
                } catch (e: Exception) {
                    onError(e.localizedMessage ?: "Could not process captured selfie.")
                }
            }

            override fun onError(exception: ImageCaptureException) {
                onError(exception.localizedMessage ?: "Camera capture failed. Please try again.")
            }
        }
    )
}

@Composable
fun CityRadarCanvas(
    myLat: Double,
    myLng: Double,
    accuracyMeters: Double,
    sharedMatches: List<Pair<MatchRoom, LiveLocationShare>>,
    currentUserId: String,
    modifier: Modifier = Modifier
) {
    val emerald = MaterialTheme.colorScheme.tertiary
    val brass = MaterialTheme.colorScheme.secondary
    val coral = MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    listOf(
                        emerald.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = (size.minDimension / 2f) * 0.86f

            // Concentric city range rings
            listOf(0.32f, 0.62f, 0.92f).forEach { fraction ->
                drawCircle(
                    color = ringColor.copy(alpha = 0.65f),
                    radius = maxR * fraction,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5f)
                )
            }
            // Crosshair lines
            drawLine(ringColor.copy(alpha = 0.4f), Offset(cx - maxR, cy), Offset(cx + maxR, cy), strokeWidth = 1f)
            drawLine(ringColor.copy(alpha = 0.4f), Offset(cx, cy - maxR), Offset(cx, cy + maxR), strokeWidth = 1f)

            // Accuracy pulse halo
            val accFrac = ((accuracyMeters / 500.0).coerceIn(0.10, 0.35)).toFloat()
            drawCircle(
                color = emerald.copy(alpha = 0.18f),
                radius = maxR * accFrac,
                center = Offset(cx, cy)
            )

            // Center user dot
            drawCircle(color = emerald, radius = 9.dp.toPx(), center = Offset(cx, cy))
            drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = Offset(cx, cy))

            // Plot matched members sharing live foreground location
            sharedMatches.forEachIndexed { idx, (_, share) ->
                val distKm = DeviceLocationHelper.haversineKm(myLat, myLng, share.latitude, share.longitude)
                val normalized = (distKm / 20.0).coerceIn(0.18, 0.86).toFloat()
                val angle = Math.toRadians((idx * 67 + 25).toDouble())
                val px = cx + (maxR * normalized * cos(angle)).toFloat()
                val py = cy + (maxR * normalized * sin(angle)).toFloat()
                drawCircle(color = coral.copy(alpha = 0.25f), radius = 14.dp.toPx(), center = Offset(px, py))
                drawCircle(color = coral, radius = 6.dp.toPx(), center = Offset(px, py))
                drawCircle(color = brass, radius = 2.dp.toPx(), center = Offset(px, py))
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = "You · Live Center",
                style = MaterialTheme.typography.labelSmall,
                color = emerald
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "${sharedMatches.size} match(es) sharing live GPS",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
