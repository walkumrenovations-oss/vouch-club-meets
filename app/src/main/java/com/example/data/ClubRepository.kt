package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ClubRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before continuing.")
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    fun observeMyProfile(userId: String): Flow<MemberProfile?> = flow {
        val path = "members/$userId"
        emitAll(
            db.collection("members").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        MemberProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeMyPrivateDevice(userId: String): Flow<PrivateDeviceRecord?> = flow {
        val path = "users/$userId/private/device"
        emitAll(
            db.collection("users").document(userId)
                .collection("private").document("device")
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        PrivateDeviceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(userId, OperationType.GET, path)
        )
    }

    fun observeCityMembers(currentUserId: String, cityKey: String): Flow<List<MemberProfile>> = flow {
        val path = "members"
        emitAll(
            db.collection("members")
                .whereEqualTo("cityKey", cityKey)
                .whereEqualTo("humanVerified", true)
                .whereEqualTo("pledgeAccepted", true)
                .whereEqualTo("accountStatus", "active")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemberProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.userId != currentUserId }
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMyMatches(currentUserId: String): Flow<List<MatchRoom>> = flow {
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MatchRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMessages(currentUserId: String, matchId: String): Flow<List<ChatMessage>> = flow {
        val path = "matches/$matchId/messages"
        emitAll(
            db.collection("matches").document(matchId).collection("messages")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeLiveLocations(currentUserId: String, matchId: String): Flow<List<LiveLocationShare>> = flow {
        val path = "matches/$matchId/liveLocations"
        emitAll(
            db.collection("matches").document(matchId).collection("liveLocations")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LiveLocationShare::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMatchCalls(currentUserId: String, matchId: String): Flow<List<CallSession>> = flow {
        val path = "matches/$matchId/calls"
        emitAll(
            db.collection("matches").document(matchId).collection("calls")
                .whereArrayContains("memberUids", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CallSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    fun observeMyReports(currentUserId: String): Flow<List<SafetyReport>> = flow {
        val path = "reports"
        emitAll(
            db.collection("reports")
                .whereEqualTo("reporterId", currentUserId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SafetyReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(currentUserId, OperationType.LIST, path)
        )
    }

    suspend fun completeOnboarding(
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        verificationCode: String,
        verificationHash: String,
        deviceSnapshot: LiveDeviceSnapshot,
        email: String?
    ): Result<Unit> {
        var path = "members/unauthenticated"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40)
            require(cleanName.length >= 2) { "Display name must be at least 2 characters." }
            require(age in 18..99) { "You must be 18 or older to join Vouch." }
            val cleanIntent = if (intentTag in ClubConstants.INTENT_OPTIONS) intentTag else ClubConstants.INTENT_OPTIONS.first()
            val cleanCity = deviceSnapshot.city.trim().ifBlank { "Local City" }.take(80)
            val cleanCityKey = ClubConstants.normalizeCityKey(cleanCity)
            val cleanCode = verificationCode.trim().take(12)
            require(cleanCode.length >= 4) { "Human verification code is missing." }

            val memberRef = db.collection("members").document(uid)
            val privateRef = db.collection("users").document(uid).collection("private").document("device")
            path = memberRef.path

            val memberMap = mapOf<String, Any?>(
                "userId" to uid,
                "displayName" to cleanName,
                "age" to age.toLong(),
                "bio" to bio.trim().take(300),
                "intentTag" to cleanIntent,
                "city" to cleanCity,
                "cityKey" to cleanCityKey,
                "neighborhood" to neighborhood.trim().take(60).ifBlank { null },
                "photoUrl" to photoUrl?.trim()?.take(500)?.ifBlank { null },
                "humanVerified" to true,
                "verificationCode" to cleanCode,
                "verificationHash" to verificationHash.trim().take(128).ifBlank { null },
                "pledgeAccepted" to true,
                "pledgeAcceptedAt" to FieldValue.serverTimestamp(),
                "deviceLabel" to deviceSnapshot.deviceLabel.take(80).ifBlank { "Android Device" },
                "liveSharingActive" to true,
                "accountStatus" to "active",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val deviceMap = mapOf<String, Any?>(
                "userId" to uid,
                "email" to email?.trim()?.take(160)?.ifBlank { null },
                "installDeviceId" to deviceSnapshot.installDeviceId.take(80),
                "deviceManufacturer" to deviceSnapshot.manufacturer.take(60),
                "deviceModel" to deviceSnapshot.model.take(60),
                "osVersion" to deviceSnapshot.osVersion.take(40),
                "latitude" to deviceSnapshot.latitude.coerceIn(-90.0, 90.0),
                "longitude" to deviceSnapshot.longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to deviceSnapshot.accuracyMeters.coerceIn(0.0, 50000.0),
                "city" to cleanCity,
                "cityKey" to cleanCityKey,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val batch = db.batch()
            batch.set(memberRef, memberMap)
            batch.set(privateRef, deviceMap)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        accountStatus: String
    ): Result<Unit> {
        var path = "members/unauthenticated"
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(40)
            require(cleanName.length >= 2) { "Display name must be at least 2 characters." }
            require(age in 18..99) { "Age must be between 18 and 99." }
            val safeStatus = if (accountStatus == "paused") "paused" else "active"
            val docRef = db.collection("members").document(uid)
            path = docRef.path

            val updates = mapOf<String, Any?>(
                "displayName" to cleanName,
                "age" to age.toLong(),
                "bio" to bio.trim().take(300),
                "intentTag" to (if (intentTag in ClubConstants.INTENT_OPTIONS) intentTag else ClubConstants.INTENT_OPTIONS.first()),
                "neighborhood" to neighborhood.trim().take(60),
                "photoUrl" to photoUrl?.trim()?.take(500),
                "accountStatus" to safeStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun refreshDeviceLocation(
        deviceSnapshot: LiveDeviceSnapshot,
        email: String?
    ): Result<Unit> {
        var path = "users/unauthenticated/private/device"
        return try {
            val uid = requireUserId()
            val memberRef = db.collection("members").document(uid)
            val deviceRef = db.collection("users").document(uid).collection("private").document("device")
            path = deviceRef.path

            val cleanCity = deviceSnapshot.city.trim().ifBlank { "Local City" }.take(80)
            val cleanCityKey = ClubConstants.normalizeCityKey(cleanCity)

            val existing = deviceRef.get().await()
            if (existing.exists()) {
                val updates = mapOf<String, Any?>(
                    "email" to email?.trim()?.take(160)?.ifBlank { null },
                    "installDeviceId" to deviceSnapshot.installDeviceId.take(80),
                    "deviceManufacturer" to deviceSnapshot.manufacturer.take(60),
                    "deviceModel" to deviceSnapshot.model.take(60),
                    "osVersion" to deviceSnapshot.osVersion.take(40),
                    "latitude" to deviceSnapshot.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to deviceSnapshot.longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to deviceSnapshot.accuracyMeters.coerceIn(0.0, 50000.0),
                    "city" to cleanCity,
                    "cityKey" to cleanCityKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                deviceRef.update(updates).await()
            } else {
                val createMap = mapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email?.trim()?.take(160)?.ifBlank { null },
                    "installDeviceId" to deviceSnapshot.installDeviceId.take(80),
                    "deviceManufacturer" to deviceSnapshot.manufacturer.take(60),
                    "deviceModel" to deviceSnapshot.model.take(60),
                    "osVersion" to deviceSnapshot.osVersion.take(40),
                    "latitude" to deviceSnapshot.latitude.coerceIn(-90.0, 90.0),
                    "longitude" to deviceSnapshot.longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to deviceSnapshot.accuracyMeters.coerceIn(0.0, 50000.0),
                    "city" to cleanCity,
                    "cityKey" to cleanCityKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                deviceRef.set(createMap).await()
            }

            memberRef.update(
                mapOf(
                    "city" to cleanCity,
                    "cityKey" to cleanCityKey,
                    "deviceLabel" to deviceSnapshot.deviceLabel.take(80).ifBlank { "Android Device" },
                    "liveSharingActive" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLiveVisibility(active: Boolean): Result<Unit> {
        var path = "members/unauthenticated"
        return try {
            val uid = requireUserId()
            val ref = db.collection("members").document(uid)
            path = ref.path
            ref.update(
                mapOf(
                    "liveSharingActive" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun connectWithMember(myProfile: MemberProfile, other: MemberProfile): Result<String> {
        var path = "matches"
        return try {
            val uid = requireUserId()
            val matchId = ClubConstants.buildMatchId(uid, other.userId)
            val docRef = db.collection("matches").document(matchId)
            path = docRef.path

            val snap = docRef.get().await()
            if (!snap.exists()) {
                val isFirstA = uid < other.userId
                val a = if (isFirstA) myProfile else other
                val b = if (isFirstA) other else myProfile
                val payload = mapOf<String, Any?>(
                    "memberUids" to listOf(a.userId, b.userId),
                    "memberAId" to a.userId,
                    "memberBId" to b.userId,
                    "memberAName" to a.displayName.take(40).ifBlank { "Member" },
                    "memberBName" to b.displayName.take(40).ifBlank { "Member" },
                    "memberAPhoto" to a.photoUrl?.take(500)?.ifBlank { null },
                    "memberBPhoto" to b.photoUrl?.take(500)?.ifBlank { null },
                    "memberADevice" to a.deviceLabel.take(80).ifBlank { "Android" },
                    "memberBDevice" to b.deviceLabel.take(80).ifBlank { "Android" },
                    "cityKey" to myProfile.cityKey,
                    "lastMessageText" to "Connected in ${myProfile.city} — chat, media & video calls are 100% free.",
                    "lastMessageSenderId" to uid,
                    "meetupStatus" to "none",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            }
            Result.success(matchId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        match: MatchRoom,
        messageType: String,
        text: String,
        mediaLocalUri: String? = null,
        meetupSpot: String? = null,
        meetupTimeLabel: String? = null
    ): Result<Unit> {
        var path = "matches/${match.id}/messages"
        return try {
            val uid = requireUserId()
            require(match.id.isNotBlank()) { "Invalid match room." }
            val safeType = if (messageType in listOf("text", "photo", "video", "meetup")) messageType else "text"
            val trimmed = text.trim().take(1000)
            val msgRef = db.collection("matches").document(match.id).collection("messages").document()
            path = msgRef.path

            val msgPayload = mapOf<String, Any?>(
                "senderId" to uid,
                "memberUids" to match.memberUids,
                "messageType" to safeType,
                "text" to trimmed,
                "mediaLocalUri" to mediaLocalUri?.take(500)?.ifBlank { null },
                "meetupSpot" to meetupSpot?.trim()?.take(120)?.ifBlank { null },
                "meetupTimeLabel" to meetupTimeLabel?.trim()?.take(80)?.ifBlank { null },
                "meetupResponse" to if (safeType == "meetup") "pending" else null,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val summary = when (safeType) {
                "photo" -> "Shared a photo (Free)"
                "video" -> "Shared a video (Free)"
                "meetup" -> "Meetup invite: ${meetupSpot ?: "Let's meet"}"
                else -> trimmed.take(300)
            }

            val matchUpdates = mutableMapOf<String, Any>(
                "lastMessageText" to summary.take(300),
                "lastMessageSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeType == "meetup") {
                matchUpdates["meetupStatus"] = "proposed"
            }

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(db.collection("matches").document(match.id), matchUpdates)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToMeetup(
        match: MatchRoom,
        messageId: String,
        response: String
    ): Result<Unit> {
        var path = "matches/${match.id}/messages/$messageId"
        return try {
            val uid = requireUserId()
            val safeResp = if (response == "accepted") "accepted" else "declined"
            val msgRef = db.collection("matches").document(match.id).collection("messages").document(messageId)
            val matchRef = db.collection("matches").document(match.id)
            val batch = db.batch()
            batch.update(msgRef, mapOf("meetupResponse" to safeResp))
            batch.update(
                matchRef,
                mapOf(
                    "meetupStatus" to safeResp,
                    "lastMessageText" to if (safeResp == "accepted") "Meetup accepted! See you there." else "Meetup declined — propose a new time.",
                    "lastMessageSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLiveLocationShare(
        match: MatchRoom,
        sharingEnabled: Boolean,
        deviceSnapshot: LiveDeviceSnapshot
    ): Result<Unit> {
        var path = "matches/${match.id}/liveLocations"
        return try {
            val uid = requireUserId()
            val locRef = db.collection("matches").document(match.id)
                .collection("liveLocations").document(uid)
            path = locRef.path

            val payload = mapOf<String, Any>(
                "userId" to uid,
                "memberUids" to match.memberUids,
                "sharingEnabled" to sharingEnabled,
                "deviceLabel" to deviceSnapshot.deviceLabel.take(80).ifBlank { "Android" },
                "latitude" to deviceSnapshot.latitude.coerceIn(-90.0, 90.0),
                "longitude" to deviceSnapshot.longitude.coerceIn(-180.0, 180.0),
                "accuracyMeters" to deviceSnapshot.accuracyMeters.coerceIn(0.0, 50000.0),
                "city" to deviceSnapshot.city.take(80).ifBlank { "Local City" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            locRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun startVideoCall(
        match: MatchRoom,
        callerName: String,
        callerDevice: String
    ): Result<String> {
        var path = "matches/${match.id}/calls"
        return try {
            val uid = requireUserId()
            val calleeId = match.partnerId(uid)
            val callRef = db.collection("matches").document(match.id).collection("calls").document()
            path = callRef.path
            val payload = mapOf<String, Any>(
                "callerId" to uid,
                "calleeId" to calleeId,
                "memberUids" to match.memberUids,
                "callerName" to callerName.take(60).ifBlank { "Member" },
                "callerDevice" to callerDevice.take(80).ifBlank { "Android" },
                "status" to "ringing",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(callRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(matchId: String, callId: String, status: String): Result<Unit> {
        var path = "matches/$matchId/calls/$callId"
        return try {
            requireUserId()
            val safeStatus = if (status in listOf("connected", "declined", "ended")) status else "ended"
            db.collection("matches").document(matchId).collection("calls").document(callId)
                .update(
                    mapOf(
                        "status" to safeStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitReport(
        reportedUserId: String,
        reportedUserName: String,
        reason: String,
        details: String
    ): Result<Unit> {
        var path = "reports"
        return try {
            val uid = requireUserId()
            require(reportedUserId.isNotBlank() && reportedUserId != uid) { "Cannot report your own profile." }
            val safeReason = if (reason in ClubConstants.REPORT_REASONS) reason else ClubConstants.REPORT_REASONS.first()
            val ref = db.collection("reports").document()
            path = ref.path
            val payload = mapOf<String, Any>(
                "reporterId" to uid,
                "reportedUserId" to reportedUserId,
                "reportedUserName" to reportedUserName.take(80).ifBlank { "Member" },
                "reason" to safeReason,
                "details" to details.trim().take(500),
                "status" to "submitted",
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
