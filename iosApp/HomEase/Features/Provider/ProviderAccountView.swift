import SwiftUI

struct ProviderAccountView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    @State private var isEditing = false
    @State private var name = ""
    @State private var cityArea = ""
    @State private var categories: Set<String> = []
    @State private var yearsExp = ""
    @State private var radiusKm: Double = 10
    @State private var shopName = ""
    @State private var bio = ""
    @State private var payoutMethod = "Cash"
    @State private var payoutAccount = ""
    @State private var saveMessage: String?
    @State private var showDeleteConfirm = false
    @State private var isDeletingAccount = false
    @State private var deleteAccountError: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                if let user = viewModel.currentUser {
                    ConciergeCard {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack(spacing: 14) {
                                InitialsAvatar(name: user.name.isEmpty ? "Pro" : user.name, size: 52)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(user.name.isEmpty ? "Technician" : user.name)
                                        .font(HomEaseFont.ui(17, weight: .bold))
                                    Text(
                                        user.status.isApproved
                                            ? Strings.get("status_verified_approved", viewModel.language)
                                            : user.status == .suspended
                                                ? Strings.copy(en: "Account suspended", ur: "اکاؤنٹ معطل ہے", viewModel.language)
                                                : user.status == .rejected
                                                    ? Strings.copy(en: "Application needs revision", ur: "درخواست مسترد ہوئی", viewModel.language)
                                                    : Strings.get("status_pending_review", viewModel.language)
                                    )
                                        .font(HomEaseFont.ui(12.5, weight: .bold))
                                        .foregroundStyle(
                                            user.status.isApproved
                                                ? HomEaseColors.mossJade
                                                : (user.status == .rejected || user.status == .suspended)
                                                    ? HomEaseColors.madderClay
                                                    : HomEaseColors.cedarAmber
                                        )
                                    Text(String(format: "%.1f★ · %d km radius", user.avgRating, user.serviceRadiusKm))
                                        .font(HomEaseFont.ui(12.5, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                }
                                Spacer()
                                Button(isEditing ? Strings.get("cancel", viewModel.language) : Strings.copy(en: "Edit", ur: "ترمیم", viewModel.language)) {
                                    if !isEditing {
                                        name = user.name
                                        cityArea = user.cityArea
                                        categories = Set(user.categories)
                                        yearsExp = user.yearsExperience
                                        radiusKm = Double(user.serviceRadiusKm)
                                        shopName = user.shopName
                                        bio = user.bio
                                        payoutMethod = user.payoutMethod
                                        payoutAccount = user.payoutAccountNumber
                                    }
                                    isEditing.toggle()
                                }
                                .font(HomEaseFont.ui(13, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                            }
                        }
                    }

                    if isEditing {
                        ConciergeCard {
                            VStack(alignment: .leading, spacing: 10) {
                                TextField("Name", text: $name).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                TextField("City / Area", text: $cityArea).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                TextField("Business / Shop Name", text: $shopName).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                TextField("Years of Experience", text: $yearsExp).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))
                                Text("Coverage radius: \(Int(radiusKm)) km")
                                    .font(HomEaseFont.ui(12.5, weight: .bold))
                                Slider(value: $radiusKm, in: 2...40, step: 1).tint(HomEaseColors.pine)
                                Text(Strings.get("service_categories_sub", viewModel.language))
                                    .font(HomEaseFont.ui(12.5, weight: .bold))
                                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 8) {
                                    ForEach(ServiceCatalog.categories) { cat in
                                        let isSel = categories.contains(cat.id)
                                        Button {
                                            if isSel { categories.remove(cat.id) } else { categories.insert(cat.id) }
                                        } label: {
                                            Text(cat.localizedName(viewModel.language))
                                                .font(HomEaseFont.ui(12, weight: .semibold, language: viewModel.language))
                                                .foregroundStyle(isSel ? .white : HomEaseColors.ink)
                                                .frame(maxWidth: .infinity)
                                                .padding(.vertical, 8)
                                                .background(isSel ? HomEaseColors.pine : HomEaseColors.paper)
                                                .clipShape(RoundedRectangle(cornerRadius: 8))
                                        }
                                    }
                                }
                                HStack(spacing: 8) {
                                    ForEach(["Cash", "JazzCash", "EasyPaisa"], id: \.self) { m in
                                        let sel = payoutMethod == m
                                        Button { payoutMethod = m } label: {
                                            Text(m)
                                                .font(HomEaseFont.ui(12, weight: .semibold))
                                                .foregroundStyle(sel ? .white : HomEaseColors.ink)
                                                .padding(.horizontal, 10)
                                                .padding(.vertical, 6)
                                                .background(sel ? HomEaseColors.pine : HomEaseColors.paper)
                                                .clipShape(Capsule())
                                        }
                                    }
                                }
                                if payoutMethod != "Cash" {
                                    TextField("Wallet Number", text: $payoutAccount)
                                        .keyboardType(.phonePad)
                                        .padding(10)
                                        .background(HomEaseColors.paper)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                TextField("Bio", text: $bio).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))

                                PrimaryCTAButton(title: Strings.get("save", viewModel.language), language: viewModel.language) {
                                    Task {
                                        let res = await viewModel.updateProviderProfile(
                                            name: name,
                                            cityArea: cityArea,
                                            categories: Array(categories),
                                            yearsExperience: yearsExp,
                                            serviceRadiusKm: min(max(Int(radiusKm), 2), 40),
                                            bio: bio,
                                            shopName: shopName,
                                            payoutMethod: payoutMethod,
                                            payoutAccountNumber: payoutAccount
                                        )
                                        switch res {
                                        case .success:
                                            isEditing = false
                                            saveMessage = Strings.copy(en: "Profile updated", ur: "تبدیلیاں محفوظ ہو گئیں", viewModel.language)
                                        case .failure(let err):
                                            saveMessage = err.localizedDescription
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if let saveMessage {
                    Text(saveMessage).font(HomEaseFont.ui(13, weight: .semibold)).foregroundStyle(HomEaseColors.mossJade)
                }

                ConciergeCard {
                    VStack(spacing: 14) {
                        Button { viewModel.toggleLanguage() } label: {
                            HStack {
                                Label(Strings.copy(en: "App Language", ur: "زبان", viewModel.language), systemImage: "globe")
                                    .foregroundStyle(HomEaseColors.ink)
                                Spacer()
                                Text(viewModel.language.nativeName).font(HomEaseFont.ui(13.5, weight: .bold)).foregroundStyle(HomEaseColors.pine)
                            }
                        }
                        Divider()
                        Button { viewModel.switchRole(.customer) } label: {
                            HStack {
                                Label(Strings.get("switch_to_customer", viewModel.language), systemImage: "house")
                                    .foregroundStyle(HomEaseColors.ink)
                                Spacer()
                                Image(systemName: "chevron.forward").foregroundStyle(HomEaseColors.quiet)
                            }
                        }
                    }
                }

                SecondaryPillButton(title: Strings.get("logout_btn", viewModel.language), language: viewModel.language, tint: HomEaseColors.madderClay) {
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
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationTitle(Strings.get("nav_account", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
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
                en: "This permanently deletes your profile, verification records, AI history, and personal details. Active bookings must be completed or cancelled first.",
                ur: "یہ عمل آپ کا پروفائل، تصدیقی ریکارڈز، AI گفتگو اور ذاتی معلومات مستقل طور پر حذف کر دے گا۔",
                viewModel.language
            ))
        }
    }
}
