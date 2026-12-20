package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CallSession
import com.example.data.ChatMessage
import com.example.data.ClubRepository
import com.example.data.LiveDeviceSnapshot
import com.example.data.LiveLocationShare
import com.example.data.MatchRoom
import com.example.data.MemberProfile
import com.example.data.PrivateDeviceRecord
import com.example.data.SafetyReport
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class VouchViewModel(
    private val repository: ClubRepository,
    val currentUserId: String,
    val currentUserEmail: String?,
    val initialPhotoUrl: String?
) : ViewModel() {

    private companion object {
        const val TAG = "VouchVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    private fun <T> Flow<T>.toUiState(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val myProfileState: StateFlow<UiState<MemberProfile?>> =
        repository.observeMyProfile(currentUserId).toUiState("profile")

    val myDeviceState: StateFlow<UiState<PrivateDeviceRecord?>> =
        repository.observeMyPrivateDevice(currentUserId).toUiState("device")

    val cityMembersState: StateFlow<UiState<List<MemberProfile>>> =
        myProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile != null && profile.cityKey.isNotBlank() && profile.humanVerified && profile.pledgeAccepted && profile.accountStatus == "active") {
                repository.observeCityMembers(currentUserId, profile.cityKey)
            } else {
                flowOf(emptyList())
            }
        }.toUiState("city members")

    val matchesState: StateFlow<UiState<List<MatchRoom>>> =
        myProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile != null && profile.accountStatus != "banned") {
                repository.observeMyMatches(currentUserId)
            } else {
                flowOf(emptyList())
            }
        }.toUiState("matches")

    val myReportsState: StateFlow<UiState<List<SafetyReport>>> =
        repository.observeMyReports(currentUserId).toUiState("reports")

    private val _activeMatchId = MutableStateFlow<String?>(null)
    val activeMatchId: StateFlow<String?> = _activeMatchId.asStateFlow()

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeMatchId.flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(currentUserId, matchId)
        }.toUiState("messages")

    val activeMatchLiveLocationsState: StateFlow<UiState<List<LiveLocationShare>>> =
        _activeMatchId.flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeLiveLocations(currentUserId, matchId)
        }.toUiState("live locations")

    val activeMatchCallsState: StateFlow<UiState<List<CallSession>>> =
        _activeMatchId.flatMapLatest { matchId ->
            if (matchId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMatchCalls(currentUserId, matchId)
        }.toUiState("video calls")

    // Combine partner live locations across up to 8 active matches for the Live City Radar screen
    val allSharedLocationsState: StateFlow<UiState<List<Pair<MatchRoom, LiveLocationShare>>>> =
        matchesState.flatMapLatest { state ->
            val matches = (state as? UiState.Success)?.data?.take(8).orEmpty()
            if (matches.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    matches.map { match ->
                        repository.observeLiveLocations(currentUserId, match.id)
                            .map { list ->
                                list.filter { it.userId != currentUserId && it.sharingEnabled }
                                    .map { match to it }
                            }
                            .catch { emit(emptyList()) }
                    }
                ) { arrays ->
                    arrays.flatMap { it }
                }
            }
        }.toUiState("shared city locations")

    // Incoming ringing call across recent matches
    val incomingCallState: StateFlow<Pair<MatchRoom, CallSession>?> =
        matchesState.flatMapLatest { state ->
            val matches = (state as? UiState.Success)?.data?.take(8).orEmpty()
            if (matches.isEmpty()) {
                flowOf(null)
            } else {
                combine(
                    matches.map { match ->
                        repository.observeMatchCalls(currentUserId, match.id)
                            .map { calls ->
                                calls.firstOrNull { it.status == "ringing" && it.calleeId == currentUserId }
                                    ?.let { match to it }
                            }
                            .catch { emit(null) }
                    }
                ) { array ->
                    array.firstOrNull { it != null }
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
    }

    fun setActiveMatch(matchId: String?) {
        _activeMatchId.value = matchId
    }

    fun completeOnboarding(
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        verificationCode: String,
        verificationHash: String,
        deviceSnapshot: LiveDeviceSnapshot,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.completeOnboarding(
                displayName = displayName,
                age = age,
                bio = bio,
                intentTag = intentTag,
                neighborhood = neighborhood,
                photoUrl = photoUrl,
                verificationCode = verificationCode,
                verificationHash = verificationHash,
                deviceSnapshot = deviceSnapshot,
                email = currentUserEmail
            )
            _isBusy.value = false
            result.onSuccess {
                _statusBanner.value = "Welcome to Vouch ${deviceSnapshot.city}. You're verified human."
                onSuccess()
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Unable to complete club verification."
            }
        }
    }

    fun updateProfile(
        displayName: String,
        age: Int,
        bio: String,
        intentTag: String,
        neighborhood: String,
        photoUrl: String?,
        accountStatus: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateProfile(
                displayName, age, bio, intentTag, neighborhood, photoUrl, accountStatus
            )
            _isBusy.value = false
            result.onSuccess {
                _statusBanner.value = "Club pass updated."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not update profile."
            }
        }
    }

    fun refreshLiveLocation(deviceSnapshot: LiveDeviceSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.refreshDeviceLocation(deviceSnapshot, currentUserEmail)
            _isBusy.value = false
            result.onSuccess {
                _statusBanner.value = "Live city locked to ${deviceSnapshot.city} on ${deviceSnapshot.deviceLabel}."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not refresh device location."
            }
        }
    }

    fun toggleLiveVisibility(active: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleLiveVisibility(active)
            result.onSuccess {
                _statusBanner.value = if (active) "Live presence visible in your city." else "Live presence paused."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to update visibility."
            }
        }
    }

    fun connectAndOpenChat(
        myProfile: MemberProfile,
        other: MemberProfile,
        initialMeetupSpot: String? = null,
        initialMeetupTime: String? = null,
        onConnected: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.connectWithMember(myProfile, other)
            result.onSuccess { matchId ->
                if (!initialMeetupSpot.isNullOrBlank()) {
                    val tempMatch = MatchRoom(
                        id = matchId,
                        memberUids = if (myProfile.userId < other.userId) {
                            listOf(myProfile.userId, other.userId)
                        } else {
                            listOf(other.userId, myProfile.userId)
                        }
                    )
                    repository.sendMessage(
                        match = tempMatch,
                        messageType = "meetup",
                        text = "Let's meet up for real at $initialMeetupSpot!",
                        meetupSpot = initialMeetupSpot,
                        meetupTimeLabel = initialMeetupTime ?: "This week"
                    )
                }
                _isBusy.value = false
                _activeMatchId.value = matchId
                onConnected(matchId)
            }.onFailure {
                _isBusy.value = false
                _statusBanner.value = it.localizedMessage ?: "Could not connect right now."
            }
        }
    }

    fun sendTextMessage(match: MatchRoom, text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            val result = repository.sendMessage(match, "text", text)
            result.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to send message."
            }
        }
    }

    fun sendMediaMessage(match: MatchRoom, isVideo: Boolean, uriString: String) {
        viewModelScope.launch {
            val type = if (isVideo) "video" else "photo"
            val label = if (isVideo) "Shared a free video clip" else "Shared a free photo"
            val result = repository.sendMessage(match, type, label, mediaLocalUri = uriString)
            result.onSuccess {
                _statusBanner.value = if (isVideo) "Video attached (100% Free)." else "Photo attached (100% Free)."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to send media."
            }
        }
    }

    fun sendMeetupInvite(match: MatchRoom, spot: String, timeLabel: String, note: String) {
        viewModelScope.launch {
            val result = repository.sendMessage(
                match = match,
                messageType = "meetup",
                text = note.ifBlank { "Let's actually meet up at $spot." },
                meetupSpot = spot,
                meetupTimeLabel = timeLabel
            )
            result.onSuccess {
                _statusBanner.value = "Meetup invite sent."
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not send meetup invite."
            }
        }
    }

    fun respondToMeetup(match: MatchRoom, messageId: String, accept: Boolean) {
        viewModelScope.launch {
            val result = repository.respondToMeetup(match, messageId, if (accept) "accepted" else "declined")
            result.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not update meetup invite."
            }
        }
    }

    fun setMatchLiveLocationShare(
        match: MatchRoom,
        enabled: Boolean,
        deviceSnapshot: LiveDeviceSnapshot
    ) {
        viewModelScope.launch {
            val result = repository.updateLiveLocationShare(match, enabled, deviceSnapshot)
            result.onSuccess {
                _statusBanner.value = if (enabled) {
                    "Sharing live ${deviceSnapshot.deviceLabel} location with ${match.partnerName(currentUserId)}."
                } else {
                    "Stopped live location sharing with ${match.partnerName(currentUserId)}."
                }
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Failed to update live location share."
            }
        }
    }

    fun startVideoCall(
        match: MatchRoom,
        callerName: String,
        callerDevice: String,
        onStarted: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.startVideoCall(match, callerName, callerDevice)
            _isBusy.value = false
            result.onSuccess(onStarted).onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not start video call."
            }
        }
    }

    fun updateCallStatus(matchId: String, callId: String, status: String) {
        viewModelScope.launch {
            val result = repository.updateCallStatus(matchId, callId, status)
            result.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Call status update failed."
            }
        }
    }

    fun submitReport(
        reportedUserId: String,
        reportedUserName: String,
        reason: String,
        details: String,
        onSubmitted: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitReport(reportedUserId, reportedUserName, reason, details)
            _isBusy.value = false
            result.onSuccess {
                _statusBanner.value = "Report logged for permanent lifetime ban review."
                onSubmitted()
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Could not submit report."
            }
        }
    }
}
