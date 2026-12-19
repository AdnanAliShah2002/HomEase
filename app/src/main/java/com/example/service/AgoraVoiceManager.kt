package com.example.service

import android.content.Context
import android.util.Log
import com.example.data.remote.HomEaseSupabaseClient
import com.example.data.repository.HomeaseRepository
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "AgoraVoiceManager"

sealed class CallState {
    data object Idle : CallState()
    data class Connecting(
        val jobId: String,
        val channelName: String,
        val targetName: String,
        val targetRole: String,
        val targetPhone: String
    ) : CallState()

    data class Connected(
        val jobId: String,
        val channelName: String,
        val targetName: String,
        val targetRole: String,
        val targetPhone: String,
        val durationSeconds: Int = 0,
        val isMuted: Boolean = false,
        val isSpeaker: Boolean = true,
        val remoteUserConnected: Boolean = false
    ) : CallState()

    data class Ended(
        val jobId: String,
        val durationSeconds: Int,
        val reason: String = "Call ended"
    ) : CallState()
}

class AgoraVoiceManager private constructor(private val appContext: Context) {

    companion object {
        const val AGORA_APP_ID = "3014ea1db0a84f5ca24477ad98c0f495"

        fun expectedChannelName(jobId: String): String {
            val clean = jobId.trim().lowercase().replace("-", "").take(16)
            return "job_$clean"
        }

        @Volatile
        private var INSTANCE: AgoraVoiceManager? = null

        fun getInstance(context: Context): AgoraVoiceManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AgoraVoiceManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private var rtcEngine: RtcEngine? = null
    private var configuredAppId: String? = null
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var timerJob: Job? = null
    private var connectionTimeoutJob: Job? = null
    private var ringingTimeoutJob: Job? = null

    private val _callState = MutableStateFlow<CallState>(CallState.Idle)
    val callState: StateFlow<CallState> = _callState.asStateFlow()

    private var currentCallLogId: String? = null
    private var callStartEpochMs: Long = 0L
    private var activeSupabaseClient: HomEaseSupabaseClient? = null
    private var activeJobId: String = ""
    private var activeChannelName: String = ""
    @Volatile
    private var isIncomingSession: Boolean = false
    @Volatile
    private var remoteUserAccepted: Boolean = false

    private val rtcEventHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            Log.d(TAG, "Joined Agora channel: $channel with uid: $uid, incoming=$isIncomingSession, remoteAccepted=$remoteUserAccepted")
            scope.launch {
                connectionTimeoutJob?.cancel()
                val current = _callState.value
                if (current is CallState.Connecting) {
                    val isConnected = isIncomingSession || remoteUserAccepted
                    _callState.value = CallState.Connected(
                        jobId = current.jobId,
                        channelName = current.channelName,
                        targetName = current.targetName,
                        targetRole = current.targetRole,
                        targetPhone = current.targetPhone,
                        durationSeconds = 0,
                        isMuted = false,
                        isSpeaker = true,
                        remoteUserConnected = isConnected
                    )
                    if (isConnected) {
                        startDurationTimer()
                    } else {
                        startRingingTimeout()
                    }
                }
            }
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            Log.d(TAG, "Remote user joined: $uid")
            scope.launch {
                connectionTimeoutJob?.cancel()
                ringingTimeoutJob?.cancel()
                val current = _callState.value
                if (current is CallState.Connected && !current.remoteUserConnected) {
                    _callState.value = current.copy(remoteUserConnected = true, durationSeconds = 0)
                    startDurationTimer()
                }
            }
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            Log.d(TAG, "Remote user offline: $uid, reason: $reason")
            scope.launch {
                val current = _callState.value
                if (current is CallState.Connected) {
                    _callState.value = current.copy(remoteUserConnected = false)
                }
            }
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            Log.d(TAG, "Agora connectionStateChanged: state=$state, reason=$reason")
            if (state == Constants.CONNECTION_STATE_FAILED) {
                val errorMsg = when (reason) {
                    Constants.CONNECTION_CHANGED_INVALID_TOKEN, 8 ->
                        "Voice call authentication failed. Please retry or use Direct Cellular Call."
                    Constants.CONNECTION_CHANGED_TOKEN_EXPIRED, 9 ->
                        "Voice call session expired. Please call again."
                    Constants.CONNECTION_CHANGED_REJECTED_BY_SERVER, 10 ->
                        "Voice call was rejected by the server. Please retry."
                    else ->
                        "Voice call connection failed (reason $reason). Please check your network."
                }
                scope.launch {
                    handleConnectionFailed(errorMsg)
                }
            }
        }

