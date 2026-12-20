package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ClubConstants
import com.example.data.MemberProfile
import com.example.data.SafetyReport
import com.example.data.UiState
import com.example.ui.components.FreeForeverBadge
import com.example.ui.components.LiveDevicePill
import com.example.ui.components.MemberAvatar
import com.example.ui.components.PledgeBadge
import com.example.ui.components.VerifiedHumanBadge
import com.example.ui.components.ZeroBotsBadge
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    myProfile: MemberProfile,
    reportsState: UiState<List<SafetyReport>>,
    onUpdateProfile: (
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        accountStatus: String
    ) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showPolicyDialog by remember { mutableStateOf(false) }

    val pledgeDate = remember(myProfile.pledgeAcceptedAt) {
        val ts = myProfile.pledgeAcceptedAt
        if (ts != null) SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(ts.toDate())
        else "Signed"
    }

    val reports = (reportsState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "My Club Pass",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Exclusive Membership Pass Card
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.secondary,
                                MaterialTheme.colorScheme.tertiary,
                                MaterialTheme.colorScheme.primary
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "VOUCH · ${myProfile.city.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "CODE #${myProfile.verificationCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        MemberAvatar(
                            displayName = myProfile.displayName,
                            photoUrl = myProfile.photoUrl,
                            size = 76.dp,
                            borderColor = MaterialTheme.colorScheme.secondary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${myProfile.displayName}, ${myProfile.age}",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = myProfile.intentTag,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Meetup Pledge signed $pledgeDate",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (myProfile.bio.isNotBlank()) {
                        Text(
                            text = myProfile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VerifiedHumanBadge()
                        ZeroBotsBadge()
                        FreeForeverBadge()
                        PledgeBadge()
                        LiveDevicePill(deviceLabel = myProfile.deviceLabel)
                    }

                    if (!myProfile.verificationHash.isNullOrBlank()) {
                        Text(
                            text = "Live selfie proof SHA-256: ${myProfile.verificationHash.take(20)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showEditDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Edit Pass")
                    }
                    val isPaused = myProfile.accountStatus == "paused"
                    OutlinedButton(
                        onClick = {
                            onUpdateProfile(
                                myProfile.displayName,
                                myProfile.age.toInt(),
                                myProfile.bio,
                                myProfile.intentTag,
                                myProfile.neighborhood.orEmpty(),
                                myProfile.photoUrl,
                                if (isPaused) "active" else "paused"
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("pause_profile_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayCircle else Icons.Rounded.PauseCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (isPaused) "Resume" else "Pause")
                    }
                }

                OutlinedButton(
                    onClick = { showPolicyDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("club_rules_button")
                ) {
                    Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("No-AI, No-Bots & Lifetime Ban Policy")
                }

                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("profile_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text("Sign Out")
                }
            }
        }

        // Submitted reports
        item {
            Text(
                text = "Your Submitted Reports (${reports.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        if (reports.isEmpty()) {
            item {
                Text(
                    text = "You haven't reported anyone. Keep the club human, honest, and ready to meet up.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(reports, key = { it.id }) { report ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${report.reportedUserName} · ${report.reason}",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        if (report.details.isNotBlank()) {
                            Text(report.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "Status: ${report.status.uppercase()} for review",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }

    if (showPolicyDialog) {
        AlertDialog(
            onDismissRequest = { showPolicyDialog = false },
            title = { Text("Vouch Club Rules") },
            text = {
                Text(
                    text = "1. No AI or Bots Ever: Automated accounts, AI personas, scripts, and catfish are strictly banned for life.\n\n" +
                        "2. Real Humans & Real Meetups: Every member completes a live camera human check and pledges to actually meet up without playing games.\n\n" +
                        "3. 100% Free Forever: Messaging, photos, videos, meetup invites, and video calling will never cost money.\n\n" +
                        "4. City-Only Discovery: You only see verified humans locked to your current city.\n\n" +
                        "5. Lifetime Ban Enforcement: Violating the pledge results in permanent removal.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = { showPolicyDialog = false }) { Text("Understood") }
            }
        )
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(myProfile.displayName) }
        var age by remember { mutableStateOf(myProfile.age.toString()) }
        var bio by remember { mutableStateOf(myProfile.bio) }
        var neighborhood by remember { mutableStateOf(myProfile.neighborhood.orEmpty()) }
        var intent by remember { mutableStateOf(myProfile.intentTag) }
        var photoUrl by remember { mutableStateOf(myProfile.photoUrl) }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) photoUrl = uri.toString()
        }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Club Pass") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                        Text("Change Photo")
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = age, onValueChange = { age = it.filter(Char::isDigit).take(2) }, label = { Text("Age (18+)") }, singleLine = true)
                    OutlinedTextField(value = neighborhood, onValueChange = { neighborhood = it.take(60) }, label = { Text("Neighborhood") }, singleLine = true)
                    OutlinedTextField(value = bio, onValueChange = { bio = it.take(300) }, label = { Text("Bio") }, minLines = 2)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ClubConstants.INTENT_OPTIONS.forEach { opt ->
                            FilterChip(
                                selected = intent == opt,
                                onClick = { intent = opt },
                                label = { Text(opt, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(
                            name.trim().ifBlank { myProfile.displayName },
                            (age.toIntOrNull() ?: myProfile.age.toInt()).coerceIn(18, 99),
                            bio,
                            intent,
                            neighborhood,
                            photoUrl,
                            myProfile.accountStatus
                        )
                        showEditDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}
