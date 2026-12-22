import Foundation
import AVFoundation

/// Full-duplex 16kHz PCM capture + 24kHz PCM playback audio engine for Gemini Live on iOS.
/// Configures AVAudioSession `.voiceChat` + `.defaultToSpeaker` for hardware acoustic echo cancellation
/// so barge-in interruptions work smoothly over loudspeaker playback.
final class GeminiLiveAudioEngine {
    static let inputSampleRate: Double = 16_000
    static let outputSampleRate: Double = 24_000

    private var engine: AVAudioEngine?
    private let playerNode = AVAudioPlayerNode()
    private var outputFormat: AVAudioFormat?
    private var targetInputFormat: AVAudioFormat?
    private var inputConverter: AVAudioConverter?
    private var interruptionObserver: NSObjectProtocol?

    private let audioQueue = DispatchQueue(label: "com.fyntryx.homease.gemini.audio", qos: .userInteractive)
    private var pendingBuffers = 0
    private var micPaused = false
    private var speakerMuted = false

    var onCapturedPcm16k: ((Data, CGFloat) -> Void)?
    var onOutputRmsChanged: ((CGFloat, Bool) -> Void)?
    var onAudioInterrupted: ((String) -> Void)?

    deinit {
        stopAll()
    }

    func requestMicrophonePermission() async -> Bool {
        if #available(iOS 17.0, *) {
            return await withCheckedContinuation { cont in
                AVAudioApplication.requestRecordPermission { granted in
                    cont.resume(returning: granted)
                }
            }
        } else {
            return await withCheckedContinuation { cont in
                AVAudioSession.sharedInstance().requestRecordPermission { granted in
                    cont.resume(returning: granted)
                }
            }
        }
    }

    func start() -> Bool {
        stopAll()
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(
                .playAndRecord,
                mode: .voiceChat,
                options: [.defaultToSpeaker, .allowBluetoothHFP, .mixWithOthers]
            )
            try session.setPreferredSampleRate(Self.outputSampleRate)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
        } catch {
            return false
        }

        interruptionObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.interruptionNotification,
            object: nil,
            queue: .main
        ) { [weak self] note in
            let typeVal = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
            if typeVal == AVAudioSession.InterruptionType.began.rawValue {
                self?.onAudioInterrupted?("Audio interrupted by another call or system event.")
            }
        }

        let audioEngine = AVAudioEngine()
        let inputNode = audioEngine.inputNode
        let hwInputFormat = inputNode.outputFormat(forBus: 0)
        guard hwInputFormat.sampleRate > 0, hwInputFormat.channelCount > 0 else {
            return false
        }

        guard let outFmt = AVAudioFormat(
            commonFormat: .pcmFormatFloat32,
            sampleRate: Self.outputSampleRate,
            channels: 1,
            interleaved: false
        ),
        let inTargetFmt = AVAudioFormat(
            commonFormat: .pcmFormatInt16,
            sampleRate: Self.inputSampleRate,
            channels: 1,
            interleaved: true
        ) else {
            return false
        }

        outputFormat = outFmt
        targetInputFormat = inTargetFmt
        inputConverter = AVAudioConverter(from: hwInputFormat, to: inTargetFmt)

        audioEngine.attach(playerNode)
        audioEngine.connect(playerNode, to: audioEngine.mainMixerNode, format: outFmt)

        // Enable voice processing when available cleanly (falls back automatically if unsupported)
        if hwInputFormat.channelCount >= 1 {
            try? inputNode.setVoiceProcessingEnabled(true)
        }

        inputNode.installTap(onBus: 0, bufferSize: 2048, format: hwInputFormat) { [weak self] buffer, _ in
            guard let self, let converter = self.inputConverter, let targetFmt = self.targetInputFormat else { return }
            let ratio = Self.inputSampleRate / hwInputFormat.sampleRate
            let outCapacity = AVAudioFrameCount(max(512, Int(Double(buffer.frameLength) * ratio) + 64))
            guard let converted = AVAudioPCMBuffer(pcmFormat: targetFmt, frameCapacity: outCapacity) else { return }

            var fed = false
            var convError: NSError?
            converter.convert(to: converted, error: &convError) { _, outStatus in
                if fed {
                    outStatus.pointee = .noDataNow
                    return nil
                }
                fed = true
                outStatus.pointee = .haveData
                return buffer
            }

            let frames = Int(converted.frameLength)
            guard convError == nil, frames > 0, let int16Ptr = converted.int16ChannelData?[0] else { return }

            let byteCount = frames * MemoryLayout<Int16>.size
            let pcmData = Data(bytes: int16Ptr, count: byteCount)
            let rms = Self.computeNormalizedInt16Rms(int16Ptr, count: frames)
            self.audioQueue.async {
                if !self.micPaused {
                    self.onCapturedPcm16k?(pcmData, rms)
                }
            }
        }

        do {
            audioEngine.prepare()
            try audioEngine.start()
            playerNode.play()
            engine = audioEngine
            return true
        } catch {
            stopAll()
            return false
        }
    }

    func setMicPaused(_ paused: Bool) {
        audioQueue.async { [weak self] in
            self?.micPaused = paused
        }
    }

    func setSpeakerMuted(_ muted: Bool) {
        audioQueue.async { [weak self] in
            self?.speakerMuted = muted
        }
        if muted {
            interruptPlayback()
        }
    }

    func enqueueOutputPcm24k(_ pcmData: Data) {
        guard !pcmData.isEmpty else { return }
        audioQueue.async { [weak self] in
            guard let self, !self.speakerMuted, let engine = self.engine, engine.isRunning, let outFmt = self.outputFormat else {
                return
            }
            let sampleCount = pcmData.count / MemoryLayout<Int16>.size
            guard sampleCount > 0,
                  let pcmBuffer = AVAudioPCMBuffer(pcmFormat: outFmt, frameCapacity: AVAudioFrameCount(sampleCount)),
                  let floatChannel = pcmBuffer.floatChannelData?[0] else { return }

            pcmBuffer.frameLength = AVAudioFrameCount(sampleCount)
            var rms: CGFloat = 0
            pcmData.withUnsafeBytes { rawBuf in
                if let int16Buf = rawBuf.bindMemory(to: Int16.self).baseAddress {
                    rms = Self.computeNormalizedInt16Rms(int16Buf, count: sampleCount)
                    let scale: Float = 1.0 / 32768.0
                    for i in 0..<sampleCount {
                        floatChannel[i] = Float(int16Buf[i]) * scale
                    }
                }
            }

            self.pendingBuffers += 1
            if !self.playerNode.isPlaying {
                self.playerNode.play()
            }
            DispatchQueue.main.async {
                self.onOutputRmsChanged?(rms, true)
            }
            self.playerNode.scheduleBuffer(pcmBuffer) { [weak self] in
                self?.audioQueue.async {
                    guard let self else { return }
                    self.pendingBuffers = max(0, self.pendingBuffers - 1)
                    if self.pendingBuffers == 0 {
                        DispatchQueue.main.async {
                            self.onOutputRmsChanged?(0, false)
                        }
                    }
                }
            }
        }
    }

    func interruptPlayback() {
        audioQueue.async { [weak self] in
            guard let self else { return }
            self.pendingBuffers = 0
            self.playerNode.stop()
            if self.engine?.isRunning == true {
                self.playerNode.play()
            }
            DispatchQueue.main.async {
                self.onOutputRmsChanged?(0, false)
            }
        }
    }

    func stopAll() {
        if let obs = interruptionObserver {
            NotificationCenter.default.removeObserver(obs)
            interruptionObserver = nil
        }
        if let engine {
            engine.inputNode.removeTap(onBus: 0)
            playerNode.stop()
            engine.stop()
        }
        engine = nil
        inputConverter = nil
        pendingBuffers = 0
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        DispatchQueue.main.async { [weak self] in
            self?.onOutputRmsChanged?(0, false)
        }
    }

    private static func computeNormalizedInt16Rms(_ samples: UnsafePointer<Int16>, count: Int) -> CGFloat {
        guard count > 0 else { return 0 }
        var sumSq: Double = 0
        for i in 0..<count {
            let v = Double(samples[i])
            sumSq += v * v
        }
        let rms = sqrt(sumSq / Double(count)) / 14_000.0
        return CGFloat(min(max(rms, 0), 1))
    }
}
