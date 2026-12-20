package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object ClubRoutes {
    const val DISCOVER = "discover"
    const val MATCHES = "matches"
    const val LIVE = "live"
    const val PASS = "pass"
    const val CHAT = "chat/{matchId}"
    const val CALL = "call/{matchId}/{callId}"

    fun chat(matchId: String) = "chat/$matchId"
    fun call(matchId: String, callId: String) = "call/$matchId/$callId"
}

object ClubConstants {
    val INTENT_OPTIONS = listOf(
        "Real meetup this week",
        "Serious relationship",
        "Dinner & conversation",
        "Coffee & walk",
        "Long-term partner"
    )

    val REPORT_REASONS = listOf(
        "AI, bot, or automated account",
        "Playing games / time-wasting",
        "No-show to agreed meetup",
        "Fake or non-human profile",
        "Harassment or safety concern"
    )

    val LIVENESS_PROMPTS = listOf(
        "Show 2 fingers & smile",
        "Turn your head slightly right",
        "Give a calm thumbs-up",
        "Touch your chin & look forward",
        "Tilt your head left & smile"
    )

    fun normalizeCityKey(city: String): String {
        val cleaned = city.trim().lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return if (cleaned.length >= 2) cleaned.take(80) else "unknown_city"
    }

    fun buildMatchId(uidA: String, uidB: String): String {
        return if (uidA < uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
    }
}

@Keep
@IgnoreExtraProperties
data class MemberProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val age: Long = 25L,
    val bio: String = "",
    val intentTag: String = "Real meetup this week",
    val city: String = "",
    val cityKey: String = "",
    val neighborhood: String? = null,
    val photoUrl: String? = null,
    val humanVerified: Boolean = false,
    val verificationCode: String = "",
    val verificationHash: String? = null,
    val pledgeAccepted: Boolean = false,
    @ServerTimestamp val pledgeAcceptedAt: Timestamp? = null,
    val deviceLabel: String = "",
    val liveSharingActive: Boolean = true,
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateDeviceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val installDeviceId: String = "",
    val deviceManufacturer: String = "",
    val deviceModel: String = "",
    val osVersion: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val city: String = "",
    val cityKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MatchRoom(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val memberAId: String = "",
    val memberBId: String = "",
    val memberAName: String = "",
    val memberBName: String = "",
    val memberAPhoto: String? = null,
    val memberBPhoto: String? = null,
    val memberADevice: String = "",
    val memberBDevice: String = "",
    val cityKey: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val meetupStatus: String = "none",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun partnerId(myUid: String): String = if (memberAId == myUid) memberBId else memberAId
    fun partnerName(myUid: String): String = if (memberAId == myUid) memberBName else memberAName
    fun partnerPhoto(myUid: String): String? = if (memberAId == myUid) memberBPhoto else memberAPhoto
    fun partnerDevice(myUid: String): String = if (memberAId == myUid) memberBDevice else memberADevice
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "text",
    val text: String = "",
    val mediaLocalUri: String? = null,
    val meetupSpot: String? = null,
    val meetupTimeLabel: String? = null,
    val meetupResponse: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveLocationShare(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val sharingEnabled: Boolean = false,
    val deviceLabel: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val city: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val memberUids: List<String> = emptyList(),
    val callerName: String = "",
    val callerDevice: String = "",
    val status: String = "ringing",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafetyReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val reportedUserId: String = "",
    val reportedUserName: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "submitted",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LiveDeviceSnapshot(
    val installDeviceId: String,
    val manufacturer: String,
    val model: String,
    val deviceLabel: String,
    val osVersion: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val city: String,
    val cityKey: String,
    val capturedAtMillis: Long,
    val fromHardwareGps: Boolean,
    val stateOrRegion: String = "",
    val country: String = "",
    val provider: String = "gps",
    val isMockLocation: Boolean = false,
    val fixAgeSeconds: Long = 0L
)
