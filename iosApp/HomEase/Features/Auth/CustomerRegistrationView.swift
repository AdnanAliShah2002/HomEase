import SwiftUI

struct CustomerRegistrationView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var fullName: String = ""
    @State private var cityArea: String = "Lahore - Gulberg"
    @State private var homeAddress: String = ""
    @State private var notifPref: String = "whatsapp"
    @State private var isSaving: Bool = false
    @State private var errorMsg: String?

    private let areaPresets = [
        "Lahore - Gulberg",
        "Lahore - DHA",
        "Lahore - Model Town",
        "Islamabad - F-6 / F-7",
        "Islamabad - G-11 / G-13",
        "Rawalpindi - Bahria Town",
        "Karachi - Clifton / DHA"
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                HomeaseHeaderLogo(language: viewModel.language)

                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("customer_reg_title", viewModel.language))
                        .font(HomEaseFont.display(24, weight: .extrabold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Text(viewModel.currentPhoneNumber)
                        .font(HomEaseFont.ui(13.5, weight: .semibold))
                        .foregroundStyle(HomEaseColors.quiet)
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("full_name", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    TextField("e.g. Ayesha Khan", text: $fullName)
                        .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                        .padding(14)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("city_area", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    Menu {
                        ForEach(areaPresets, id: \.self) { area in
                            Button(area) { cityArea = area }
                        }
                    } label: {
                        HStack {
                            Text(cityArea)
                                .font(HomEaseFont.ui(15, weight: .medium))
                                .foregroundStyle(HomEaseColors.ink)
                            Spacer()
                            Image(systemName: "chevron.down")
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                        .padding(14)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }

                VStack(alignment: .leading, spacing: 6) {
                    Text(Strings.get("home_address", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    TextField(Strings.get("home_address_hint", viewModel.language), text: $homeAddress)
                        .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                        .padding(14)
                        .background(HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                }

                VStack(alignment: .leading, spacing: 8) {
                    Text(Strings.get("notif_preference", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.ink)
                    HStack(spacing: 8) {
                        prefChip("whatsapp", Strings.get("notif_whatsapp", viewModel.language))
                        prefChip("sms", Strings.get("notif_sms", viewModel.language))
                        prefChip("both", Strings.get("both", viewModel.language))
                    }
                }

                if let errorMsg {
                    Text(errorMsg)
                        .font(HomEaseFont.ui(13, weight: .semibold))
                        .foregroundStyle(HomEaseColors.madderClay)
                }

                PrimaryCTAButton(
                    title: Strings.get("finish_setup", viewModel.language),
                    language: viewModel.language,
                    isLoading: isSaving,
                    isDisabled: fullName.trimmingCharacters(in: .whitespacesAndNewlines).count < 2
                ) {
                    isSaving = true
                    errorMsg = nil
                    Task {
                        let res = await viewModel.completeCustomerRegistration(
                            name: fullName,
                            cityArea: cityArea,
                            homeAddress: homeAddress,
                            notificationPreference: notifPref
                        )
                        isSaving = false
                        if case .failure(let err) = res {
                            errorMsg = err.localizedDescription
                        }
                    }
                }
                .padding(.top, 8)
            }
            .padding(24)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
    }

    private func prefChip(_ value: String, _ title: String) -> some View {
        let selected = notifPref == value
        return Button {
            notifPref = value
        } label: {
            Text(title)
                .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                .foregroundStyle(selected ? .white : HomEaseColors.ink)
                .padding(.horizontal, 14)
                .padding(.vertical, 9)
                .background(selected ? HomEaseColors.pine : HomEaseColors.card)
                .overlay(Capsule().stroke(selected ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                .clipShape(Capsule())
        }
    }
}
