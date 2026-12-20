import SwiftUI

struct ProviderTabContainerView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    var body: some View {
        TabView(selection: $viewModel.providerTab) {
            NavigationStack {
                ProviderWorkView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_work", viewModel.language), systemImage: "wrench.and.screwdriver.fill")
            }
            .tag(ProviderTab.work)

            NavigationStack {
                ProviderJobsView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_jobs", viewModel.language), systemImage: "briefcase.fill")
            }
            .tag(ProviderTab.jobs)

            NavigationStack {
                ProviderAccountView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_account", viewModel.language), systemImage: "person.crop.circle.fill")
            }
            .tag(ProviderTab.account)
        }
        .tint(HomEaseColors.pine)
        .conciergeTabBarMinimizeIfAvailable()
        .onChange(of: viewModel.providerTab) { _, _ in
            HomEaseHaptics.selection()
        }
        .sheet(item: $viewModel.activeChatJob) { job in
            JobChatView(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
    }
}
