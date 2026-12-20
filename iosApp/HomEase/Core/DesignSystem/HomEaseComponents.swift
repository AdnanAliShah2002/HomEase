import SwiftUI

// MARK: - Brand Logo & Vector Service Emblems

struct HomeaseLogoMark: View {
    var size: CGFloat = 44
    var primaryColor: Color = HomEaseColors.pine
    var accentColor: Color = HomEaseColors.peach

    var body: some View {
        Canvas { context, canvasSize in
            let w = canvasSize.width
            let h = canvasSize.height
            let strokeWidth = max(2.0, w * 0.085)

            var house = Path()
            house.move(to: CGPoint(x: w * 0.50, y: h * 0.14))
            house.addLine(to: CGPoint(x: w * 0.86, y: h * 0.43))
            house.addLine(to: CGPoint(x: w * 0.86, y: h * 0.84))
            house.addLine(to: CGPoint(x: w * 0.14, y: h * 0.84))
            house.addLine(to: CGPoint(x: w * 0.14, y: h * 0.43))
            house.closeSubpath()
            context.stroke(
                house,
                with: .color(primaryColor),
                style: StrokeStyle(lineWidth: strokeWidth, lineCap: .round, lineJoin: .round)
            )

            var door = Path()
            door.move(to: CGPoint(x: w * 0.39, y: h * 0.84))
            door.addLine(to: CGPoint(x: w * 0.39, y: h * 0.55))
            door.addLine(to: CGPoint(x: w * 0.61, y: h * 0.55))
            door.addLine(to: CGPoint(x: w * 0.61, y: h * 0.84))
            context.stroke(
                door,
                with: .color(primaryColor),
                style: StrokeStyle(lineWidth: strokeWidth, lineCap: .round, lineJoin: .round)
            )

            let r = w * 0.055
            let dotRect = CGRect(x: w * 0.50 - r, y: h * 0.34 - r, width: r * 2, height: r * 2)
            context.fill(Path(ellipseIn: dotRect), with: .color(accentColor))
        }
        .frame(width: size, height: size)
    }
}

struct HomeaseHeaderLogo: View {
    var language: AppLanguage = .english
    var markSize: CGFloat = 26

    var body: some View {
        HStack(spacing: 8) {
            HomeaseLogoMark(size: markSize)
            Text("HomEase")
                .font(HomEaseFont.display(18, weight: .extrabold, language: .english))
                .foregroundStyle(HomEaseColors.ink)
        }
    }
}

/// Exact SwiftUI vector port of the 4 Android Concierge service emblems (`40x40` viewBox)
struct CategoryVectorEmblem: View {
    let categoryId: String
    var size: CGFloat = 32
    var primaryStroke: Color = Color(hex: 0x173C31)
    var accentStroke: Color = Color(hex: 0xBE5229)

