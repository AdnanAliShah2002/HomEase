import SwiftUI

// MARK: - HomEase Brand Kit Vector Geometry & Motion Spec
// Source of truth: HomEase-Brand-Kit (mark: 240x240 viewBox, wordmark: custom outlined geometric paths, 830ms draw-on spec)

enum HomEaseMarkVariant: Equatable {
    case standard
    case reversed
    case monochrome(Color = HomEaseColors.pine)
}

enum HomEaseBrandGeometry {
    static let markViewBoxSize: CGFloat = 240.0
    // Tight wordmark bounds computed from the 7 transformed glyph paths in homease-lockup.svg
    // x in [52.00, 268.00] -> width = 216.00; y in [209.23, 242.373] -> height = 33.143
    static let wordmarkOriginX: CGFloat = 52.0
    static let wordmarkOriginY: CGFloat = 209.23
    static let wordmarkWidth: CGFloat = 216.0
    static let wordmarkHeight: CGFloat = 33.143
    static let wordmarkAspectRatio: CGFloat = wordmarkWidth / wordmarkHeight

    // Exact filled mark paths (viewBox 0 0 240 240)
    static let roofPathString = "M24 119 V106 Q24 93 35 83 L105 24 Q120 11 135 24 L178 61 C177 85 156 104 121 105 C84 106 53 97 24 119 Z"
    static let baseDoorPathString = "M24 128 C52 107 82 114 118 114 C151 114 168 139 168 172 V214 H148 V170 C148 154 135 141 120 141 C105 141 92 154 92 170 V214 H51 Q24 214 24 187 Z"
    static let rightWingPathString = "M185 66 L205 83 Q216 93 216 106 V187 Q216 214 189 214 H175 V172 C175 140 155 118 132 111 C158 104 181 88 185 66 Z"

    // Exact draw-on trace paths (viewBox 0 0 240 240, stroke-width 5.5, round cap/join)
    static let outlineTracePathString = "M92 214 H51 Q24 214 24 187 V106 Q24 93 35 83 L105 24 Q120 11 135 24 L205 83 Q216 93 216 106 V187 Q216 214 189 214 H148 V170 C148 154 135 141 120 141 C105 141 92 154 92 170 Z"
    static let seamTopPathString = "M24 123 C53 103 83 110 121 109 C156 109 181 85 182 63"
    static let seamDoorPathString = "M121 109 C159 115 172 141 172 172 V214"

    static let roofUnitPath = SVGPathParser.parse(roofPathString)
    static let baseDoorUnitPath = SVGPathParser.parse(baseDoorPathString)
    static let rightWingUnitPath = SVGPathParser.parse(rightWingPathString)

    static let outlineTraceUnitPath = SVGPathParser.parse(outlineTracePathString)
    static let seamTopUnitPath = SVGPathParser.parse(seamTopPathString)
    static let seamDoorUnitPath = SVGPathParser.parse(seamDoorPathString)

    struct WordmarkGlyph {
        let tx: CGFloat
        let ty: CGFloat
        let sx: CGFloat
        let sy: CGFloat
        let d: String
    }

