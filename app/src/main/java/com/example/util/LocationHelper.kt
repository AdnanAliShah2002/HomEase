package com.example.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.hypot

data class UserLocationResult(
    val latitude: Double,
    val longitude: Double,
    val fullAddress: String,
    val cityArea: String,
    val cityName: String
)

sealed interface LocationFetchState {
    data object Idle : LocationFetchState
    data object Checking : LocationFetchState
    data object Fetching : LocationFetchState
    data class Success(val result: UserLocationResult) : LocationFetchState
    data object LocationDisabled : LocationFetchState
    data object PermissionRequired : LocationFetchState
    data class Error(val message: String) : LocationFetchState
}

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun isLocationEnabled(context: Context): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(locationManager)
    }

    fun openLocationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    suspend fun getCurrentLocation(context: Context): UserLocationResult? {
        if (!hasLocationPermission(context)) return null
        if (!isLocationEnabled(context)) return null

        val rawLocation = fetchRawAndroidLocation(context) ?: return null
        return reverseGeocode(context, rawLocation.latitude, rawLocation.longitude)
    }

    suspend fun getRawLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) return null
        if (!isLocationEnabled(context)) return null
        return fetchRawAndroidLocation(context)
    }

    private suspend fun fetchRawAndroidLocation(context: Context): Location? {
        val locationManager = try {
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        } catch (_: Exception) {
            null
        }

        // 1. Check standard LocationManager first so Genymotion/mock GPS and non-Play-Services devices never block
        val lmLocation = try {
            listOfNotNull(
                locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER),
                locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER),
                locationManager?.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
            ).maxByOrNull { it.time }
        } catch (_: Exception) {
            null
        }

        // 2. Bounded Google Play Fused Location Provider lookup (3s ceiling prevents hangs on emulators)
        val fusedLocation = withTimeoutOrNull(3000L) {
            try {
                val fusedClient = LocationServices.getFusedLocationProviderClient(context)
                val cancellationTokenSource = CancellationTokenSource()

                suspendCancellableCoroutine<Location?> { cont ->
                    cont.invokeOnCancellation { cancellationTokenSource.cancel() }
                    try {
                        fusedClient.getCurrentLocation(
                            Priority.PRIORITY_HIGH_ACCURACY,
                            cancellationTokenSource.token
                        ).addOnSuccessListener { loc ->
                            if (loc != null) {
                                if (cont.isActive) cont.resume(loc)
                            } else {
                                fusedClient.lastLocation
                                    .addOnSuccessListener { last -> if (cont.isActive) cont.resume(last) }
                                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                            }
                        }.addOnFailureListener {
                            fusedClient.lastLocation
                                .addOnSuccessListener { last -> if (cont.isActive) cont.resume(last) }
                                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            } catch (_: Exception) {
                null
            }
        }

        val bestCached = when {
            fusedLocation != null && lmLocation != null ->
                if (lmLocation.time >= fusedLocation.time) lmLocation else fusedLocation
            fusedLocation != null -> fusedLocation
            else -> lmLocation
        }
        if (bestCached != null) return bestCached

        // 3. Last-resort bounded active single-update request via LocationManager for fresh emulator GPS fixes
        return withTimeoutOrNull(2500L) {
            try {
                if (locationManager == null) return@withTimeoutOrNull null
                val provider = when {
                    locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    else -> return@withTimeoutOrNull null
                }
                suspendCancellableCoroutine<Location?> { cont ->
                    val listener = object : android.location.LocationListener {
                        override fun onLocationChanged(location: Location) {
                            try { locationManager.removeUpdates(this) } catch (_: Exception) {}
                            if (cont.isActive) cont.resume(location)
                        }
                        override fun onProviderEnabled(p: String) {}
                        override fun onProviderDisabled(p: String) {}
                    }
                    cont.invokeOnCancellation {
                        try { locationManager.removeUpdates(listener) } catch (_: Exception) {}
                    }
                    locationManager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun getDefaultFallbackLocation(): Location {
        return Location("fallback").apply {
            latitude = 31.5204
            longitude = 74.3587
        }
    }

    suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double
    ): UserLocationResult = withContext(Dispatchers.IO) {
        // 1. Primary: Use Geoapify Reverse Geocoding API with user key
        try {
            val geoapifyResult = GeoapifyService.reverseGeocode(latitude, longitude)
            if (geoapifyResult != null && geoapifyResult.formatted.isNotBlank()) {
                val cityArea = when {
                    geoapifyResult.suburb.isNotBlank() && geoapifyResult.city.isNotBlank() ->
                        "${geoapifyResult.suburb}, ${geoapifyResult.city}"
                    geoapifyResult.city.isNotBlank() -> geoapifyResult.city
                    geoapifyResult.addressLine2.isNotBlank() -> geoapifyResult.addressLine2
                    else -> geoapifyResult.displayTitle
                }
                return@withContext UserLocationResult(
                    latitude = latitude,
                    longitude = longitude,
                    fullAddress = geoapifyResult.formatted,
                    cityArea = cityArea,
                    cityName = geoapifyResult.city.ifBlank { "Islamabad" }
                )
            }
        } catch (_: Exception) {
            // Fallback to Android Geocoder or sector map
        }

        // 2. Secondary: System Geocoder
        try {
            if (Geocoder.isPresent()) {
                val geocoder = Geocoder(context, Locale.getDefault())
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    val addr = addresses[0]
                    val street = addr.getAddressLine(0) ?: ""
                    val subLoc = addr.subLocality ?: addr.subAdminArea ?: ""
                    val locality = addr.locality ?: addr.adminArea ?: "Islamabad"
                    val cityArea = if (subLoc.isNotBlank()) "$subLoc, $locality" else locality
                    val fullAddress = if (street.isNotBlank()) street else cityArea
                    return@withContext UserLocationResult(
                        latitude = latitude,
                        longitude = longitude,
                        fullAddress = fullAddress,
                        cityArea = cityArea,
                        cityName = locality
                    )
                }
            }
        } catch (_: Exception) {
            // Geocoder service may not be running in emulator
        }

        // Smart fallback to Pakistani city & local area with high fidelity for Islamabad/Rawalpindi
        val estimatedArea = estimatePakistanCity(latitude, longitude)
        val formattedCoords = String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
        UserLocationResult(
            latitude = latitude,
            longitude = longitude,
            fullAddress = "$estimatedArea ($formattedCoords)",
            cityArea = estimatedArea,
            cityName = estimatedArea.substringAfterLast(",").trim()
        )
    }

    fun estimatePakistanCity(lat: Double, lng: Double): String {
        // Detailed coordinates for Islamabad, Rawalpindi, and key Pakistani centers
        val sectors = listOf(
            Triple(33.7294, 73.0754, "Sector F-6, Islamabad"),
            Triple(33.7215, 73.0558, "Sector F-7 / Jinnah Super, Islamabad"),
            Triple(33.7088, 73.0384, "Sector F-8, Islamabad"),
            Triple(33.6934, 73.0118, "Sector F-10 / Markaz, Islamabad"),
            Triple(33.6844, 73.0479, "Blue Area, Islamabad"),
            Triple(33.6912, 73.0315, "Sector G-8 / G-9, Islamabad"),
            Triple(33.6685, 73.0765, "Sector I-8 Markaz, Islamabad"),
            Triple(33.6420, 73.0780, "Faizabad Interchange, Islamabad"),
            Triple(33.5651, 73.0169, "Saddar / Bank Road, Rawalpindi"),
            Triple(33.6358, 73.0645, "Satellite Town / Commercial Market, Rawalpindi"),
            Triple(33.5890, 73.0510, "Chandni Chowk, Murree Road, Rawalpindi"),
            Triple(33.5255, 73.0942, "Bahria Town Phase 4, Rawalpindi"),
            Triple(33.5042, 73.1360, "DHA Phase 2, Islamabad/Rawalpindi"),
            Triple(33.5970, 73.0440, "Liaquat Bagh, Rawalpindi"),
            Triple(31.5204, 74.3587, "Gulberg III, Lahore"),
            Triple(31.4697, 74.2728, "Johar Town, Lahore"),
            Triple(31.5820, 74.3294, "DHA Phase 5, Lahore"),
            Triple(24.8607, 67.0011, "Clifton, Karachi"),
            Triple(31.4504, 73.1350, "D Ground, Faisalabad"),
            Triple(30.1575, 71.5249, "Cantt, Multan"),
            Triple(34.0151, 71.5249, "University Town, Peshawar")
        )

        var closest = sectors.first()
        var minDistance = Double.MAX_VALUE

        for (item in sectors) {
            val d = hypot(lat - item.first, lng - item.second)
            if (d < minDistance) {
                minDistance = d
                closest = item
            }
        }

        return closest.third
    }
}
