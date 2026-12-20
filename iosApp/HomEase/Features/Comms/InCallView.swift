import SwiftUI

struct InCallView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    @ObservedObject private var voice = AgoraVoiceManager.shared

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color(hex: 0x1C1C1E), Color(hex: 0x0A0A0C)],
                startPoint: .top,
                endPoint: .bottom
            )
            .ignoresSafeArea()

            VStack(spacing: 28) {
                HStack {
                    Button {
                        viewModel.isShowingInCallSheet = false
                    } label: {
                        Image(systemName: "chevron.down")
                            .font(.system(size: 18, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 42, height: 42)
                            .background(.white.opacity(0.15))
                            .clipShape(Circle())
                    }
                    Spacer()
                    Text("Agora RTC Voice")
                        .font(HomEaseFont.ui(12, weight: .bold))
                        .foregroundStyle(.white.opacity(0.8))
                        .padding(.horizontal, 12)
                        .padding(.vertical, 6)
                        .background(.white.opacity(0.12))
                        .clipShape(Capsule())
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)

                Spacer()

                ZStack {
                    Circle()
                        .fill(HomEaseColors.pine.opacity(0.35))
                        .frame(width: 132, height: 132)
                    InitialsAvatar(
                        name: targetName,
                        size: 96,
                        backgroundColor: HomEaseColors.pine,
                        foregroundColor: .white
                    )
                }

                VStack(spacing: 6) {
                    Text(targetName)
                        .font(HomEaseFont.display(26, weight: .extrabold))
                        .foregroundStyle(.white)
                    Text(targetRole)
                        .font(HomEaseFont.ui(14, weight: .medium))
                        .foregroundStyle(.white.opacity(0.7))
                    Text(statusSubtitle)
                        .font(HomEaseFont.ui(16, weight: .bold))
                        .foregroundStyle(HomEaseColors.peach)
                        .padding(.top, 4)
                }

                Spacer()

                if case .ended(_, _, _) = voice.callState, !targetPhone.isEmpty, let telURL = URL(string: "tel:\(targetPhone)") {
                    Link(destination: telURL) {
                        Label(Strings.copy(en: "Try Direct Cellular Call", ur: "موبائل کال کریں", viewModel.language), systemImage: "phone.arrow.up.right.fill")
                            .font(HomEaseFont.ui(14, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 12)
                            .background(.white.opacity(0.16))
                            .clipShape(Capsule())
                    }
                }

                HStack(spacing: 28) {
                    callControlButton(
                        icon: isMuted ? "mic.slash.fill" : "mic.fill",
                        label: isMuted ? "Unmute" : "Mute",
                        active: isMuted
                    ) {
                        voice.toggleMute()
                    }

                    Button {
                        viewModel.endActiveVoiceCall()
                        viewModel.isShowingInCallSheet = false
                    } label: {
                        Image(systemName: "phone.down.fill")
                            .font(.system(size: 24, weight: .bold))
                            .foregroundStyle(.white)
                            .frame(width: 68, height: 68)
                            .background(HomEaseColors.madderClay)
                            .clipShape(Circle())
                    }

                    callControlButton(
                        icon: isSpeaker ? "speaker.wave.3.fill" : "speaker.wave.1.fill",
                        label: isSpeaker ? "Speaker" : "Earpiece",
                        active: isSpeaker
                    ) {
                        voice.toggleSpeaker()
                    }
                }
                .padding(.bottom, 40)
            }
        }
        .onChange(of: voice.callState) { _, state in
            if case .ended(_, let dur, let reason) = state {
                let isNormalEnd = reason == "Call ended" || dur > 0
                Task {
                    try? await Task.sleep(nanoseconds: isNormalEnd ? 1_800_000_000 : 6_000_000_000)
                    if case .ended = AgoraVoiceManager.shared.callState {
                        AgoraVoiceManager.shared.resetToIdle()
                        viewModel.isShowingInCallSheet = false
                    }
                }
            }
        }
    }

    private var targetName: String {
        switch voice.callState {
        case .connecting(_, _, let n, _, _): return n
        case .connected(_, _, let n, _, _, _, _, _, _): return n
        case .ended: return voice.lastTargetName
        default: return "Participant"
        }
    }

    private var targetRole: String {
        switch voice.callState {
        case .connecting(_, _, _, let r, _): return r
        case .connected(_, _, _, let r, _, _, _, _, _): return r
        case .ended: return voice.lastTargetRole
        default: return "HomEase Call"
        }
    }

    private var targetPhone: String {
        switch voice.callState {
        case .connecting(_, _, _, _, let p): return p
        case .connected(_, _, _, _, let p, _, _, _, _): return p
        case .ended: return voice.lastTargetPhone
        default: return ""
        }
    }

    private var isMuted: Bool {
        if case .connected(_, _, _, _, _, _, let m, _, _) = voice.callState { return m }
        return false
    }

    private var isSpeaker: Bool {
        if case .connected(_, _, _, _, _, _, _, let s, _) = voice.callState { return s }
        return true
    }

    private var statusSubtitle: String {
        switch voice.callState {
        case .idle:
            return "Ready"
        case .connecting:
            return Strings.copy(en: "Connecting…", ur: "کال ملائی جا رہی ہے…", viewModel.language)
        case .connected(_, _, _, _, _, let secs, _, _, let remote):
            if !remote { return Strings.copy(en: "Ringing…", ur: "گھنٹی بج رہی ہے…", viewModel.language) }
            return String(format: "%02d:%02d", secs / 60, secs % 60)
        case .ended(_, _, let reason):
            return reason
        }
    }

    private func callControlButton(icon: String, label: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon)
                    .font(.system(size: 20, weight: .semibold))
                    .foregroundStyle(active ? HomEaseColors.ink : .white)
                    .frame(width: 56, height: 56)
                    .background(active ? .white : .white.opacity(0.16))
                    .clipShape(Circle())
                Text(label)
                    .font(HomEaseFont.ui(12, weight: .medium))
                    .foregroundStyle(.white.opacity(0.8))
            }
        }
    }
}

struct IncomingCallSheet: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let info: IncomingCallInfo

    var body: some View {
        VStack(spacing: 22) {
            InitialsAvatar(name: info.callerName, size: 76, backgroundColor: HomEaseColors.pine, foregroundColor: .white)

            VStack(spacing: 4) {
                Text(info.callerName)
                    .font(HomEaseFont.display(24, weight: .extrabold))
                    .foregroundStyle(HomEaseColors.ink)
                Text("\(info.callerRole) · Incoming Voice Call")
                    .font(HomEaseFont.ui(14, weight: .medium))
                    .foregroundStyle(HomEaseColors.quiet)
            }

            HStack(spacing: 16) {
                SecondaryPillButton(title: Strings.copy(en: "Decline", ur: "مسترد", viewModel.language), language: viewModel.language, tint: HomEaseColors.madderClay) {
                    viewModel.declineIncomingCall(info)
                }
                PrimaryCTAButton(title: Strings.copy(en: "Answer", ur: "جواب دیں", viewModel.language), language: viewModel.language, backgroundColor: HomEaseColors.mossJade) {
                    viewModel.acceptIncomingCall(info)
                }
            }
        }
        .padding(24)
        .background(HomEaseColors.paper)
        .presentationDetents([.height(280)])
    }
}
