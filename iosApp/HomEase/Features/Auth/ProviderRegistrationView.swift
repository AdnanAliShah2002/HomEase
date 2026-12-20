import SwiftUI
import PhotosUI

struct ProviderRegistrationView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var step: Int = 0
    @State private var fullName: String = ""
    @State private var cnicNumber: String = ""
    @State private var dateOfBirth: String = ""
    @State private var homeAddress: String = ""
    @State private var cityArea: String = "Lahore - Gulberg"

    @State private var selectedCategories: Set<String> = ["plumbing"]
    @State private var yearsExperience: String = "3"
    @State private var serviceRadiusKm: Double = 10
    @State private var shopName: String = ""
    @State private var bio: String = ""

    @State private var referenceName: String = ""
    @State private var referencePhone: String = ""

    @State private var payoutMethod: String = "Cash"
    @State private var payoutAccountNumber: String = ""
    @State private var consentAgreed: Bool = false

    @State private var cnicFrontItem: PhotosPickerItem?
    @State private var cnicBackItem: PhotosPickerItem?
    @State private var profilePhotoItem: PhotosPickerItem?
    @State private var cnicFrontData: Data?
    @State private var cnicBackData: Data?
    @State private var profilePhotoData: Data?

    @State private var isSubmitting: Bool = false
    @State private var errorMsg: String?

    private let areas = [
        "Lahore - Gulberg", "Lahore - DHA", "Lahore - Model Town",
        "Islamabad - F-6 / F-7", "Islamabad - G-11 / G-13",
        "Rawalpindi - Bahria Town", "Karachi - Clifton / DHA"
    ]

    var body: some View {
        VStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    if step > 0 {
                        Button { step -= 1 } label: {
                            Image(systemName: "chevron.backward")
                                .foregroundStyle(HomEaseColors.ink)
                        }
                    } else if viewModel.isAuthenticated {
                        Button {
                            viewModel.switchRole(.customer)
                        } label: {
                            Text(Strings.get("cancel", viewModel.language))
                                .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.quiet)
                        }
                    }
                    Spacer()
                    HomeaseHeaderLogo(language: viewModel.language)
                }

                Text(Strings.get("provider_reg_title", viewModel.language))
                    .font(HomEaseFont.display(22, weight: .extrabold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)

                ConciergeHorizontalProgress(currentStep: step, totalSteps: 4)
            }
            .padding(20)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    if step == 0 {
                        stepPersonal
                    } else if step == 1 {
                        stepProfessional
                    } else if step == 2 {
                        stepVerification
                    } else {
                        stepPayout
                    }

                    if let errorMsg {
                        Text(errorMsg)
                            .font(HomEaseFont.ui(13, weight: .semibold))
                            .foregroundStyle(HomEaseColors.madderClay)
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(HomEaseColors.madderClayContainer)
                            .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }

            VStack {
                if step < 3 {
                    PrimaryCTAButton(
                        title: Strings.get("continue_btn", viewModel.language),
                        language: viewModel.language,
                        isDisabled: !canAdvanceCurrentStep
                    ) {
                        errorMsg = nil
                        step += 1
                    }
                } else {
                    PrimaryCTAButton(
                        title: Strings.get("submit_verification", viewModel.language),
                        language: viewModel.language,
                        isLoading: isSubmitting,
                        isDisabled: !consentAgreed
                    ) {
                        submit()
                    }
                }
            }
            .padding(20)
            .background(HomEaseColors.card)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .onChange(of: cnicFrontItem) { _, item in
            Task { cnicFrontData = try? await item?.loadTransferable(type: Data.self) }
        }
        .onChange(of: cnicBackItem) { _, item in
            Task { cnicBackData = try? await item?.loadTransferable(type: Data.self) }
        }
        .onChange(of: profilePhotoItem) { _, item in
            Task { profilePhotoData = try? await item?.loadTransferable(type: Data.self) }
        }
    }

    private var canAdvanceCurrentStep: Bool {
        switch step {
        case 0:
            return fullName.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
                cnicNumber.filter(\.isNumber).count >= 13
        case 1:
            return !selectedCategories.isEmpty
        default:
            return true
        }
    }

    private var stepPersonal: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_personal", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            fieldBlock(Strings.get("full_name", viewModel.language) + " *", text: $fullName, placeholder: "Muhammad Usman")
            fieldBlock(Strings.get("cnic_number", viewModel.language) + " *", text: $cnicNumber, placeholder: Strings.get("cnic_hint", viewModel.language))
            fieldBlock(Strings.get("date_of_birth", viewModel.language), text: $dateOfBirth, placeholder: Strings.get("date_of_birth_hint", viewModel.language))

            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("city_area", viewModel.language))
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                Menu {
                    ForEach(areas, id: \.self) { a in Button(a) { cityArea = a } }
                } label: {
                    HStack {
                        Text(cityArea).foregroundStyle(HomEaseColors.ink)
                        Spacer()
                        Image(systemName: "chevron.down").foregroundStyle(HomEaseColors.quiet)
                    }
                    .padding(14)
                    .background(HomEaseColors.card)
                    .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                }
            }

            fieldBlock(Strings.get("home_address", viewModel.language), text: $homeAddress, placeholder: Strings.get("home_address_hint", viewModel.language))
        }
    }

    private var stepProfessional: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_professional", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            Text(Strings.get("service_categories_sub", viewModel.language))
                .font(HomEaseFont.ui(13, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                ForEach(ServiceCatalog.categories) { cat in
                    let isSel = selectedCategories.contains(cat.id)
                    Button {
                        if isSel { selectedCategories.remove(cat.id) } else { selectedCategories.insert(cat.id) }
                    } label: {
                        HStack(spacing: 8) {
                            CategoryVectorEmblem(categoryId: cat.id, size: 22)
                            Text(cat.localizedName(viewModel.language))
                                .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                                .foregroundStyle(HomEaseColors.ink)
                                .lineLimit(1)
                            Spacer()
                        }
                        .padding(12)
                        .background(isSel ? HomEaseColors.pineSoft : HomEaseColors.card)
                        .overlay(RoundedRectangle(cornerRadius: 12).stroke(isSel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: isSel ? 1.5 : 1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                }
            }

            fieldBlock(Strings.get("years_experience", viewModel.language), text: $yearsExperience, placeholder: "5")

            VStack(alignment: .leading, spacing: 6) {
                Text("\(Strings.get("service_radius_label", viewModel.language)): \(Int(serviceRadiusKm)) km")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                Slider(value: $serviceRadiusKm, in: 3...35, step: 1)
                    .tint(HomEaseColors.pine)
            }

            fieldBlock(Strings.get("business_name", viewModel.language), text: $shopName, placeholder: Strings.get("business_name_hint", viewModel.language))
            fieldBlock(Strings.get("short_bio", viewModel.language), text: $bio, placeholder: Strings.get("bio_placeholder", viewModel.language))
        }
    }

    private var stepVerification: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_verification", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            photoPickerCard(title: Strings.get("profile_photo", viewModel.language), hasData: profilePhotoData != nil, selection: $profilePhotoItem)
            photoPickerCard(title: Strings.get("cnic_front_photo", viewModel.language), hasData: cnicFrontData != nil, selection: $cnicFrontItem)
            photoPickerCard(title: Strings.get("cnic_back_photo", viewModel.language), hasData: cnicBackData != nil, selection: $cnicBackItem)

            Text(Strings.get("verification_section_sub", viewModel.language))
                .font(HomEaseFont.ui(12.5, weight: .medium, language: viewModel.language))
                .foregroundStyle(HomEaseColors.quiet)

            fieldBlock(Strings.get("reference_name", viewModel.language), text: $referenceName, placeholder: Strings.get("reference_name_hint", viewModel.language))
            fieldBlock(Strings.get("reference_phone", viewModel.language), text: $referencePhone, placeholder: Strings.get("reference_phone_hint", viewModel.language))
        }
    }

    private var stepPayout: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text(Strings.get("step_payout", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            HStack(spacing: 8) {
                ForEach(["Cash", "JazzCash", "EasyPaisa"], id: \.self) { method in
                    let sel = payoutMethod == method
                    Button { payoutMethod = method } label: {
                        Text(method)
                            .font(HomEaseFont.ui(13.5, weight: .semibold))
                            .foregroundStyle(sel ? .white : HomEaseColors.ink)
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .background(sel ? HomEaseColors.pine : HomEaseColors.card)
                            .overlay(Capsule().stroke(sel ? HomEaseColors.pine : HomEaseColors.hairline, lineWidth: 1))
                            .clipShape(Capsule())
                    }
                }
            }

            if payoutMethod != "Cash" {
                fieldBlock(Strings.get("payout_account_number", viewModel.language), text: $payoutAccountNumber, placeholder: Strings.get("payout_account_hint", viewModel.language))
            }

            Toggle(isOn: $consentAgreed) {
                Text(Strings.get("consent_checkbox", viewModel.language))
                    .font(HomEaseFont.ui(13.5, weight: .medium, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
            }
            .tint(HomEaseColors.pine)
            .padding(14)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func fieldBlock(_ label: String, text: Binding<String>, placeholder: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.ink)
            TextField(placeholder, text: text)
                .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                .padding(13)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func photoPickerCard(title: String, hasData: Bool, selection: Binding<PhotosPickerItem?>) -> some View {
        PhotosPicker(selection: selection, matching: .images) {
            HStack {
                Image(systemName: hasData ? "checkmark.circle.fill" : "photo.on.rectangle.angled")
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.pine)
                Text(title)
                    .font(HomEaseFont.ui(14, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                Spacer()
                Text(hasData ? Strings.get("photo_selected", viewModel.language) : Strings.get("upload_photo", viewModel.language))
                    .font(HomEaseFont.ui(12.5, weight: .bold, language: viewModel.language))
                    .foregroundStyle(hasData ? HomEaseColors.mossJade : HomEaseColors.peachText)
            }
            .padding(14)
            .background(HomEaseColors.card)
            .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
            .clipShape(RoundedRectangle(cornerRadius: 12))
        }
    }

    private func submit() {
        isSubmitting = true
        errorMsg = nil
        let profile = UserProfile(
            id: HomEaseSupabaseClient.shared.getSession()?.userId ?? "",
            phone: viewModel.currentPhoneNumber,
            role: .provider,
            name: fullName.trimmingCharacters(in: .whitespacesAndNewlines),
            cityArea: cityArea,
            homeAddress: homeAddress,
            categories: Array(selectedCategories),
            yearsExperience: yearsExperience,
            serviceRadiusKm: Int(serviceRadiusKm),
            cnicNumber: cnicNumber,
            dateOfBirth: dateOfBirth,
            shopName: shopName,
            bio: bio,
            referenceName: referenceName,
            referencePhone: referencePhone,
            payoutMethod: payoutMethod,
            payoutAccountNumber: payoutAccountNumber,
            consentAgreed: consentAgreed,
            status: .pending,
            isOnline: false
        )
        Task {
            let res = await viewModel.submitProviderRegistration(
                profile: profile,
                profilePhotoData: profilePhotoData,
                cnicFrontData: cnicFrontData,
                cnicBackData: cnicBackData,
                businessPhotoData: nil
            )
            isSubmitting = false
            if case .failure(let err) = res {
                errorMsg = err.localizedDescription
            }
        }
    }
}