    var body: some View {
        let norm = ServiceCatalog.normalizeCategoryId(categoryId)
        Canvas { context, canvasSize in
            let sx = canvasSize.width / 40.0
            let sy = canvasSize.height / 40.0
            let scale = min(sx, sy)

            func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint {
                CGPoint(x: x * scale, y: y * scale)
            }

            let baseStyle = StrokeStyle(lineWidth: 2.0 * scale, lineCap: .round, lineJoin: .round)
            let accentStyle = StrokeStyle(lineWidth: 2.3 * scale, lineCap: .round, lineJoin: .round)

            switch norm {
            case "ac_repair":
                var unit = Path()
                unit.addRoundedRect(in: CGRect(x: 3 * scale, y: 6 * scale, width: 34 * scale, height: 18 * scale), cornerSize: CGSize(width: 4 * scale, height: 4 * scale))
                unit.move(to: pt(8, 24)); unit.addLine(to: pt(8, 19)); unit.addLine(to: pt(32, 19)); unit.addLine(to: pt(32, 24))
                unit.move(to: pt(29, 11)); unit.addLine(to: pt(32, 11))
                context.stroke(unit, with: .color(primaryStroke), style: baseStyle)

                var airflow = Path()
                airflow.move(to: pt(12, 28)); airflow.addQuadCurve(to: pt(8, 34), control: pt(12, 33))
                airflow.move(to: pt(20, 28)); airflow.addLine(to: pt(20, 36))
                airflow.move(to: pt(28, 28)); airflow.addQuadCurve(to: pt(32, 34), control: pt(28, 33))
                context.stroke(airflow, with: .color(accentStroke), style: accentStyle)

            case "electrical":
                var frame = Path()
                frame.move(to: pt(16, 5))
                frame.addLine(to: pt(10, 5))
                frame.addQuadCurve(to: pt(5, 10), control: pt(5, 5))
                frame.addLine(to: pt(5, 30))
                frame.addQuadCurve(to: pt(10, 35), control: pt(5, 35))
                frame.addLine(to: pt(30, 35))
                frame.addQuadCurve(to: pt(35, 30), control: pt(35, 35))
                frame.addLine(to: pt(35, 10))
                frame.addQuadCurve(to: pt(30, 5), control: pt(35, 5))
                frame.addLine(to: pt(26, 5))
                context.stroke(frame, with: .color(primaryStroke), style: baseStyle)

                var bolt = Path()
                bolt.move(to: pt(23, 5))
                bolt.addLine(to: pt(12, 22))
                bolt.addLine(to: pt(19, 22))
                bolt.addLine(to: pt(17, 33))
                bolt.addLine(to: pt(29, 16))
                bolt.addLine(to: pt(22, 16))
                bolt.closeSubpath()
                context.stroke(bolt, with: .color(accentStroke), style: accentStyle)

            case "appliance_repair":
                var bodyPath = Path()
                bodyPath.addRoundedRect(in: CGRect(x: 6 * scale, y: 4 * scale, width: 28 * scale, height: 32 * scale), cornerSize: CGSize(width: 4 * scale, height: 4 * scale))
                bodyPath.move(to: pt(6, 13)); bodyPath.addLine(to: pt(34, 13))
                bodyPath.move(to: pt(11, 9)); bodyPath.addLine(to: pt(16, 9))
                bodyPath.move(to: pt(27, 9)); bodyPath.addLine(to: pt(28, 9))
                bodyPath.addEllipse(in: CGRect(x: 12 * scale, y: 16 * scale, width: 16 * scale, height: 16 * scale))
                context.stroke(bodyPath, with: .color(primaryStroke), style: baseStyle)

                var wave = Path()
                wave.move(to: pt(15, 24))
                wave.addQuadCurve(to: pt(20, 24), control: pt(17, 21))
                wave.addQuadCurve(to: pt(25, 24), control: pt(23, 27))
                context.stroke(wave, with: .color(accentStroke), style: accentStyle)

            default: // plumbing
                var pipe = Path()
                pipe.addRect(CGRect(x: 4 * scale, y: 15 * scale, width: 7 * scale, height: 14 * scale))
                pipe.move(to: pt(11, 18)); pipe.addLine(to: pt(19, 18)); pipe.addLine(to: pt(19, 13))
                pipe.addLine(to: pt(25, 13)); pipe.addLine(to: pt(25, 18)); pipe.addLine(to: pt(29, 18))
                pipe.addQuadCurve(to: pt(36, 25), control: pt(36, 18))
                pipe.addLine(to: pt(36, 27)); pipe.addLine(to: pt(29, 27)); pipe.addLine(to: pt(29, 25)); pipe.addLine(to: pt(11, 25))
                pipe.move(to: pt(15, 9)); pipe.addLine(to: pt(29, 9))
                pipe.move(to: pt(22, 9)); pipe.addLine(to: pt(22, 13))
                context.stroke(pipe, with: .color(primaryStroke), style: baseStyle)

                var drop = Path()
                drop.move(to: pt(32, 30))
                drop.addQuadCurve(to: pt(32, 37), control: pt(27, 35))
                drop.addQuadCurve(to: pt(32, 30), control: pt(37, 35))
                context.stroke(drop, with: .color(accentStroke), style: accentStyle)
            }
        }
        .frame(width: size, height: size)
    }
}

// MARK: - Core Concierge UI Controls

