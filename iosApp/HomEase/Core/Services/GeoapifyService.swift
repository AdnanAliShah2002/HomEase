import Foundation
import CoreLocation

struct GeoapifyPlace: Identifiable, Equatable {
    let id = UUID()
    let formatted: String
    let name: String
    let addressLine1: String
    let addressLine2: String
    let city: String
    let suburb: String
    let lat: Double
    let lng: Double

    var displayTitle: String {
        if !name.isEmpty && name != formatted { return name }
        if !addressLine1.isEmpty { return addressLine1 }
        if !suburb.isEmpty { return suburb }
        return formatted.components(separatedBy: ",").first ?? formatted
    }

    var displaySubtitle: String {
        if !addressLine2.isEmpty { return addressLine2 }
        if !city.isEmpty && !suburb.isEmpty && !formatted.hasPrefix(suburb) { return "\(suburb), \(city)" }
        if !city.isEmpty { return city }
        return formatted
    }
}

struct GeoapifyRoute: Equatable {
    let distanceMeters: Double
    let durationSeconds: Double
    let waypoints: [CLLocationCoordinate2D]

    var distanceKm: Double { distanceMeters / 1000.0 }
    var etaMinutes: Int { max(1, Int((durationSeconds / 60.0).rounded())) }

    static func == (lhs: GeoapifyRoute, rhs: GeoapifyRoute) -> Bool {
        lhs.distanceMeters == rhs.distanceMeters &&
        lhs.durationSeconds == rhs.durationSeconds &&
        lhs.waypoints.count == rhs.waypoints.count
    }
}

enum GeoapifyService {
    static func searchAutocomplete(
        query: String,
        proximityLat: Double = 33.6844,
        proximityLng: Double = 73.0479,
        limit: Int = 8
    ) async -> [GeoapifyPlace] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard trimmed.count >= 2,
              let encoded = trimmed.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
              let url = URL(string: "https://api.geoapify.com/v1/geocode/autocomplete?text=\(encoded)&filter=countrycode:pk&bias=proximity:\(proximityLng),\(proximityLat)&limit=\(limit)&apiKey=\(HomEaseConfig.geoapifyAPIKey)") else {
            return []
        }

        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let features = json["features"] as? [[String: Any]] else {
                return []
            }
            return features.compactMap { feature in
                guard let props = feature["properties"] as? [String: Any],
                      let lat = props["lat"] as? Double,
                      let lon = props["lon"] as? Double,
                      lat != 0, lon != 0 else { return nil }
                let formatted = (props["formatted"] as? String) ?? ""
                let name = (props["name"] as? String) ?? ""
                return GeoapifyPlace(
                    formatted: formatted.isEmpty ? name : formatted,
                    name: name,
                    addressLine1: (props["address_line1"] as? String) ?? "",
                    addressLine2: (props["address_line2"] as? String) ?? "",
                    city: (props["city"] as? String) ?? "",
                    suburb: (props["suburb"] as? String) ?? (props["district"] as? String) ?? "",
                    lat: lat,
                    lng: lon
                )
            }
        } catch {
            return []
        }
    }

    static func reverseGeocode(lat: Double, lng: Double) async -> GeoapifyPlace? {
        guard let url = URL(string: "https://api.geoapify.com/v1/geocode/reverse?lat=\(lat)&lon=\(lng)&apiKey=\(HomEaseConfig.geoapifyAPIKey)") else {
            return nil
        }
        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let features = json["features"] as? [[String: Any]],
                  let props = features.first?["properties"] as? [String: Any] else {
                return nil
            }
            let formatted = (props["formatted"] as? String) ?? ""
            let name = (props["name"] as? String) ?? ""
            return GeoapifyPlace(
                formatted: formatted.isEmpty ? name : formatted,
                name: name,
                addressLine1: (props["address_line1"] as? String) ?? "",
                addressLine2: (props["address_line2"] as? String) ?? "",
                city: (props["city"] as? String) ?? "",
                suburb: (props["suburb"] as? String) ?? (props["district"] as? String) ?? "",
                lat: lat,
                lng: lng
            )
        } catch {
            return nil
        }
    }

    static func fetchDrivingRoute(
        fromLat: Double,
        fromLng: Double,
        toLat: Double,
        toLng: Double
    ) async -> GeoapifyRoute? {
        guard let url = URL(string: "https://api.geoapify.com/v1/routing?waypoints=\(fromLat),\(fromLng)|\(toLat),\(toLng)&mode=drive&apiKey=\(HomEaseConfig.geoapifyAPIKey)") else {
            return nil
        }
        do {
            let (data, response) = try await URLSession.shared.data(from: url)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode),
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let features = json["features"] as? [[String: Any]],
                  let first = features.first,
                  let props = first["properties"] as? [String: Any] else {
                return nil
            }
            let distance = props["distance"] as? Double ?? 0
            let time = props["time"] as? Double ?? 0
            var coords: [CLLocationCoordinate2D] = []
            if let geom = first["geometry"] as? [String: Any],
               let lines = geom["coordinates"] as? [[[Double]]] {
                for segment in lines {
                    for pt in segment where pt.count >= 2 {
                        coords.append(CLLocationCoordinate2D(latitude: pt[1], longitude: pt[0]))
                    }
                }
            }
            return GeoapifyRoute(distanceMeters: distance, durationSeconds: time, waypoints: coords)
        } catch {
            return nil
        }
    }
}
