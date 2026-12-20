import Foundation
import AVFoundation
import AgoraRtcKit

enum CallState: Equatable {
    case idle
    case connecting(
        jobId: String,
        channelName: String,
        targetName: String,
        targetRole: String,
        targetPhone: String
    )
    case connected(
        jobId: String,
        channelName: String,
        targetName: String,
        targetRole: String,
        targetPhone: String,
        durationSeconds: Int,
        isMuted: Bool,
        isSpeaker: Bool,
        remoteUserConnected: Bool
    )
    case ended(
        jobId: String,
        durationSeconds: Int,
        reason: String
    )
}

@MainActor
final class AgoraVoiceManager: NSObject, ObservableObject {
    static let shared = AgoraVoiceManager()

    @Published private(set) var callState: CallState = .idle

    private var agoraKit: AgoraRtcEngineKit?
    private var configuredAppID: String?
    private var timerTask: Task<Void, Never>?
    private var connectionTimeoutTask: Task<Void, Never>?
    private var ringingTimeoutTask: Task<Void, Never>?

    private var activeJobId: String = ""
    private var activeChannelName: String = ""
    private var currentCallLogId: String?
    private var callStartDate: Date?
    private var isIncomingSession = false
    private var remoteUserAccepted = false

    @Published private(set) var lastTargetName: String = "Participant"
    @Published private(set) var lastTargetRole: String = "HomEase Call"
    @Published private(set) var lastTargetPhone: String = ""

    private override init() {
        super.init()
    }

    nonisolated static func expectedChannelName(jobId: String) -> String {
        let clean = jobId.trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased()
            .replacingOccurrences(of: "-", with: "")
            .prefix(16)
        return "job_\(clean)"
    }

    func requestMicrophonePermission() async -> Bool {
        await withCheckedContinuation { continuation in
            AVAudioApplication.requestRecordPermission { granted in
                continuation.resume(returning: granted)
            }
        }
    }

    func startCall(
        jobId: String,
        targetName: String,
        targetRole: String,
        targetPhone: String,
        callerId: String,
        isIncoming: Bool = false
    ) {
        let channelName = Self.expectedChannelName(jobId: jobId)
        activeJobId = jobId
        activeChannelName = channelName
        isIncomingSession = isIncoming
        remoteUserAccepted = false
        callStartDate = Date()
        lastTargetName = targetName
        lastTargetRole = targetRole
        lastTargetPhone = targetPhone

        callState = .connecting(
            jobId: jobId,
            channelName: channelName,
            targetName: targetName,
            targetRole: targetRole,
            targetPhone: targetPhone
        )

        Task {
            let granted = await requestMicrophonePermission()
            guard granted else {
                handleConnectionFailed("Microphone permission is required for in-app voice calls. You can also use Cellular Call.")
                return
            }

            let tokenResult = await HomEaseSupabaseClient.shared.fetchAgoraToken(channelName: channelName, jobId: jobId)
            switch tokenResult {
            case .failure(let error):
                handleConnectionFailed(error.localizedDescription)
            case .success(let tokenResp):
                configureAudioSession()
                let appID = tokenResp.appId.isEmpty ? HomEaseConfig.agoraAppID : tokenResp.appId
                ensureEngine(appID: appID)

                guard let kit = agoraKit else {
                    handleConnectionFailed("Voice engine unavailable on this device.")
                    return
                }

                kit.setEnableSpeakerphone(true)
                let options = AgoraRtcChannelMediaOptions()
                options.channelProfile = .communication
                options.clientRoleType = .broadcaster
                options.autoSubscribeAudio = true
                options.publishMicrophoneTrack = true

                let status = kit.joinChannel(
                    byToken: tokenResp.token,
                    channelId: tokenResp.channelName,
                    uid: UInt(max(0, tokenResp.uid)),
                    mediaOptions: options
                )
                if status != 0 {
                    handleConnectionFailed("Unable to join voice channel (code \(status)).")
                    return
                }

                startConnectionTimeout()
                currentCallLogId = await HomEaseSupabaseClient.shared.logCallStart(jobId: jobId, callerId: callerId)
            }
        }
    }

    func markRemoteAccepted() {
        remoteUserAccepted = true
        ringingTimeoutTask?.cancel()
        if case .connected(let j, let c, let n, let r, let p, _, let m, let s, false) = callState {
            callState = .connected(
                jobId: j,
                channelName: c,
                targetName: n,
                targetRole: r,
                targetPhone: p,
                durationSeconds: 0,
                isMuted: m,
                isSpeaker: s,
                remoteUserConnected: true
            )
            startDurationTimer()
        }
    }

    func toggleMute() {
        guard case .connected(let j, let c, let n, let r, let p, let d, let muted, let speaker, let remote) = callState else { return }
        let next = !muted
        agoraKit?.muteLocalAudioStream(next)
        callState = .connected(
            jobId: j,
            channelName: c,
            targetName: n,
            targetRole: r,
            targetPhone: p,
            durationSeconds: d,
            isMuted: next,
            isSpeaker: speaker,
            remoteUserConnected: remote
        )
    }

    func toggleSpeaker() {
        guard case .connected(let j, let c, let n, let r, let p, let d, let muted, let speaker, let remote) = callState else { return }
        let next = !speaker
        agoraKit?.setEnableSpeakerphone(next)
        callState = .connected(
            jobId: j,
            channelName: c,
            targetName: n,
            targetRole: r,
            targetPhone: p,
            durationSeconds: d,
            isMuted: muted,
            isSpeaker: next,
            remoteUserConnected: remote
        )
    }

