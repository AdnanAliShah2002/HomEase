import SwiftUI
import MapKit

struct LiveTrackingMapView: View {
    @ObservedObject var viewModel: HomEaseViewModel
    let job: ServiceRequest

    @State private var route: GeoapifyRoute?
    @State private var cameraPosition: MapCameraPosition = .automatic

    private var activeJob: ServiceRequest {
        viewModel.trackingJob ?? job
    }

    private var customerCoord: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: activeJob.lat ?? 31.5204, longitude: activeJob.lng ?? 74.3587)
    }

    private var providerCoord: CLLocationCoordinate2D? {
        guard let loc = viewModel.trackingProviderLocation else { return nil }
        return CLLocationCoordinate2D(latitude: loc.lat, longitude: loc.lng)
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            Map(position: $cameraPosition) {
                Annotation(activeJob.customerName, coordinate: customerCoord) {
                    Image(systemName: "house.circle.fill")
                        .font(.system(size: 28))
                        .foregroundStyle(HomEaseColors.pine)
                        .background(Color.white, in: Circle())
                }

                if let pCoord = providerCoord {
                    Annotation(activeJob.selectedProviderName ?? "Specialist", coordinate: pCoord) {
                        Image(systemName: "wrench.and.screwdriver.fill")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(10)
                            .background(HomEaseColors.peachText)
                            .clipShape(Circle())
                    }
                }

                if let route, !route.waypoints.isEmpty {
                    MapPolyline(coordinates: route.waypoints)
                        .stroke(HomEaseColors.pine, lineWidth: 5)
                }
            }
            .ignoresSafeArea()

            VStack(spacing: 12) {
                ConciergeGlassContainer(spacing: 10) {
                    HStack {
                        Button {
                            HomEaseHaptics.selection()
                            viewModel.closeTracking()
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 16, weight: .bold))
                                .foregroundStyle(HomEaseColors.ink)
                                .frame(width: 42, height: 42)
                                .conciergeGlass(in: Circle(), interactive: true)
                        }
                        .accessibilityLabel(Strings.get("close_btn", viewModel.language))

                        Spacer()

                        Button {
                            HomEaseHaptics.selection()
                            cameraPosition = .region(MKCoordinateRegion(
                                center: providerCoord ?? customerCoord,
                                span: MKCoordinateSpan(latitudeDelta: 0.02, longitudeDelta: 0.02)
                            ))
                        } label: {
                            Image(systemName: "location.fill")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundStyle(HomEaseColors.pine)
                                .frame(width: 42, height: 42)
                                .conciergeGlass(in: Circle(), interactive: true)
                        }
                        .accessibilityLabel(Strings.copy(en: "Recenter map", ur: "نقشہ مرکز میں لائیں", viewModel.language))
                    }
                }
                .padding(.horizontal, 16)
                .padding(.top, 12)

                Spacer()

                ConciergeCard(background: HomEaseColors.card) {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack(spacing: 12) {
                            InitialsAvatar(name: activeJob.selectedProviderName ?? "Specialist", size: 44)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(activeJob.selectedProviderName ?? "Assigned Specialist")
                                    .font(HomEaseFont.ui(16, weight: .bold))
                                    .foregroundStyle(HomEaseColors.ink)
                                if let route {
                                    Text(String(format: "%.1f km · %d min ETA", route.distanceKm, route.etaMinutes))
                                        .font(HomEaseFont.ui(13, weight: .semibold))
                                        .foregroundStyle(HomEaseColors.pine)
                                } else {
                                    Text(activeJob.cityArea)
                                        .font(HomEaseFont.ui(13, weight: .medium))
                                        .foregroundStyle(HomEaseColors.quiet)
                                }
                            }
                            Spacer()
                            Text("Rs \(activeJob.agreedPriceRs > 0 ? activeJob.agreedPriceRs : activeJob.budgetRs)")
                                .font(HomEaseFont.ui(15, weight: .extrabold))
                                .foregroundStyle(HomEaseColors.pine)
                        }

                        ServiceLifecycleTimeline(
                            status: activeJob.status,
                            bookingType: activeJob.bookingType,
                            quotedRepairPriceRs: activeJob.quotedRepairPriceRs,
                            quoteApprovedAt: activeJob.quoteApprovedAt,
                            language: viewModel.language
                        )

                        HStack(spacing: 10) {
                            SecondaryPillButton(title: Strings.copy(en: "Chat", ur: "چیٹ", viewModel.language), language: viewModel.language) {
                                let target = activeJob
                                viewModel.closeTracking()
                                viewModel.openChat(for: target)
                            }
                            PrimaryCTAButton(title: Strings.copy(en: "Voice Call", ur: "وائس کال", viewModel.language), language: viewModel.language) {
                                viewModel.initiateVoiceCall(for: activeJob)
                            }
                        }
                    }
                }
                .padding(16)
            }
        }
        .onChange(of: viewModel.trackingProviderLocation) { _, loc in
            guard let loc else { return }
            Task {
                route = await GeoapifyService.fetchDrivingRoute(
                    fromLat: loc.lat,
                    fromLng: loc.lng,
                    toLat: customerCoord.latitude,
                    toLng: customerCoord.longitude
                )
            }
        }
    }
}
