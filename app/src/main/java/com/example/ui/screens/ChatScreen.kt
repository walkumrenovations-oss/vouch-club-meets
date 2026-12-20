package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ChatMessage
import com.example.data.DeviceLocationHelper
import com.example.data.LiveLocationShare
import com.example.data.MatchRoom
import com.example.data.PrivateDeviceRecord
import com.example.data.UiState
import com.example.ui.components.MemberAvatar

@Composable
fun ChatScreen(
    currentUserId: String,
    match: MatchRoom,
    myDevice: PrivateDeviceRecord?,
    myCity: String,
    messagesState: UiState<List<ChatMessage>>,
    liveLocationsState: UiState<List<LiveLocationShare>>,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onSendMedia: (isVideo: Boolean, uri: String) -> Unit,
    onSendMeetupInvite: (spot: String, timeLabel: String) -> Unit,
    onRespondMeetup: (messageId: String, accept: Boolean) -> Unit,
    onToggleLiveShare: (enabled: Boolean) -> Unit,
    onStartVideoCall: () -> Unit,
    onReportPartner: (reason: String, details: String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val partnerName = match.partnerName(currentUserId)
    val partnerPhoto = match.partnerPhoto(currentUserId)
    val partnerDevice = match.partnerDevice(currentUserId)

    var draft by remember { mutableStateOf("") }
    var showMeetupDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }

    val liveLocations = (liveLocationsState as? UiState.Success)?.data.orEmpty()
    val myShare = liveLocations.firstOrNull { it.userId == currentUserId }
    val partnerShare = liveLocations.firstOrNull { it.userId != currentUserId && it.sharingEnabled }
    val isSharing = myShare?.sharingEnabled == true

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendMedia(false, uri.toString())
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendMedia(true, uri.toString())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top header bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to matches")
                }
                MemberAvatar(displayName = partnerName, photoUrl = partnerPhoto, size = 42.dp)
                Spacer(modifier = Modifier.size(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = partnerName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Text(
                        text = partnerDevice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onStartVideoCall,
                    modifier = Modifier.testTag("start_video_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Start free video call",
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
                IconButton(
                    onClick = { showReportDialog = true },
                    modifier = Modifier.testTag("chat_report_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = "Report $partnerName",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Opt-in Live Device Location Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            tint = if (isSharing) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isSharing) "Sharing your live device location" else "Share live device location with $partnerName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Switch(
                        checked = isSharing,
                        onCheckedChange = onToggleLiveShare,
                        modifier = Modifier.testTag("live_share_match_switch")
                    )
                }
                if (partnerShare != null) {
                    val distText = if (myDevice != null && (myDevice.latitude != 0.0 || myDevice.longitude != 0.0)) {
                        DeviceLocationHelper.formatDistance(
                            DeviceLocationHelper.haversineKm(
                                myDevice.latitude,
                                myDevice.longitude,
                                partnerShare.latitude,
                                partnerShare.longitude
                            )
                        )
                    } else {
                        "Live in ${partnerShare.city}"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "$partnerName on ${partnerShare.deviceLabel} · $distText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val uri = Uri.parse("geo:${partnerShare.latitude},${partnerShare.longitude}?q=${partnerShare.latitude},${partnerShare.longitude}(${Uri.encode(partnerName)})")
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Map", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // Messages list
        val messages = (messagesState as? UiState.Success)?.data.orEmpty()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Everything here is 100% free — text, photos, videos, meetup invites, and video calling. Say hello and plan a real meetup in $myCity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.createdAt?.seconds}" } }) { msg ->
                val isMine = msg.senderId == currentUserId
                MessageBubble(
                    message = msg,
                    isMine = isMine,
                    onAcceptMeetup = { onRespondMeetup(msg.id, true) },
                    onDeclineMeetup = { onRespondMeetup(msg.id, false) }
                )
            }
        }

        // Free composer toolbar + text field
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.testTag("chat_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Send free photo",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                        modifier = Modifier.testTag("chat_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = "Send free video",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                    IconButton(
                        onClick = { showMeetupDialog = true },
                        modifier = Modifier.testTag("chat_meetup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EventAvailable,
                            contentDescription = "Propose meetup",
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    Text(
                        text = "All media & calls 100% Free",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(1000) },
                        placeholder = { Text("Message $partnerName...") },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = {
                                if (draft.isNotBlank()) {
                                    onSendText(draft)
                                    draft = ""
                                }
                            },
                            modifier = Modifier.testTag("chat_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send message",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    if (showMeetupDialog) {
        ProposeMeetupDialog(
            memberName = partnerName,
            city = myCity,
            onDismiss = { showMeetupDialog = false },
            onSend = { spot, time ->
                onSendMeetupInvite(spot, time)
                showMeetupDialog = false
            }
        )
    }

    if (showReportDialog) {
        ReportMemberDialog(
            memberName = partnerName,
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, details ->
                onReportPartner(reason, details)
                showReportDialog = false
            }
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    onAcceptMeetup: () -> Unit,
    onDeclineMeetup: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        val bubbleColor = when {
            message.messageType == "meetup" -> MaterialTheme.colorScheme.secondaryContainer
            isMine -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bubbleColor,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .then(
                    if (message.messageType == "meetup") {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(18.dp))
                    } else Modifier
                )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                when (message.messageType) {
                    "photo" -> {
                        if (!message.mediaLocalUri.isNullOrBlank()) {
                            AsyncImage(
                                model = message.mediaLocalUri,
                                contentDescription = "Shared photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Text(
                            text = "Photo attachment · 100% Free",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    "video" -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayCircle,
                                    contentDescription = "Video attachment",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Video Clip · 100% Free", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    "meetup" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EventAvailable,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "REAL MEETUP INVITE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = message.meetupSpot ?: "Public Meetup",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (!message.meetupTimeLabel.isNullOrBlank()) {
                            Text(
                                text = message.meetupTimeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val status = message.meetupResponse ?: "pending"
                        if (!isMine && status == "pending") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onAcceptMeetup,
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Accept", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = onDeclineMeetup,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Decline", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        } else {
                            Text(
                                text = when (status) {
                                    "accepted" -> "Confirmed — see you there!"
                                    "declined" -> "Declined"
                                    else -> "Awaiting response"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (status == "accepted") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}
