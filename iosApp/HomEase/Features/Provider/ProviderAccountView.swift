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
                                    Text(user.status.isApproved ? Strings.get("status_verified_approved", viewModel.language) : Strings.get("status_pending_review", viewModel.language))
                                        .font(HomEaseFont.ui(12.5, weight: .bold))
                                        .foregroundStyle(user.status.isApproved ? HomEaseColors.mossJade : HomEaseColors.cedarAmber)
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
                                Slider(value: $radiusKm, in: 3...35, step: 1).tint(HomEaseColors.pine)
                                TextField("Bio", text: $bio).padding(10).background(HomEaseColors.paper).clipShape(RoundedRectangle(cornerRadius: 10))

                                PrimaryCTAButton(title: Strings.get("save", viewModel.language), language: viewModel.language) {
                                    Task {
                                        let res = await viewModel.updateProviderProfile(
                                            name: name,
                                            cityArea: cityArea,
                                            categories: Array(categories),
                                            yearsExperience: yearsExp,
                                            serviceRadiusKm: Int(radiusKm),
                                            bio: bio,
                                            shopName: shopName,
                                            payoutMethod: payoutMethod,
                                            payoutAccountNumber: payoutAccount
                                        )
                                        if case .success = res {
                                            isEditing = false
                                            saveMessage = Strings.copy(en: "Profile updated", ur: "تبدیلیاں محفوظ ہو گئیں", viewModel.language)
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
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(HomEaseColors.paper.ignoresSafeArea())
        .navigationTitle(Strings.get("nav_account", viewModel.language))
        .navigationBarTitleDisplayMode(.inline)
    }
}
