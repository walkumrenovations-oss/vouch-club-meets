package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DeviceLocationHelper
import com.example.data.LiveLocationShare
import com.example.data.MatchRoom
import com.example.data.MemberProfile
import com.example.data.PrivateDeviceRecord
import com.example.data.UiState
import com.example.ui.components.CityRadarCanvas
import com.example.ui.components.MemberAvatar

@Composable
fun LiveDeviceScreen(
    currentUserId: String,
    myProfile: MemberProfile,
    myDevice: PrivateDeviceRecord?,
    sharedLocationsState: UiState<List<Pair<MatchRoom, LiveLocationShare>>>,
    isBusy: Boolean = false,
    onRefreshLocation: () -> Unit,
    onCorrectCity: (String) -> Unit,
    onToggleVisibility: (Boolean) -> Unit,
    onOpenChat: (MatchRoom) -> Unit,
    modifier: Modifier = Modifier
) {
    val sharedList = (sharedLocationsState as? UiState.Success)?.data.orEmpty()
    val myLat = myDevice?.latitude ?: 0.0
    val myLng = myDevice?.longitude ?: 0.0
    val acc = myDevice?.accuracyMeters ?: 50.0
    var showCorrectCityDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Live Device & City",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Foreground GPS only while Vouch is open — zero background tracking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Interactive City Radar Canvas
        item {
            CityRadarCanvas(
                myLat = myLat,
                myLng = myLng,
                accuracyMeters = acc,
                sharedMatches = sharedList,
                currentUserId = currentUserId,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
            )
        }

        // Active Device Telemetry Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            text = "Your Active Device",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    Text(
                        text = myProfile.deviceLabel,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = "${myDevice?.osVersion ?: "Android"} · Session ${myDevice?.installDeviceId?.take(12) ?: "Active"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Locked City: ${myProfile.city}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = if (myLat != 0.0 || myLng != 0.0) {
                                    "Coords: %.5f, %.5f (±%.0fm)".format(myLat, myLng, acc)
                                } else {
                                    "No coordinates locked yet — tap Refresh or Correct City."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "If an emulator or VPN reports the wrong country/city, use 'Correct My City' to pin exact coordinates.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Show Live Presence in City", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Lets verified ${myProfile.city} members know you're active now",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = myProfile.liveSharingActive,
                            onCheckedChange = onToggleVisibility,
                            modifier = Modifier.testTag("live_visibility_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onRefreshLocation,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("refresh_live_device_gps_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Icon(Icons.Rounded.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Live GPS")
                            }
                        }
                        OutlinedButton(
                            onClick = { showCorrectCityDialog = true },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("correct_city_button")
                        ) {
                            Icon(Icons.Rounded.EditLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Correct City")
                        }
                    }
                }
            }
        }

        // Matches sharing live location
        item {
            Text(
                text = "Matches Sharing Live Location",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        if (sharedList.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "For safety, exact GPS coordinates are only shared inside match chats when you and your match opt in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(sharedList, key = { "${it.first.id}_${it.second.userId}" }) { (match, share) ->
                val partnerName = match.partnerName(currentUserId)
                val distText = if (myLat != 0.0 || myLng != 0.0) {
                    DeviceLocationHelper.formatDistance(
                        DeviceLocationHelper.haversineKm(myLat, myLng, share.latitude, share.longitude)
                    )
                } else "Live in ${share.city}"

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { onOpenChat(match) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MemberAvatar(
                            displayName = partnerName,
                            photoUrl = match.partnerPhoto(currentUserId),
                            size = 48.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(partnerName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "Device: ${share.deviceLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                                Text(distText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCorrectCityDialog) {
        var cityInput by remember { mutableStateOf(myProfile.city) }
        AlertDialog(
            onDismissRequest = { showCorrectCityDialog = false },
            title = { Text("Correct My City & Coordinates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your exact city and state (for example, Jacksonville, FL). We look up the real coordinates and update your city lock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it.take(80) },
                        label = { Text("City, State / Country") },
                        placeholder = { Text("Jacksonville, FL") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("correct_city_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = cityInput.trim()
                        if (trimmed.length >= 2) {
                            onCorrectCity(trimmed)
                            showCorrectCityDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_correct_city_button")
                ) {
                    Text("Lock City")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCorrectCityDialog = false }) { Text("Cancel") }
            }
        )
    }
}