struct PrimaryCTAButton: View {
    let title: String
    var language: AppLanguage = .english
    var isLoading: Bool = false
    var isDisabled: Bool = false
    var backgroundColor: Color = HomEaseColors.pine
    let action: () -> Void

    var body: some View {
        Button {
            UIImpactFeedbackGenerator(style: .light).impactOccurred()
            action()
        } label: {
            HStack(spacing: 8) {
                if isLoading {
                    ProgressView()
                        .tint(.white)
                        .scaleEffect(0.85)
                }
                Text(title)
                    .font(HomEaseFont.ui(15, weight: .bold, language: language))
                    .foregroundStyle(.white)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 52)
            .background(isDisabled ? HomEaseColors.pine.opacity(0.42) : backgroundColor)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .disabled(isDisabled || isLoading)
    }
}

struct SecondaryPillButton: View {
    let title: String
    var language: AppLanguage = .english
    var tint: Color = HomEaseColors.pine
    var background: Color = HomEaseColors.card
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(HomEaseFont.ui(14, weight: .semibold, language: language))
                .foregroundStyle(tint)
                .frame(maxWidth: .infinity)
                .frame(height: 46)
                .background(background)
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .stroke(HomEaseColors.hairline, lineWidth: 1)
                )
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
        }
    }
}

struct InitialsAvatar: View {
    let name: String
    var size: CGFloat = 44
    var backgroundColor: Color = HomEaseColors.pineSoft
    var foregroundColor: Color = HomEaseColors.pine

    private var initials: String {
        let parts = name.split(separator: " ").filter { !$0.isEmpty }
        if parts.isEmpty { return "HE" }
        return parts.prefix(2).compactMap { $0.first.map(String.init) }.joined().uppercased()
    }

    var body: some View {
        Text(initials)
            .font(HomEaseFont.ui(size * 0.36, weight: .bold))
            .foregroundStyle(foregroundColor)
            .frame(width: size, height: size)
            .background(backgroundColor)
            .clipShape(Circle())
    }
}

struct ConciergeCard<Content: View>: View {
    var background: Color = HomEaseColors.card
    var borderColor: Color = HomEaseColors.hairline
    @ViewBuilder let content: () -> Content

    var body: some View {
        content()
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(background)
            .overlay(
                RoundedRectangle(cornerRadius: 18, style: .continuous)
                    .stroke(borderColor, lineWidth: 1)
            )
            .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
    }
}

struct BookingModelBadge: View {
    let bookingType: BookingType
    let language: AppLanguage

    var body: some View {
        let (bg, fg): (Color, Color) = switch bookingType {
        case .instant: (HomEaseColors.mossJadeContainer, HomEaseColors.mossJade)
        case .diagnostic: (HomEaseColors.peachSoft, HomEaseColors.peachText)
        case .customQuote: (HomEaseColors.tint, HomEaseColors.ink)
        }

        Text(bookingType.title(language: language))
            .font(HomEaseFont.ui(11.5, weight: .bold, language: language))
            .foregroundStyle(fg)
            .padding(.horizontal, 10)
            .padding(.vertical, 5)
            .background(bg)
            .clipShape(Capsule())
    }
}

struct ConciergeHorizontalProgress: View {
    let currentStep: Int
    let totalSteps: Int
    var activeColor: Color = HomEaseColors.peach
    var trackColor: Color = HomEaseColors.hairline

    var body: some View {
        HStack(spacing: 6) {
            ForEach(0..<max(1, totalSteps), id: \.self) { index in
                Capsule()
                    .fill(index <= currentStep ? activeColor : trackColor)
                    .frame(height: 4)
            }
        }
    }
}

struct ServiceLifecycleTimeline: View {
    let status: RequestStatus
    let bookingType: BookingType
    let quotedRepairPriceRs: Int?
    let quoteApprovedAt: Date?
    let language: AppLanguage

