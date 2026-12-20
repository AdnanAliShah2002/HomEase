import Foundation

enum HomEaseConfig {
    static let supabaseURL = "https://nsqrfagylbqrwlbvnsug.supabase.co"
    static let supabaseAnonKey = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im5zcXJmYWd5bGJxcndsYnZuc3VnIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzI5NTY4NTIsImV4cCI6MjA4ODUzMjg1Mn0.qNnOe8xR6ehutINqCGVK7tfHLBh14tBWgbhFeHvFa40"
    static let providerDocumentsBucket = "provider-documents"

    // Geoapify geocoding & routing (client public key, matching Android GeoapifyService)
    static let geoapifyAPIKey = "6aeb38ece1144d409b4e3a84261139a8"

    // Agora App ID only — RTC tokens are minted strictly server-side via /functions/v1/generate-agora-token
    static let agoraAppID = "3014ea1db0a84f5ca24477ad98c0f495"

    static let karachiTimeZone = TimeZone(identifier: "Asia/Karachi") ?? .current
}
