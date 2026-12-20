import SwiftUI

struct ProviderTabContainerView: View {
    @ObservedObject var viewModel: HomEaseViewModel

    var body: some View {
        TabView(selection: $viewModel.providerTab) {
            NavigationStack {
                ProviderWorkView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_work", viewModel.language), systemImage: "bolt.shield.fill")
            }
            .tag(ProviderTab.work)

            NavigationStack {
                ProviderJobsView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_jobs", viewModel.language), systemImage: "list.bullet.rectangle.portrait.fill")
            }
            .tag(ProviderTab.jobs)

            NavigationStack {
                ProviderAccountView(viewModel: viewModel)
            }
            .tabItem {
                Label(Strings.get("nav_account", viewModel.language), systemImage: "person.badge.key.fill")
            }
            .tag(ProviderTab.account)
        }
        .tint(HomEaseColors.pine)
        .sheet(item: $viewModel.activeChatJob) { job in
            JobChatView(viewModel: viewModel, job: job)
                .environment(\.layoutDirection, viewModel.language.layoutDirection)
        }
    }
}