        override fun onTokenPrivilegeWillExpire(token: String?) {
            Log.d(TAG, "Agora RTC token expiring soon — renewing server-side")
            val client = activeSupabaseClient
            val jobId = activeJobId
            val channel = activeChannelName
            if (client == null || jobId.isBlank() || channel.isBlank()) {
                scope.launch { handleConnectionFailed("Voice call session could not be renewed.") }
                return
            }
            scope.launch {
                val renewResult = client.fetchAgoraToken(channel, jobId)
                val fresh = renewResult.getOrNull()
                if (fresh != null) {
                    val code = rtcEngine?.renewToken(fresh.token) ?: -1
                    if (code < 0) {
                        Log.w(TAG, "Agora renewToken failed with code: $code")
                        handleConnectionFailed("Voice call session could not be renewed.")
                    }
                } else {
                    Log.w(TAG, "Failed to refresh Agora token before expiry")
                    handleConnectionFailed("Voice call session expired. Please call again.")
                }
            }
        }

        override fun onError(err: Int) {
            Log.e(TAG, "Agora RTC error: $err")
            if (err == 110 || err == 109 || err == Constants.ERR_INVALID_TOKEN || err == Constants.ERR_TOKEN_EXPIRED) {
                val errorMsg = "Voice call authentication error ($err). Please retry or use Direct Cellular Call."
                scope.launch {
                    handleConnectionFailed(errorMsg)
                }
            } else if (err == 17 || err == Constants.ERR_JOIN_CHANNEL_REJECTED) {
                scope.launch {
                    handleConnectionFailed("Unable to join voice call channel (code 17).")
                }
            }
        }
    }

    private fun handleConnectionFailed(reason: String) {
        val current = _callState.value
        val jobId = when (current) {
            is CallState.Connecting -> current.jobId
            is CallState.Connected -> current.jobId
            is CallState.Ended -> current.jobId
            CallState.Idle -> ""
        }
        connectionTimeoutJob?.cancel()
        ringingTimeoutJob?.cancel()
        timerJob?.cancel()
        clearActiveRenewalContext()
        try {
            rtcEngine?.leaveChannel()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to leave channel: ${e.message}")
        }
        if (current !is CallState.Ended) {
            _callState.value = CallState.Ended(jobId, 0, reason)
        }
    }

    private fun clearActiveRenewalContext() {
        activeSupabaseClient = null
        activeJobId = ""
        activeChannelName = ""
    }

    private fun startConnectionTimeout() {
        connectionTimeoutJob?.cancel()
        connectionTimeoutJob = scope.launch {
            delay(25000L)
            val current = _callState.value
            if (current is CallState.Connecting) {
                Log.w(TAG, "Call connection timed out after 25s")
                handleConnectionFailed("Call timed out. No response from remote party or network error.")
            }
        }
    }

    private fun startRingingTimeout() {
        ringingTimeoutJob?.cancel()
        ringingTimeoutJob = scope.launch {
            delay(45000L)
            val current = _callState.value
            if (current is CallState.Connected && !current.remoteUserConnected) {
                Log.w(TAG, "Ringing timed out after 45s without callee connecting")
                handleConnectionFailed("No answer. The call was not picked up.")
            }
        }
    }

    fun markRemoteUserConnected() {
        remoteUserAccepted = true
        scope.launch {
            connectionTimeoutJob?.cancel()
            ringingTimeoutJob?.cancel()
            val current = _callState.value
            if (current is CallState.Connected && !current.remoteUserConnected) {
                _callState.value = current.copy(remoteUserConnected = true, durationSeconds = 0)
                startDurationTimer()
            }
        }
    }

    private fun ensureEngineInitialized(appId: String = AGORA_APP_ID): Boolean {
        val targetAppId = appId.ifBlank { AGORA_APP_ID }
        if (rtcEngine != null && configuredAppId != null && configuredAppId != targetAppId) {
            try {
                RtcEngine.destroy()
            } catch (_: Exception) {
            }
            rtcEngine = null
            configuredAppId = null
        }
        if (rtcEngine == null) {
            try {
                val config = RtcEngineConfig().apply {
                    mContext = appContext
                    mAppId = targetAppId
                    mEventHandler = rtcEventHandler
                    mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                }
                rtcEngine = RtcEngine.create(config).apply {
                    enableAudio()
                    setEnableSpeakerphone(true)
                }
                configuredAppId = targetAppId
            } catch (e: Exception) {
                Log.e(TAG, "Failed to initialize Agora RtcEngine", e)
                return false
            }
        }
        return rtcEngine != null
    }

    private suspend fun resolveRtcToken(
        supabaseClient: HomEaseSupabaseClient?,
        channelName: String,
        jobId: String
    ): Result<HomEaseSupabaseClient.AgoraTokenResponse> {
        if (supabaseClient == null) {
            return Result.failure(IllegalStateException("Voice calling requires an authenticated server session."))
        }
        val tokenResult = supabaseClient.fetchAgoraToken(channelName, jobId)
        val remoteToken = tokenResult.getOrNull()
        if (remoteToken != null && remoteToken.token.isNotBlank()) {
            Log.d(TAG, "Acquired server-minted Agora RTC token from Supabase")
            return Result.success(remoteToken)
        }
        return Result.failure(
            tokenResult.exceptionOrNull()
                ?: IllegalStateException("Voice calling token service is unavailable. Please use Direct Cellular Call.")
        )
    }

    fun startCall(
        jobId: String,
        targetName: String,
        targetRole: String,
        targetPhone: String,
        currentUserId: String,
        repository: HomeaseRepository? = null,
        supabaseClient: HomEaseSupabaseClient? = null
    ) {
        isIncomingSession = false
        remoteUserAccepted = false
        val channelName = expectedChannelName(jobId)
        activeSupabaseClient = supabaseClient
        activeJobId = jobId
        activeChannelName = channelName

        _callState.value = CallState.Connecting(
            jobId = jobId,
            channelName = channelName,
            targetName = targetName,
            targetRole = targetRole,
            targetPhone = targetPhone
        )

        callStartEpochMs = System.currentTimeMillis()

        // Log call start to Supabase & Room
        scope.launch(Dispatchers.IO) {
            try {
                val callId = supabaseClient?.logCallStart(jobId, currentUserId)?.getOrNull()
                    ?: java.util.UUID.randomUUID().toString()
                currentCallLogId = callId

                repository?.insertCallLog(
                    com.example.data.db.CallLogEntity(
                        id = callId,
                        jobId = jobId,
                        callerId = currentUserId,
                        startedAtEpochMs = callStartEpochMs
                    )
                )
            } catch (e: Exception) {
                Log.w(TAG, "Could not log call start: ${e.message}")
            }
        }

        scope.launch {
            try {
                val tokenResult = resolveRtcToken(supabaseClient, channelName, jobId)
                if (tokenResult.isFailure) {
                    val err = tokenResult.exceptionOrNull()?.message
                        ?: "Voice calling is unavailable right now. Use Direct Cellular Call."
                    Log.e(TAG, "Agora token acquisition failed: $err")
                    handleConnectionFailed(err)
                    return@launch
                }
                val tokenData = tokenResult.getOrThrow()
                if (!ensureEngineInitialized(tokenData.appId)) {
                    handleConnectionFailed("Audio engine unavailable on this device. Please use Direct Cellular Call.")
                    return@launch
                }
                val options = ChannelMediaOptions().apply {
                    channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                    clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                    autoSubscribeAudio = true
                    publishMicrophoneTrack = true
                }
                Log.d(TAG, "Joining Agora channel $channelName with server-minted token")
                val joinResult = rtcEngine?.joinChannel(tokenData.token, tokenData.channelName, tokenData.uid, options) ?: -1
                if (joinResult < 0) {
                    Log.e(TAG, "joinChannel failed with code: $joinResult")
                    handleConnectionFailed("Failed to start voice call (Agora code $joinResult)")
                    return@launch
                }
                rtcEngine?.setEnableSpeakerphone(true)
                startConnectionTimeout()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to join Agora channel", e)
                handleConnectionFailed("Failed to connect audio: ${e.message}")
            }
        }
    }

    fun joinIncomingCall(
        jobId: String,
        channelName: String,
        targetName: String,
        targetRole: String,
        targetPhone: String,
        currentUserId: String,
        repository: HomeaseRepository? = null,
        supabaseClient: HomEaseSupabaseClient? = null
    ) {
        val expectedChannel = expectedChannelName(jobId)
        if (channelName != expectedChannel) {
            Log.w(TAG, "Rejected incoming call signal with mismatched channel")
            _callState.value = CallState.Ended(jobId, 0, "Invalid incoming call channel.")
            return
        }
        isIncomingSession = true
        remoteUserAccepted = true
        activeSupabaseClient = supabaseClient
        activeJobId = jobId
        activeChannelName = expectedChannel
        _callState.value = CallState.Connecting(
            jobId = jobId,
            channelName = expectedChannel,
            targetName = targetName,
            targetRole = targetRole,
            targetPhone = targetPhone
        )

        callStartEpochMs = System.currentTimeMillis()

        scope.launch {
            try {
                val tokenResult = resolveRtcToken(supabaseClient, expectedChannel, jobId)
                if (tokenResult.isFailure) {
                    val err = tokenResult.exceptionOrNull()?.message
                        ?: "Voice calling is unavailable right now. Use Direct Cellular Call."
                    Log.e(TAG, "Agora incoming token acquisition failed: $err")
                    handleConnectionFailed(err)
                    return@launch
                }
                val tokenData = tokenResult.getOrThrow()
                if (!ensureEngineInitialized(tokenData.appId)) {
                    handleConnectionFailed("Audio engine unavailable on this device. Please use Direct Cellular Call.")
                    return@launch
                }
                val options = ChannelMediaOptions().apply {
                    channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                    clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                    autoSubscribeAudio = true
                    publishMicrophoneTrack = true
                }
                Log.d(TAG, "Joining Agora incoming channel $expectedChannel with server-minted token")
                val joinResult = rtcEngine?.joinChannel(tokenData.token, tokenData.channelName, tokenData.uid, options) ?: -1
                if (joinResult < 0) {
                    Log.e(TAG, "joinChannel for incoming call failed with code: $joinResult")
                    handleConnectionFailed("Failed to answer voice call (Agora code $joinResult)")
                    return@launch
                }
                rtcEngine?.setEnableSpeakerphone(true)
                startConnectionTimeout()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to join Agora channel for incoming call", e)
                handleConnectionFailed("Failed to connect audio: ${e.message}")
            }
        }
    }

    private fun startDurationTimer() {
        timerJob?.cancel()
        timerJob = scope.launch {
            var seconds = 0
            while (isActive) {
                delay(1000L)
                seconds++
                val current = _callState.value
                if (current is CallState.Connected) {
                    _callState.value = current.copy(durationSeconds = seconds)
                }
            }
        }
    }

    fun toggleMute() {
        val current = _callState.value
        if (current is CallState.Connected) {
            val newMuted = !current.isMuted
            rtcEngine?.muteLocalAudioStream(newMuted)
            _callState.value = current.copy(isMuted = newMuted)
        }
    }

    fun toggleSpeaker() {
        val current = _callState.value
        if (current is CallState.Connected) {
            val newSpeaker = !current.isSpeaker
            rtcEngine?.setEnableSpeakerphone(newSpeaker)
            _callState.value = current.copy(isSpeaker = newSpeaker)
        }
    }

    fun endCall(
        repository: HomeaseRepository? = null,
        supabaseClient: HomEaseSupabaseClient? = null,
        reason: String = "Call ended"
    ) {
        connectionTimeoutJob?.cancel()
        ringingTimeoutJob?.cancel()
        timerJob?.cancel()
        clearActiveRenewalContext()
        val current = _callState.value
        val duration = if (current is CallState.Connected) current.durationSeconds else 0
        val jobId = when (current) {
            is CallState.Connected -> current.jobId
            is CallState.Connecting -> current.jobId
            is CallState.Ended -> current.jobId
            CallState.Idle -> ""
        }

        try {
            rtcEngine?.leaveChannel()
        } catch (e: Exception) {
            Log.w(TAG, "Error leaving channel: ${e.message}")
        }

        _callState.value = CallState.Ended(jobId, duration, reason)

        val logId = currentCallLogId
        if (logId != null && jobId.isNotBlank()) {
            val endedAt = System.currentTimeMillis()
            scope.launch(Dispatchers.IO) {
                try {
                    supabaseClient?.logCallEnd(logId, duration)
                    repository?.updateCallLog(logId, endedAt, duration)
                } catch (e: Exception) {
                    Log.w(TAG, "Could not log call end: ${e.message}")
                }
            }
        }
        currentCallLogId = null
    }

    fun resetToIdle() {
        connectionTimeoutJob?.cancel()
        ringingTimeoutJob?.cancel()
        timerJob?.cancel()
        clearActiveRenewalContext()
        isIncomingSession = false
        remoteUserAccepted = false
        _callState.value = CallState.Idle
    }
}
