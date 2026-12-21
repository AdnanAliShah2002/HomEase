import SwiftUI
import PhotosUI

struct ProviderRegistrationView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var step: Int = 0
    @State private var fullName: String = ""
    @State private var cnicNumber: String = ""
    @State private var dobDate: Date = Calendar(identifier: .gregorian).date(byAdding: .year, value: -25, to: Date()) ?? Date()
    @State private var homeAddress: String = ""
    @State private var cityArea: String = "Lahore - Gulberg"
    @State private var homeLat: Double?
    @State private var homeLng: Double?
    @State private var isShowingLocationPicker: Bool = false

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
    @State private var businessPhotoItem: PhotosPickerItem?
    @State private var cnicFrontData: Data?
    @State private var cnicBackData: Data?
    @State private var profilePhotoData: Data?
    @State private var businessPhotoData: Data?

    @State private var isSubmitting: Bool = false
    @State private var errorMsg: String?
    @State private var didPrefill: Bool = false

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

                if viewModel.isProviderResubmission || viewModel.currentUser?.status == .rejected,
                   let reason = viewModel.providerRejectionReason ?? viewModel.currentUser?.rejectionReason,
                   !reason.isEmpty {
                    Text(Strings.copy(en: "Revision requested: \(reason)", ur: "درخواست میں تبدیلی: \(reason)", viewModel.language))
                        .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.madderClay)
                        .padding(10)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(HomEaseColors.madderClayContainer)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                ConciergeHorizontalProgress(currentStep: step, totalSteps: 4)
            }
            .padding(20)

            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text(
                        step == 0
                            ? Strings.copy(en: "Step 1 Guide: Enter your 13-digit CNIC, date of birth, and clear photo. Identity details stay encrypted and reviewed solely by Operations.", ur: "مرحلہ 1 رہنمائی: 13 ہندسوں کا شناختی کارڈ نمبر، تاریخ پیدائش اور واضح تصویر درج کریں۔ معلومات صرف ایڈمن تصدیق کے لیے محفوظ رہتی ہیں۔", viewModel.language)
                            : step == 1
                                ? Strings.copy(en: "Step 2 Guide: Select your genuine skills and realistic coverage radius (2-40 km) for accurate nearby requests.", ur: "مرحلہ 2 رہنمائی: اپنی اصل مہارت اور حقیقی سروس کوریج ریڈیس (2 تا 40 کلومیٹر) منتخب کریں۔", viewModel.language)
                                : step == 2
                                    ? Strings.copy(en: "Step 3 Guide: Upload bright, uncropped front & back CNIC photos to avoid verification delays.", ur: "مرحلہ 3 رہنمائی: شناختی کارڈ کے آگے اور پیچھے کی روشن اور واضح تصاویر اپ لوڈ کریں۔", viewModel.language)
                                    : Strings.copy(en: "Step 4 Guide: Pick Cash, JazzCash, or EasyPaisa and review consent before submitting for review.", ur: "مرحلہ 4 رہنمائی: ادائیگی کا طریقہ منتخب کریں اور شرائط کی تصدیق کر کے درخواست جمع کروائیں۔", viewModel.language)
                    )
                    .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.pine)
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(HomEaseColors.mossJadeContainer)
                    .clipShape(RoundedRectangle(cornerRadius: 12))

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
                        isDisabled: !canAdvanceCurrentStep || !consentAgreed
                    ) {
                        submit()
                    }
                }
            }
            .padding(20)
            .background(HomEaseColors.card)
        }
        .background(HomEaseColors.paper.ignoresSafeArea())
        .onAppear(perform: prefillExistingIfNeeded)
        .sheet(isPresented: $isShowingLocationPicker) {
            LocationPickerSheet(
                language: viewModel.language,
                initialAddress: homeAddress,
                initialArea: cityArea,
                initialLat: homeLat,
                initialLng: homeLng
            ) { area, address, lat, lng in
                cityArea = area
                homeAddress = address
                homeLat = lat
                homeLng = lng
            }
        }
        .onChange(of: cnicFrontItem) { _, item in
            Task { cnicFrontData = try? await item?.loadTransferable(type: Data.self) }
        }
        .onChange(of: cnicBackItem) { _, item in
            Task { cnicBackData = try? await item?.loadTransferable(type: Data.self) }
        }
        .onChange(of: profilePhotoItem) { _, item in
            Task { profilePhotoData = try? await item?.loadTransferable(type: Data.self) }
        }
        .onChange(of: businessPhotoItem) { _, item in
            Task { businessPhotoData = try? await item?.loadTransferable(type: Data.self) }
        }
    }

    private var hasProfilePhoto: Bool {
        profilePhotoData != nil || !(viewModel.currentUser?.profilePhotoURL ?? "").isEmpty
    }

    private var hasCnicFront: Bool {
        cnicFrontData != nil || !(viewModel.currentUser?.cnicFrontURL ?? "").isEmpty
    }

    private var hasCnicBack: Bool {
        cnicBackData != nil || !(viewModel.currentUser?.cnicBackURL ?? "").isEmpty
    }

    private var hasBusinessPhoto: Bool {
        businessPhotoData != nil || !(viewModel.currentUser?.businessPhotoURL ?? "").isEmpty
    }

    private var canAdvanceCurrentStep: Bool {
        switch step {
        case 0:
            return fullName.trimmingCharacters(in: .whitespacesAndNewlines).count >= 2 &&
                ProviderValidationRules.isValidCNIC(cnicNumber) &&
                ProviderValidationRules.isAdultDOB(dobDate) &&
                homeAddress.trimmingCharacters(in: .whitespacesAndNewlines).count >= 4
        case 1:
            let expNum = Int(yearsExperience.trimmingCharacters(in: .whitespacesAndNewlines))
            return !selectedCategories.isEmpty && (expNum ?? -1) >= 0 && (2...40).contains(Int(serviceRadiusKm))
        case 2:
            return hasProfilePhoto && hasCnicFront && hasCnicBack
        default:
            return ProviderValidationRules.isValidPayoutAccount(method: payoutMethod, account: payoutAccountNumber) && consentAgreed
        }
    }

    private var formattedDobString: String {
        let f = DateFormatter()
        f.calendar = Calendar(identifier: .gregorian)
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: dobDate)
    }

    private func prefillExistingIfNeeded() {
        guard !didPrefill else { return }
        didPrefill = true
        guard let existing = viewModel.currentUser, viewModel.isProviderResubmission || existing.status == .rejected else { return }
        if !existing.name.isEmpty { fullName = existing.name }
        if !existing.cnicNumber.isEmpty { cnicNumber = ProviderValidationRules.formatCNIC(existing.cnicNumber) }
        if !existing.dateOfBirth.isEmpty {
            let f = DateFormatter()
            f.calendar = Calendar(identifier: .gregorian)
            f.dateFormat = "yyyy-MM-dd"
            if let parsed = f.date(from: existing.dateOfBirth) { dobDate = parsed }
        }
        if !existing.cityArea.isEmpty { cityArea = existing.cityArea }
        if !existing.homeAddress.isEmpty { homeAddress = existing.homeAddress }
        if !existing.categories.isEmpty { selectedCategories = Set(existing.categories) }
        if !existing.yearsExperience.isEmpty { yearsExperience = existing.yearsExperience }
        serviceRadiusKm = Double(min(max(existing.serviceRadiusKm, 2), 40))
        shopName = existing.shopName
        bio = existing.bio
        referenceName = existing.referenceName
        referencePhone = existing.referencePhone
        if !existing.payoutMethod.isEmpty { payoutMethod = existing.payoutMethod }
        payoutAccountNumber = existing.payoutAccountNumber
        consentAgreed = existing.consentAgreed
        homeLat = existing.lat
        homeLng = existing.lng
    }

    private var stepPersonal: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(Strings.get("step_personal", viewModel.language))
                .font(HomEaseFont.ui(16, weight: .bold, language: viewModel.language))
                .foregroundStyle(HomEaseColors.pine)

            fieldBlock(Strings.get("full_name", viewModel.language) + " *", text: $fullName, placeholder: "Muhammad Usman")
            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("cnic_number", viewModel.language) + " *")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                TextField(Strings.get("cnic_hint", viewModel.language), text: Binding(
                    get: { cnicNumber },
                    set: { cnicNumber = ProviderValidationRules.formatCNIC($0) }
                ))
                .keyboardType(.numberPad)
                .font(HomEaseFont.ui(15, weight: .medium, language: viewModel.language))
                .padding(13)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

            VStack(alignment: .leading, spacing: 6) {
                Text(Strings.get("date_of_birth", viewModel.language) + " * (18+)")
                    .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                    .foregroundStyle(HomEaseColors.ink)
                DatePicker(
                    "",
                    selection: $dobDate,
                    in: ...Date(),
                    displayedComponents: .date
                )
                .labelsHidden()
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(HomEaseColors.card)
                .overlay(RoundedRectangle(cornerRadius: 12).stroke(HomEaseColors.hairline, lineWidth: 1))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }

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

            fieldBlock(Strings.get("home_address", viewModel.language) + " *", text: $homeAddress, placeholder: Strings.get("home_address_hint", viewModel.language))

            Button {
                isShowingLocationPicker = true
            } label: {
                HStack {
                    Image(systemName: "mappin.and.ellipse")
                        .foregroundStyle(HomEaseColors.peachText)
                    Text(homeLat != nil
                         ? Strings.copy(en: "Home coordinates pinned", ur: "گھر کی لوکیشن پن ہو گئی", viewModel.language)
                         : Strings.copy(en: "Pin Home Address on Map (Recommended)", ur: "نقشے پر گھر کی لوکیشن پن کریں", viewModel.language))
                        .font(HomEaseFont.ui(13, weight: .semibold, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.pine)
                    Spacer()
                }
                .padding(12)
                .background(HomEaseColors.pineSoft.opacity(0.4))
                .clipShape(RoundedRectangle(cornerRadius: 12))
            }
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
                Slider(value: $serviceRadiusKm, in: 2...40, step: 1)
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

            photoPickerCard(title: Strings.get("profile_photo", viewModel.language) + " *", hasData: hasProfilePhoto, selection: $profilePhotoItem)
            photoPickerCard(title: Strings.get("cnic_front_photo", viewModel.language) + " *", hasData: hasCnicFront, selection: $cnicFrontItem)
            photoPickerCard(title: Strings.get("cnic_back_photo", viewModel.language) + " *", hasData: hasCnicBack, selection: $cnicBackItem)
            photoPickerCard(title: Strings.copy(en: "Workshop / Tool Photo (Optional)", ur: "ورکشاپ / اوزار کی تصویر (اختیاری)", viewModel.language), hasData: hasBusinessPhoto, selection: $businessPhotoItem)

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
            profilePhotoURL: viewModel.currentUser?.profilePhotoURL,
            cityArea: cityArea,
            homeAddress: homeAddress.trimmingCharacters(in: .whitespacesAndNewlines),
            categories: Array(selectedCategories),
            yearsExperience: yearsExperience.filter(\.isNumber),
            serviceRadiusKm: min(max(Int(serviceRadiusKm), 2), 40),
            cnicNumber: cnicNumber,
            cnicFrontURL: viewModel.currentUser?.cnicFrontURL,
            cnicBackURL: viewModel.currentUser?.cnicBackURL,
            dateOfBirth: formattedDobString,
            shopName: shopName,
            businessPhotoURL: viewModel.currentUser?.businessPhotoURL,
            bio: bio,
            referenceName: referenceName,
            referencePhone: referencePhone,
            payoutMethod: payoutMethod,
            payoutAccountNumber: payoutAccountNumber,
            consentAgreed: consentAgreed,
            status: .pending,
            isOnline: false,
            lat: homeLat,
            lng: homeLng
        )
        Task {
            let res = await viewModel.submitProviderRegistration(
                profile: profile,
                profilePhotoData: profilePhotoData,
                cnicFrontData: cnicFrontData,
                cnicBackData: cnicBackData,
                businessPhotoData: businessPhotoData
            )
            isSubmitting = false
            if case .failure(let err) = res {
                errorMsg = err.localizedDescription
            }
        }
    }
}