    private var steps: [(RequestStatus, String)] {
        [
            (.searching, Strings.get("stage_requested", language)),
            (.accepted, Strings.get("stage_assigned", language)),
            (.onTheWay, Strings.get("stage_on_the_way", language)),
            (.arrived, Strings.get("stage_arrived", language)),
            (.inProgress, Strings.get("stage_in_progress", language)),
            (.awaitingCustomerConfirmation, Strings.get("stage_awaiting_confirm", language)),
            (.completed, Strings.get("stage_completed", language))
        ]
    }

    private var activeIndex: Int {
        switch status {
        case .searching: return 0
        case .accepted: return 1
        case .onTheWay: return 2
        case .arrived: return 3
        case .inProgress: return 4
        case .awaitingCustomerConfirmation: return 5
        case .completed: return 6
        case .cancelled: return 0
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ConciergeHorizontalProgress(
                currentStep: activeIndex,
                totalSteps: steps.count,
                activeColor: status == .cancelled ? HomEaseColors.madderClay : HomEaseColors.pine,
                trackColor: HomEaseColors.hairline
            )

            HStack {
                Text(status == .cancelled ? Strings.copy(en: "Cancelled", ur: "منسوخ", language) : steps[activeIndex].1)
                    .font(HomEaseFont.ui(13, weight: .bold, language: language))
                    .foregroundStyle(status == .cancelled ? HomEaseColors.madderClay : HomEaseColors.pine)
                Spacer()
                if bookingType == .diagnostic, let quoted = quotedRepairPriceRs, quoted > 0, quoteApprovedAt == nil {
                    Text(Strings.copy(en: "Quote awaiting approval", ur: "منظوری درکار", language))
                        .font(HomEaseFont.ui(11.5, weight: .bold, language: language))
                        .foregroundStyle(HomEaseColors.peachText)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 3)
                        .background(HomEaseColors.peachSoft)
                        .clipShape(Capsule())
                }
            }
        }
    }
}

struct EmptyStateCard: View {
    let systemImage: String
    let title: String
    let subtitle: String
    let language: AppLanguage

    var body: some View {
        ConciergeCard(background: HomEaseColors.card) {
            VStack(alignment: .leading, spacing: 8) {
                Image(systemName: systemImage)
                    .font(.system(size: 26, weight: .medium))
                    .foregroundStyle(HomEaseColors.pine)
                Text(title)
                    .font(HomEaseFont.ui(16, weight: .bold, language: language))
                    .foregroundStyle(HomEaseColors.ink)
                Text(subtitle)
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: language))
                    .foregroundStyle(HomEaseColors.quiet)
            }
        }
    }
}

struct OfflineStatusBanner: View {
    let language: AppLanguage

    var body: some View {
        HStack(spacing: 8) {
            Image(systemName: "wifi.slash")
                .font(.system(size: 13, weight: .semibold))
            Text(Strings.copy(
                en: "Offline or unreachable — showing your latest saved records.",
                ur: "انٹرنیٹ دستیاب نہیں — محفوظ شدہ ریکارڈ دکھایا جا رہا ہے۔",
                language
            ))
            .font(HomEaseFont.ui(12.5, weight: .semibold, language: language))
        }
        .foregroundStyle(HomEaseColors.cedarAmber)
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(HomEaseColors.cedarAmberContainer)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

struct GuestNoticeBanner: View {
    let language: AppLanguage
    let onSignIn: () -> Void

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 3) {
                Text(Strings.get("guest_banner_title", language))
                    .font(HomEaseFont.ui(13.5, weight: .bold, language: language))
                    .foregroundStyle(HomEaseColors.ink)
                Text(Strings.get("guest_banner_desc", language))
                    .font(HomEaseFont.ui(12, weight: .medium, language: language))
                    .foregroundStyle(HomEaseColors.quiet)
            }
            Spacer()
            Button(Strings.get("sign_in_cta", language), action: onSignIn)
                .font(HomEaseFont.ui(13, weight: .bold, language: language))
                .foregroundStyle(.white)
                .padding(.horizontal, 14)
                .padding(.vertical, 8)
                .background(HomEaseColors.pine)
                .clipShape(Capsule())
        }
        .padding(14)
        .background(HomEaseColors.tint)
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(HomEaseColors.hairline, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
    }
}