    func endCall(reason: String = "Call ended") {
        timerTask?.cancel()
        connectionTimeoutTask?.cancel()
        ringingTimeoutTask?.cancel()

        let duration: Int
        switch callState {
        case .connected(_, _, _, _, _, let secs, _, _, _):
            duration = secs
        default:
            duration = 0
        }

        let jobId = activeJobId
        let logId = currentCallLogId
        currentCallLogId = nil

        agoraKit?.leaveChannel(nil)
        callState = .ended(jobId: jobId, durationSeconds: duration, reason: reason)

        if let logId {
            Task {
                await HomEaseSupabaseClient.shared.logCallEnd(callId: logId, durationSeconds: duration)
            }
        }
    }

    func resetToIdle() {
        timerTask?.cancel()
        connectionTimeoutTask?.cancel()
        ringingTimeoutTask?.cancel()
        callState = .idle
    }

    private func ensureEngine(appID: String) {
        if agoraKit != nil && configuredAppID == appID { return }
        if agoraKit != nil {
            AgoraRtcEngineKit.destroy()
            agoraKit = nil
        }
        let config = AgoraRtcEngineConfig()
        config.appId = appID
        config.channelProfile = .communication
        let kit = AgoraRtcEngineKit.sharedEngine(with: config, delegate: self)
        kit.enableAudio()
        agoraKit = kit
        configuredAppID = appID
    }

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playAndRecord, mode: .voiceChat, options: [.allowBluetoothHFP, .defaultToSpeaker])
        try? session.setActive(true)
    }

    private func handleConnectionFailed(_ message: String) {
        endCall(reason: message)
    }

    private func startConnectionTimeout() {
        connectionTimeoutTask?.cancel()
        connectionTimeoutTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 20_000_000_000)
            guard let self, case .connecting = self.callState else { return }
            self.endCall(reason: "Voice call timed out before connecting.")
        }
    }

    private func startRingingTimeout() {
        ringingTimeoutTask?.cancel()
        ringingTimeoutTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: 45_000_000_000)
            guard let self, case .connected(_, _, _, _, _, _, _, _, false) = self.callState else { return }
            self.endCall(reason: "No answer")
        }
    }

    private func startDurationTimer() {
        timerTask?.cancel()
        timerTask = Task { [weak self] in
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                guard let self else { break }
                if case .connected(let j, let c, let n, let r, let p, let d, let m, let s, let remote) = self.callState, remote {
                    self.callState = .connected(
                        jobId: j,
                        channelName: c,
                        targetName: n,
                        targetRole: r,
                        targetPhone: p,
                        durationSeconds: d + 1,
                        isMuted: m,
                        isSpeaker: s,
                        remoteUserConnected: true
                    )
                }
            }
        }
    }
}

extension AgoraVoiceManager: AgoraRtcEngineDelegate {
    nonisolated func rtcEngine(_ engine: AgoraRtcEngineKit, didJoinChannel channel: String, withUid uid: UInt, elapsed: Int) {
        Task { @MainActor in
            self.connectionTimeoutTask?.cancel()
            if case .connecting(let j, let c, let n, let r, let p) = self.callState {
                let connectedNow = self.isIncomingSession || self.remoteUserAccepted
                self.callState = .connected(
                    jobId: j,
                    channelName: c,
                    targetName: n,
                    targetRole: r,
                    targetPhone: p,
                    durationSeconds: 0,
                    isMuted: false,
                    isSpeaker: true,
                    remoteUserConnected: connectedNow
                )
                if connectedNow {
                    self.startDurationTimer()
                } else {
                    self.startRingingTimeout()
                }
            }
        }
    }

    nonisolated func rtcEngine(_ engine: AgoraRtcEngineKit, didJoinedOfUid uid: UInt, elapsed: Int) {
        Task { @MainActor in
            self.remoteUserAccepted = true
            self.connectionTimeoutTask?.cancel()
            self.ringingTimeoutTask?.cancel()
            if case .connected(let j, let c, let n, let r, let p, _, let m, let s, false) = self.callState {
                self.callState = .connected(
                    jobId: j,
                    channelName: c,
                    targetName: n,
                    targetRole: r,
                    targetPhone: p,
                    durationSeconds: 0,
                    isMuted: m,
                    isSpeaker: s,
                    remoteUserConnected: true
                )
                self.startDurationTimer()
            }
        }
    }

    nonisolated func rtcEngine(_ engine: AgoraRtcEngineKit, didOfflineOfUid uid: UInt, reason: AgoraUserOfflineReason) {
        Task { @MainActor in
            if case .connected(let j, let c, let n, let r, let p, let d, let m, let s, true) = self.callState {
                self.callState = .connected(
                    jobId: j,
                    channelName: c,
                    targetName: n,
                    targetRole: r,
                    targetPhone: p,
                    durationSeconds: d,
                    isMuted: m,
                    isSpeaker: s,
                    remoteUserConnected: false
                )
            }
        }
    }

    nonisolated func rtcEngine(_ engine: AgoraRtcEngineKit, tokenPrivilegeWillExpire token: String) {
        Task { @MainActor in
            guard !self.activeJobId.isEmpty, !self.activeChannelName.isEmpty else { return }
            let result = await HomEaseSupabaseClient.shared.fetchAgoraToken(channelName: self.activeChannelName, jobId: self.activeJobId)
            if case .success(let fresh) = result {
                engine.renewToken(fresh.token)
            } else {
                self.endCall(reason: "Voice session expired. Please call again.")
            }
        }
    }

    nonisolated func rtcEngine(_ engine: AgoraRtcEngineKit, didOccurError errorCode: AgoraErrorCode) {
        Task { @MainActor in
            if errorCode == .invalidToken || errorCode == .tokenExpired || errorCode == .joinChannelRejected {
                self.endCall(reason: "Voice call authentication error (\(errorCode.rawValue)). Please retry or use Cellular Call.")
            }
        }
    }
}
