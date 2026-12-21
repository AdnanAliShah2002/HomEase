import SwiftUI

struct ProfileView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var editName: String = ""
    @State private var editArea: String = ""
    @State private var editAddress: String = ""
    @State private var editNotifPref: String = "whatsapp"
    @State private var isEditing: Bool = false
    @State private var saveFeedback: String?
    @State private var showLicenses: Bool = false
    @State private var showDeleteConfirm: Bool = false
    @State private var isDeletingAccount: Bool = false
    @State private var deleteAccountError: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if viewModel.isGuestMode || !viewModel.isAuthenticated {
                    GuestNoticeBanner(language: viewModel.language) {
                        viewModel.promptSignIn()
                    }
                } else if let user = viewModel.currentUser {
                    ConciergeCard {
                        HStack(spacing: 14) {
                            InitialsAvatar(name: user.name.isEmpty ? "User" : user.name, size: 52)
                            VStack(alignment: .leading, spacing: 3) {
                                Text(user.name.isEmpty ? "HomEase Member" : user.name)
                                    .font(HomEaseFont.ui(17, weight: .bold))
                                    .foregroundStyle(HomEaseColors.ink)
                                Text(user.phone)
                                    .font(HomEaseFont.ui(13.5, weight: .medium))
                                    .foregroundStyle(HomEaseColors.quiet)
                                Text(user.cityArea)
                                    .font(HomEaseFont.ui(12.5, weight: .semibold))
                                    .foregroundStyle(HomEaseColors.pine)
                            }
                            Spacer()
                            Button(isEditing ? Strings.get("cancel", viewModel.language) : Strings.copy(en: "Edit", ur: "ترمیم", viewModel.language)) {
                                if !isEditing {
                                    editName = user.name
                                    editArea = user.cityArea
                                    editAddress = user.homeAddress
                                    editNotifPref = user.notificationPreference
                                }
                                isEditing.toggle()
                            }
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        }
                    }

                    if isEditing {
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 10) {
                                TextField(Strings.get("full_name", viewModel.language), text: $editName)
                                    .padding(11).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                TextField(Strings.get("city_area", viewModel.language), text: $editArea)
                                    .padding(11).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                TextField(Strings.get("home_address", viewModel.language), text: $editAddress)
                                    .padding(11).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                PrimaryCTAButton(title: Strings.get("save", viewModel.language), language: viewModel.language) {
                                    Task {
                                        let res = await viewModel.saveCustomerProfileUpdates(
                                            name: editName,
                                            cityArea: editArea,
                                            homeAddress: editAddress,
                                            notificationPreference: editNotifPref
                                        )
                                        if case .success = res {
                                            isEditing = false
                                            saveFeedback = Strings.copy(en: "Profile updated", ur: "پروفائل محفوظ ہو گیا", viewModel.language)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if let saveFeedback {
                        Text(saveFeedback)
                            .font(HomEaseFont.ui(13, weight: .semibold))
                            .foregroundStyle(HomEaseColors.mossJade)
                    }

                    if !user.savedAddresses.isEmpty {
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 8) {
                                Text(Strings.copy(en: "Saved Addresses", ur: "محفوظ پتے", viewModel.language))
                                    .font(HomEaseFont.ui(13.5, weight: .bold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.pine)
                                ForEach(user.savedAddresses, id: \.self) { addr in
                                    HStack(spacing: 8) {
                                        Image(systemName: "mappin").foregroundStyle(HomEaseColors.peachText)
                                        Text(addr).font(HomEaseFont.ui(13, weight: .medium)).foregroundStyle(HomEaseColors.ink)
                                    }
                                }
                            }
                        }
                    }
                }

                // Settings & Role Switch
                ConciergeCard {
                    VStack(spacing: 14) {
                        Button {
                            viewModel.toggleLanguage()
                        } label: {
                            HStack {
                                Label(Strings.copy(en: "App Language", ur: "ایپ کی زبان", viewModel.language), systemImage: "globe")
                                    .font(HomEaseFont.ui(14.5, weight: .semibold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Spacer()
                                Text(viewModel.language.nativeName)
                                    .font(HomEaseFont.ui(13.5, weight: .bold))
                                    .foregroundStyle(HomEaseColors.pine)
                            }
                        }

                        Divider()

                        Button {
                            viewModel.switchRole(.provider)
                        } label: {
                            HStack {
                                Label(Strings.get("switch_to_provider", viewModel.language), systemImage: "wrench.and.screwdriver")
                                    .font(HomEaseFont.ui(14.5, weight: .semibold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Spacer()
                                Image(systemName: "chevron.forward").foregroundStyle(HomEaseColors.quiet)
                            }
                        }

                        Divider()

                        Button {
                            showLicenses = true
                        } label: {
                            HStack {
                                Label(Strings.copy(en: "Open Source Font Licenses", ur: "اوپن سورس لائسنس", viewModel.language), systemImage: "doc.text")
                                    .font(HomEaseFont.ui(14.5, weight: .semibold, language: viewModel.language))
                                    .foregroundStyle(HomEaseColors.ink)
                                Spacer()
                                Image(systemName: "chevron.forward").foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                    }
                }

                ConciergeCard(background: HomEaseColors.tint) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(Strings.copy(en: "iOS Delivery & Capabilities", ur: "آئی او ایس کی تفصیلات", viewModel.language))
                            .font(HomEaseFont.ui(13, weight: .bold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.pine)
                        Text(Strings.copy(
                            en: "Personal Team builds receive foreground & local alerts via live Realtime sync. Background remote APNs push notifications require an enrolled Apple Developer Program team.",
                            ur: "پش نوٹیفکیشنز (APNs) کے لیے ادا شدہ ایپل ڈویلپر اکاؤنٹ درکار ہوتا ہے؛ لائیو ریئل ٹائم اپڈیٹس فعال ہیں۔",
                            viewModel.language
                        ))
                        .font(HomEaseFont.ui(12, weight: .medium, language: viewModel.language))
                        .foregroundStyle(HomEaseColors.quiet)
                    }
                }

                if viewModel.isAuthenticated {
                    SecondaryPillButton(
                        title: Strings.get("logout_btn", viewModel.language),
                        language: viewModel.language,
                        tint: HomEaseColors.madderClay
                    ) {
                        viewModel.signOut()
                    }

                    Button {
                        showDeleteConfirm = true
                    } label: {
                        Text(Strings.copy(en: "Delete Account Permanently", ur: "اکاؤنٹ مستقل طور پر حذف کریں", viewModel.language))
                            .font(HomEaseFont.ui(13.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.madderClay)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 8)
                    }
                    .disabled(isDeletingAccount)

                    if let deleteAccountError {
                        Text(deleteAccountError)
                            .font(HomEaseFont.ui(12.5, weight: .semibold, language: viewModel.language))
                            .foregroundStyle(HomEaseColors.madderClay)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationTitle(Strings.get("nav_profile", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showLicenses) {
            OpenSourceLicensesSheet(language: viewModel.language)
        }
        .alert(Strings.copy(en: "Delete your HomEase account?", ur: "اکاؤنٹ حذف کریں؟", viewModel.language), isPresented: $showDeleteConfirm) {
            Button(Strings.get("cancel", viewModel.language), role: .cancel) {}
            Button(Strings.copy(en: "Delete Permanently", ur: "مستقل حذف کریں", viewModel.language), role: .destructive) {
                isDeletingAccount = true
                deleteAccountError = nil
                Task {
                    let err = await viewModel.deleteAccount()
                    await MainActor.run {
                        isDeletingAccount = false
                        deleteAccountError = err
                    }
                }
            }
        } message: {
            Text(Strings.copy(
                en: "This permanently deletes your profile, saved addresses, AI history, and personal details. Active bookings must be completed or cancelled first.",
                ur: "یہ عمل آپ کا پروفائل، محفوظ پتے، AI گفتگو اور ذاتی معلومات مستقل طور پر حذف کر دے گا۔",
                viewModel.language
            ))
        }
    }
}

struct OpenSourceLicensesSheet: View {
    let language: AppLanguage
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    ForEach(["manrope", "newsreader", "notosansarabic"], id: \.self) { name in
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 8) {
                                Text(name.capitalized)
                                    .font(HomEaseFont.ui(15, weight: .bold))
                                    .foregroundStyle(HomEaseColors.pine)
                                Text(loadLicense(name))
                                    .font(.system(size: 11.5, design: .monospaced))
                                    .foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(HomEaseColors.paper.ignoresSafeArea())
            .navigationTitle("Open Source Licenses")
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(Strings.get("close_btn", language)) { dismiss() }
                }
            }
        }
    }

    private func loadLicense(_ name: String) -> String {
        let url = Bundle.main.url(forResource: name, withExtension: "txt", subdirectory: "Licenses")
            ?? Bundle.main.url(forResource: name, withExtension: "txt")
        if let url, let text = try? String(contentsOf: url, encoding: .utf8) {
            return text
        }
        return "SIL Open Font License 1.1"
    }
}