    static let wordmarkGlyphs: [WordmarkGlyph] = [
        WordmarkGlyph(tx: 49.1057, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M78 0 Q62 0 62 16 V686 Q62 702 78 702 H215 Q231 702 231 686 V428 H501 V686 Q501 702 517 702 H654 Q670 702 670 686 V16 Q670 0 654 0 H517 Q501 0 501 16 V283 H231 V16 Q231 0 215 0 Z"),
        WordmarkGlyph(tx: 82.4837, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M28 279Q28 365 66.0 430.5Q104 496 170.0 531.0Q236 566 318 566Q400 566 466.0 531.0Q532 496 570.0 430.5Q608 365 608 279Q608 193 569.5 127.5Q531 62 464.5 27.0Q398 -8 316 -8Q234 -8 168.5 27.0Q103 62 65.5 127.0Q28 192 28 279ZM434 279Q434 346 400.5 382.0Q367 418 318 418Q268 418 235.0 382.5Q202 347 202 279Q202 212 234.5 176.0Q267 140 316 140Q365 140 399.5 176.0Q434 212 434 279Z"),
        WordmarkGlyph(tx: 111.3802, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M1001 326V0H831V303Q831 357 802.5 386.5Q774 416 724 416Q674 416 645.5 386.5Q617 357 617 303V0H447V303Q447 357 418.5 386.5Q390 416 340 416Q290 416 261.5 386.5Q233 357 233 303V0H62V558H233V488Q259 523 301.0 543.5Q343 564 396 564Q459 564 508.5 537.0Q558 510 586 460Q615 506 665.0 535.0Q715 564 774 564Q878 564 939.5 501.0Q1001 438 1001 326Z"),
        WordmarkGlyph(tx: 160.4435, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M78 0 Q62 0 62 16 V686 Q62 702 78 702 H477 Q493 702 493 686 V579 Q493 563 477 563 H231 V419 H438 Q454 419 454 403 V310 Q454 294 438 294 H231 V139 H477 Q493 139 493 123 V16 Q493 0 477 0 Z"),
        WordmarkGlyph(tx: 184.4850, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M274 566Q333 566 377.5 542.0Q422 518 446 479V558H617V0H446V79Q421 40 376.5 16.0Q332 -8 273 -8Q205 -8 149.0 27.5Q93 63 60.5 128.5Q28 194 28 280Q28 366 60.5 431.0Q93 496 149.0 531.0Q205 566 274 566ZM324 417Q273 417 237.5 380.5Q202 344 202 280Q202 216 237.5 178.5Q273 141 324 141Q375 141 410.5 178.0Q446 215 446 279Q446 343 410.5 380.0Q375 417 324 417Z"),
        WordmarkGlyph(tx: 215.2488, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M32 183H201Q204 154 228.0 136.0Q252 118 287 118Q319 118 336.5 130.5Q354 143 354 163Q354 187 329.0 198.5Q304 210 248 224Q188 238 148.0 253.5Q108 269 79.0 302.5Q50 336 50 393Q50 441 76.5 480.5Q103 520 154.5 543.0Q206 566 277 566Q382 566 442.5 514.0Q503 462 512 376H354Q350 405 328.5 422.0Q307 439 272 439Q242 439 226.0 427.5Q210 416 210 396Q210 372 235.5 360.0Q261 348 315 336Q377 320 416.0 304.5Q455 289 484.5 254.5Q514 220 515 162Q515 113 487.5 74.5Q460 36 408.5 14.0Q357 -8 289 -8Q216 -8 159.0 17.0Q102 42 69.0 85.5Q36 129 32 183Z"),
        WordmarkGlyph(tx: 240.5507, ty: 242, sx: 0.0466825, sy: -0.0466825, d: "M585 238H198Q202 186 231.5 158.5Q261 131 304 131Q368 131 393 185H575Q561 130 524.5 86.0Q488 42 433.0 17.0Q378 -8 310 -8Q228 -8 164.0 27.0Q100 62 64.0 127.0Q28 192 28 279Q28 366 63.5 431.0Q99 496 163.0 531.0Q227 566 310 566Q391 566 454.0 532.0Q517 498 552.5 435.0Q588 372 588 288Q588 264 585 238ZM413 333Q413 377 383.0 403.0Q353 429 308 429Q265 429 235.5 404.0Q206 379 199 333Z")
    ]

    static let wordmarkUnitPath: Path = {
        var combined = Path()
        for glyph in wordmarkGlyphs {
            let raw = SVGPathParser.parse(glyph.d)
            let transform = CGAffineTransform(translationX: glyph.tx - wordmarkOriginX, y: glyph.ty - wordmarkOriginY)
                .scaledBy(x: glyph.sx, y: glyph.sy)
            combined.addPath(raw, transform: transform)
        }
        return combined
    }()
}

// MARK: - Deterministic SVG Path Parser

enum SVGPathParser {
    static func parse(_ d: String) -> Path {
        let tokens = tokenize(d)
        var path = Path()
        var index = 0
        var command: Character = "M"
        var current = CGPoint.zero
        var subpathStart = CGPoint.zero

        func nextFloat() -> CGFloat? {
            guard index < tokens.count, let val = Double(tokens[index]) else { return nil }
            index += 1
            return CGFloat(val)
        }

        while index < tokens.count {
            let token = tokens[index]
            if token.count == 1, let first = token.first, first.isLetter {
                command = first
                index += 1
                if command == "Z" || command == "z" {
                    path.closeSubpath()
                    current = subpathStart
                }
                continue
            }

            switch command {
            case "M":
                if let x = nextFloat(), let y = nextFloat() {
                    current = CGPoint(x: x, y: y)
                    subpathStart = current
                    path.move(to: current)
                    command = "L"
                }
            case "m":
                if let dx = nextFloat(), let dy = nextFloat() {
                    current = CGPoint(x: current.x + dx, y: current.y + dy)
                    subpathStart = current
                    path.move(to: current)
                    command = "l"
                }
            case "L":
                if let x = nextFloat(), let y = nextFloat() {
                    current = CGPoint(x: x, y: y)
                    path.addLine(to: current)
                }
            case "l":
                if let dx = nextFloat(), let dy = nextFloat() {
                    current = CGPoint(x: current.x + dx, y: current.y + dy)
                    path.addLine(to: current)
                }
            case "H":
                if let x = nextFloat() {
                    current = CGPoint(x: x, y: current.y)
                    path.addLine(to: current)
                }
            case "h":
                if let dx = nextFloat() {
                    current = CGPoint(x: current.x + dx, y: current.y)
                    path.addLine(to: current)
                }
            case "V":
                if let y = nextFloat() {
                    current = CGPoint(x: current.x, y: y)
                    path.addLine(to: current)
                }
            case "v":
                if let dy = nextFloat() {
                    current = CGPoint(x: current.x, y: current.y + dy)
                    path.addLine(to: current)
                }
            case "Q":
                if let cx = nextFloat(), let cy = nextFloat(), let x = nextFloat(), let y = nextFloat() {
                    current = CGPoint(x: x, y: y)
                    path.addQuadCurve(to: current, control: CGPoint(x: cx, y: cy))
                }
            case "q":
                if let dcx = nextFloat(), let dcy = nextFloat(), let dx = nextFloat(), let dy = nextFloat() {
                    let ctrl = CGPoint(x: current.x + dcx, y: current.y + dcy)
                    current = CGPoint(x: current.x + dx, y: current.y + dy)
                    path.addQuadCurve(to: current, control: ctrl)
                }
            case "C":
                if let c1x = nextFloat(), let c1y = nextFloat(),
                   let c2x = nextFloat(), let c2y = nextFloat(),
                   let x = nextFloat(), let y = nextFloat() {
                    current = CGPoint(x: x, y: y)
                    path.addCurve(to: current, control1: CGPoint(x: c1x, y: c1y), control2: CGPoint(x: c2x, y: c2y))
                }
            case "c":
                if let dc1x = nextFloat(), let dc1y = nextFloat(),
                   let dc2x = nextFloat(), let dc2y = nextFloat(),
                   let dx = nextFloat(), let dy = nextFloat() {
                    let c1 = CGPoint(x: current.x + dc1x, y: current.y + dc1y)
                    let c2 = CGPoint(x: current.x + dc2x, y: current.y + dc2y)
                    current = CGPoint(x: current.x + dx, y: current.y + dy)
                    path.addCurve(to: current, control1: c1, control2: c2)
                }
            default:
                index += 1
            }
        }
        return path
    }

    private static func tokenize(_ d: String) -> [String] {
        var result: [String] = []
        var buffer = ""

        func flush() {
            if !buffer.isEmpty {
                result.append(buffer)
                buffer = ""
            }
        }

        for ch in d {
            if ch.isLetter {
                flush()
                result.append(String(ch))
            } else if ch == "," || ch.isWhitespace {
                flush()
            } else if ch == "-" {
                flush()
                buffer.append(ch)
            } else {
                buffer.append(ch)
            }
        }
        flush()
        return result
    }
}

// MARK: - Scaled Shape Wrappers

private func scaledBrandPath(_ sourcePath: Path, sourceSize: CGSize, in rect: CGRect) -> Path {
    let sx = rect.width / sourceSize.width
    let sy = rect.height / sourceSize.height
    let scale = min(sx, sy)
    let offsetX = rect.minX + (rect.width - sourceSize.width * scale) / 2
    let offsetY = rect.minY + (rect.height - sourceSize.height * scale) / 2
    let t = CGAffineTransform(translationX: offsetX, y: offsetY).scaledBy(x: scale, y: scale)
    return sourcePath.applying(t)
}

private struct ScaledBrandPathShape: Shape {
    let sourcePath: Path
    let sourceSize: CGSize

    func path(in rect: CGRect) -> Path {
        scaledBrandPath(sourcePath, sourceSize: sourceSize, in: rect)
    }
}

private struct SeamHighlightSweepShape: Shape {
    let sourcePath: Path
    let sourceSize: CGSize
    var phase: CGFloat
    let segmentLength: CGFloat = 0.30

    var animatableData: CGFloat {
        get { phase }
        set { phase = newValue }
    }

    func path(in rect: CGRect) -> Path {
        let from = max(0, min(1, phase))
        let to = max(0, min(1, phase + segmentLength))
        guard to > from else { return Path() }
        return scaledBrandPath(sourcePath, sourceSize: sourceSize, in: rect).trimmedPath(from: from, to: to)
    }
}

// MARK: - Public Vector Views

struct HomEaseBrandMark: View {
    var size: CGFloat = 44
    var variant: HomEaseMarkVariant = .standard

    private var primaryColor: Color {
        switch variant {
        case .standard: return HomEaseColors.pine
        case .reversed: return HomEaseColors.paper
        case .monochrome(let color): return color
        }
    }

    private var accentColor: Color {
        switch variant {
        case .standard, .reversed: return HomEaseColors.peach
        case .monochrome(let color): return color
        }
    }

    private var markBox: CGSize {
        CGSize(width: HomEaseBrandGeometry.markViewBoxSize, height: HomEaseBrandGeometry.markViewBoxSize)
    }

    var body: some View {
        ZStack {
            ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.roofUnitPath, sourceSize: markBox)
                .fill(primaryColor)
            ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.baseDoorUnitPath, sourceSize: markBox)
                .fill(primaryColor)
            ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.rightWingUnitPath, sourceSize: markBox)
                .fill(accentColor)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

struct HomEaseWordmark: View {
    var height: CGFloat = 20
    var color: Color = HomEaseColors.pine

    var body: some View {
        let width = height * HomEaseBrandGeometry.wordmarkAspectRatio
        ScaledBrandPathShape(
            sourcePath: HomEaseBrandGeometry.wordmarkUnitPath,
            sourceSize: CGSize(
                width: HomEaseBrandGeometry.wordmarkWidth,
                height: HomEaseBrandGeometry.wordmarkHeight
            )
        )
        .fill(color)
        .frame(width: width, height: height)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("HomEase")
    }
}

/// 830ms draw-on brand lockup matching HomEase-Brand-Kit/HomEase-Motion-Preview.html.
/// - Plays draw-on once per mount; honors Accessibility Reduce Motion.
/// - If `isPendingAfterEntry` remains true past 830ms and Reduce Motion is off, holds the assembled mark and animates one quiet seam highlight sweep.
struct HomEaseLaunchLockup: View {
    var markSize: CGFloat = 132
    var isPendingAfterEntry: Bool = false
    var variant: HomEaseMarkVariant = .standard

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var hasStarted = false
    @State private var outlineTrim: CGFloat = 0
    @State private var seamTrim: CGFloat = 0
    @State private var traceOpacity: Double = 1
    @State private var fillOpacity: Double = 0
    @State private var wordOpacity: Double = 0
    @State private var wordOffsetY: CGFloat = 6
    @State private var seamSweepPhase: CGFloat = -0.35
    @State private var sweepActive = false

    private var primaryColor: Color {
        switch variant {
        case .standard: return HomEaseColors.pine
        case .reversed: return HomEaseColors.paper
        case .monochrome(let color): return color
        }
    }

    private var seamHighlightColor: Color {
        switch variant {
        case .standard: return HomEaseColors.paper.opacity(0.65)
        case .reversed: return HomEaseColors.peach.opacity(0.75)
        case .monochrome: return Color.white.opacity(0.55)
        }
    }

    private var markBox: CGSize {
        CGSize(width: HomEaseBrandGeometry.markViewBoxSize, height: HomEaseBrandGeometry.markViewBoxSize)
    }

    // Matches HTML .brand (142px icon / 192px SVG -> ~121px wordmark glyph width, gap scaled cleanly)
    private var wordmarkHeight: CGFloat {
        (markSize / 142.0) * 19.8
    }

    private var traceStrokeWidth: CGFloat {
        (5.5 / HomEaseBrandGeometry.markViewBoxSize) * markSize
    }

    var body: some View {
        VStack(spacing: max(8, markSize * 0.085)) {
            ZStack {
                HomEaseBrandMark(size: markSize, variant: variant)
                    .opacity(reduceMotion ? 1 : fillOpacity)

                // Draw-on trace layer (disappears cleanly as fill resolves)
                if !reduceMotion {
                    ZStack {
                        ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.outlineTraceUnitPath, sourceSize: markBox)
                            .trim(from: 0, to: outlineTrim)
                            .stroke(
                                primaryColor,
                                style: StrokeStyle(lineWidth: traceStrokeWidth, lineCap: .round, lineJoin: .round)
                            )

                        ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.seamTopUnitPath, sourceSize: markBox)
                            .trim(from: 0, to: seamTrim)
                            .stroke(
                                primaryColor,
                                style: StrokeStyle(lineWidth: traceStrokeWidth, lineCap: .round, lineJoin: .round)
                            )

                        ScaledBrandPathShape(sourcePath: HomEaseBrandGeometry.seamDoorUnitPath, sourceSize: markBox)
                            .trim(from: 0, to: seamTrim)
                            .stroke(
                                primaryColor,
                                style: StrokeStyle(lineWidth: traceStrokeWidth, lineCap: .round, lineJoin: .round)
                            )
                    }
                    .frame(width: markSize, height: markSize)
                    .opacity(traceOpacity)
                }

                // Quiet seam highlight sweep ONLY if genuine startup loading continues after 830ms
                if sweepActive && isPendingAfterEntry && !reduceMotion {
                    ZStack {
                        SeamHighlightSweepShape(
                            sourcePath: HomEaseBrandGeometry.seamTopUnitPath,
                            sourceSize: markBox,
                            phase: seamSweepPhase
                        )
                        .stroke(
                            seamHighlightColor,
                            style: StrokeStyle(lineWidth: max(1.6, traceStrokeWidth * 0.55), lineCap: .round)
                        )

                        SeamHighlightSweepShape(
                            sourcePath: HomEaseBrandGeometry.seamDoorUnitPath,
                            sourceSize: markBox,
                            phase: seamSweepPhase
                        )
                        .stroke(
                            seamHighlightColor,
                            style: StrokeStyle(lineWidth: max(1.6, traceStrokeWidth * 0.55), lineCap: .round)
                        )
                    }
                    .frame(width: markSize, height: markSize)
                    .transition(.opacity)
                }
            }
            .frame(width: markSize, height: markSize)

            HomEaseWordmark(height: wordmarkHeight, color: primaryColor)
                .opacity(reduceMotion ? 1 : wordOpacity)
                .offset(y: reduceMotion ? 0 : wordOffsetY)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("HomEase")
        .task {
            await runInitialBrandMotionIfNeeded()
        }
        .onChange(of: isPendingAfterEntry) { pending in
            if !pending {
                sweepActive = false
            }
        }
    }

    @MainActor
    private func runInitialBrandMotionIfNeeded() async {
        guard !hasStarted else { return }
        hasStarted = true

        if reduceMotion {
            outlineTrim = 1
            seamTrim = 1
            traceOpacity = 0
            fillOpacity = 1
            wordOpacity = 1
            wordOffsetY = 0
            sweepActive = false
            return
        }

        // Exact 830ms staged brand timeline:
        // 0–450ms: outer home silhouette trace
        withAnimation(.timingCurve(0.22, 0.68, 0.36, 1.0, duration: 0.45)) {
            outlineTrim = 1.0
        }
        // 160–480ms: interlocking seam paths trace simultaneously
        withAnimation(.easeOut(duration: 0.32).delay(0.16)) {
            seamTrim = 1.0
        }
        // 430–650ms: filled brand symbol resolves
        withAnimation(.easeOut(duration: 0.22).delay(0.43)) {
            fillOpacity = 1.0
        }
        // 470–640ms: trace fades cleanly as fill resolves
        withAnimation(.easeOut(duration: 0.17).delay(0.47)) {
            traceOpacity = 0.0
        }
        // 590–830ms: custom wordmark fades in with subtle 6pt rise
        withAnimation(.timingCurve(0.20, 0.70, 0.30, 1.0, duration: 0.24).delay(0.59)) {
            wordOpacity = 1.0
            wordOffsetY = 0
        }

        try? await Task.sleep(nanoseconds: 850_000_000)
        guard !Task.isCancelled, isPendingAfterEntry, !reduceMotion else { return }

        sweepActive = true
        seamSweepPhase = -0.35
        withAnimation(.easeInOut(duration: 1.5).repeatForever(autoreverses: false)) {
            seamSweepPhase = 1.05
        }
    }
}
