import SwiftUI

struct CustomerTabContainerView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    var body: some View {
        TabView(selection: $viewModel.customerTab) {
            NavigationStack {
                CustomerHomeView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_home", viewModel.language), systemImage: "house.fill")
            }
            .tag(CustomerTab.home)

            NavigationStack {
                CustomerActivityView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_activity", viewModel.language), systemImage: "clock.arrow.circlepath")
            }
            .tag(CustomerTab.activity)

            NavigationStack {
                MyHomeView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_my_home", viewModel.language), systemImage: "archivebox.fill")
            }
            .tag(CustomerTab.myHome)

            NavigationStack {
                ProfileView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_profile", viewModel.language), systemImage: "person.crop.circle.fill")
            }
            .tag(CustomerTab.profile)
        }
        .tint(HomEaseColors.pine)
        .conciergeTabBarMinimizeIfAvailable()
        .onChange(of: viewModel.customerTab) { _, _ in
            HomEaseHaptics.selection()
        }
        .sheet(isPresented: $viewModel.isShowingRequestFlow) {
            CustomerRequestFlowView(viewModel: viewModel)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(isPresented: $viewModel.isShowingConcierge) {
            CustomerConciergeView(viewModel: viewModel)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .fullScreenCover(item: $viewModel.trackingJob) { job in
            LiveTrackingMapView(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
        .sheet(item: $viewModel.activeChatJob) { job in
            JobChatView(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
    }
}
