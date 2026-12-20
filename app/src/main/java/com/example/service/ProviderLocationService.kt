package com.example.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.data.db.AppDatabase
import com.example.data.db.ProviderLocationEntity
import com.example.data.remote.HomEaseSupabaseClient
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "ProviderLocationService"
private const val CHANNEL_ID = "homease_provider_tracking"
private const val NOTIFICATION_ID = 4041

enum class LocationTrackingState {
    IDLE,
    WAITING_FOR_GPS,
    LIVE,
    LAST_KNOWN,
    UNAVAILABLE
}

class ProviderLocationService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null
    private var androidLocationManager: LocationManager? = null
    private var androidLocationListener: LocationListener? = null

    private var activeJobId: String = ""
    private var activeProviderId: String = ""
    private var destinationLat: Double? = null
    private var destinationLng: Double? = null

    private var demoSimulationJob: Job? = null
    private var isDemoMode: Boolean = false
    @Volatile
    private var hasLiveFix: Boolean = false

    companion object {
        const val ACTION_START = "com.example.service.START_TRACKING"
        const val ACTION_STOP = "com.example.service.STOP_TRACKING"
        const val EXTRA_JOB_ID = "extra_job_id"
        const val EXTRA_PROVIDER_ID = "extra_provider_id"
        const val EXTRA_DEST_LAT = "extra_dest_lat"
        const val EXTRA_DEST_LNG = "extra_dest_lng"
        /**
         * Isolated debug-only demo simulation flag. NEVER set during genuine service execution.
         */
        const val EXTRA_DEMO_MODE = "extra_demo_mode"

        private val _isServiceRunning = MutableStateFlow(false)
        val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

        private val _trackingState = MutableStateFlow(LocationTrackingState.IDLE)
        val trackingState: StateFlow<LocationTrackingState> = _trackingState.asStateFlow()

        fun start(
            context: Context,
            jobId: String,
            providerId: String,
            destLat: Double? = null,
            destLng: Double? = null,
            demoMode: Boolean = false
        ) {
            val intent = Intent(context, ProviderLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_JOB_ID, jobId)
                putExtra(EXTRA_PROVIDER_ID, providerId)
                if (destLat != null) putExtra(EXTRA_DEST_LAT, destLat)
                if (destLng != null) putExtra(EXTRA_DEST_LNG, destLng)
                putExtra(EXTRA_DEMO_MODE, BuildConfig.DEBUG && demoMode)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ProviderLocationService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                _isServiceRunning.value = false
                _trackingState.value = LocationTrackingState.IDLE
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        androidLocationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        createNotificationChannel()
    }

    private fun handleRealGpsLocation(loc: Location, isLastKnown: Boolean) {
        if (!isLastKnown) {
            hasLiveFix = true
            _trackingState.value = LocationTrackingState.LIVE
        } else if (!hasLiveFix) {
            _trackingState.value = LocationTrackingState.LAST_KNOWN
        }
        val bearing = if (loc.hasBearing()) {
            loc.bearing.toDouble()
        } else if (destinationLat != null && destinationLng != null) {
            calculateBearing(loc.latitude, loc.longitude, destinationLat!!, destinationLng!!)
        } else {
            null
        }
        uploadLocation(loc.latitude, loc.longitude, bearing)
    }

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                getSharedPreferences("homease_location_prefs", MODE_PRIVATE).edit().clear().apply()
                stopTracking()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                activeJobId = intent.getStringExtra(EXTRA_JOB_ID) ?: ""
                activeProviderId = intent.getStringExtra(EXTRA_PROVIDER_ID) ?: ""
                destinationLat = if (intent.hasExtra(EXTRA_DEST_LAT)) intent.getDoubleExtra(EXTRA_DEST_LAT, 0.0) else null
                destinationLng = if (intent.hasExtra(EXTRA_DEST_LNG)) intent.getDoubleExtra(EXTRA_DEST_LNG, 0.0) else null
                isDemoMode = BuildConfig.DEBUG && intent.getBooleanExtra(EXTRA_DEMO_MODE, false)

                getSharedPreferences("homease_location_prefs", MODE_PRIVATE).edit().apply {
                    putString("active_job_id", activeJobId)
                    putString("active_provider_id", activeProviderId)
                    if (destinationLat != null) putFloat("dest_lat", destinationLat!!.toFloat()) else remove("dest_lat")
                    if (destinationLng != null) putFloat("dest_lng", destinationLng!!.toFloat()) else remove("dest_lng")
                    apply()
                }
                hasLiveFix = false
                _trackingState.value = LocationTrackingState.WAITING_FOR_GPS

                startForegroundNotification()
                if (isDemoMode) {
                    Log.w(TAG, "Starting ISOLATED DEBUG DEMO GPS simulation for job=$activeJobId")
                    startIsolatedDemoSimulation()
                } else {
                    checkLastKnownLocation()
                    startRealLocationUpdates()
                }
                _isServiceRunning.value = true
            }
            null -> {
                val prefs = getSharedPreferences("homease_location_prefs", MODE_PRIVATE)
                val restoredJobId = prefs.getString("active_job_id", "").orEmpty()
                val restoredProvId = prefs.getString("active_provider_id", "").orEmpty()
                if (restoredJobId.isNotBlank()) {
                    activeJobId = restoredJobId
                    activeProviderId = restoredProvId
                    destinationLat = if (prefs.contains("dest_lat")) prefs.getFloat("dest_lat", 0f).toDouble() else null
                    destinationLng = if (prefs.contains("dest_lng")) prefs.getFloat("dest_lng", 0f).toDouble() else null
                    hasLiveFix = false
                    _trackingState.value = LocationTrackingState.WAITING_FOR_GPS
                    startForegroundNotification()
                    checkLastKnownLocation()
                    startRealLocationUpdates()
                    _isServiceRunning.value = true
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun checkLastKnownLocation() {
        var foundLastKnown = false
        try {
            val lmLoc = listOfNotNull(
                androidLocationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER),
                androidLocationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ).maxByOrNull { it.time }
            if (lmLoc != null) {
                foundLastKnown = true
                handleRealGpsLocation(lmLoc, isLastKnown = true)
            }
        } catch (_: Exception) {}

        try {
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null && !hasLiveFix) {
                    handleRealGpsLocation(loc, isLastKnown = true)
                } else if (loc == null && !foundLastKnown && !hasLiveFix) {
                    _trackingState.value = LocationTrackingState.UNAVAILABLE
                }
            }
        } catch (_: Exception) {
            if (!foundLastKnown) {
                _trackingState.value = LocationTrackingState.UNAVAILABLE
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Provider Live Job Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifies when your live location is being shared with customer for an active job"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundNotification() {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val subtitle = if (isDemoMode) {
            "DEMO mode location sharing active for job #$activeJobId"
        } else {
            "Sharing your live GPS location with the customer"
        }

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("HomEase Live Tracking Active")
            .setContentText(subtitle)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startRealLocationUpdates() {
        var anyListenerRegistered = false

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 6000L)
            .setMinUpdateIntervalMillis(4000L)
            .setMaxUpdateDelayMillis(8000L)
            .build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                handleRealGpsLocation(loc, isLastKnown = false)
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback as LocationCallback,
                Looper.getMainLooper()
            )
            anyListenerRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Fused location updates unavailable: ${e.message}")
        }

        try {
            val listener = LocationListener { loc ->
                handleRealGpsLocation(loc, isLastKnown = false)
            }
            androidLocationListener = listener
            if (androidLocationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true) {
                androidLocationManager?.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    3000L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
                anyListenerRegistered = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "LocationManager GPS listener unavailable: ${e.message}")
        }

        if (!anyListenerRegistered && !hasLiveFix && _trackingState.value == LocationTrackingState.WAITING_FOR_GPS) {
            _trackingState.value = LocationTrackingState.UNAVAILABLE
        }
    }

    /**
     * Strictly isolated debug-only demo simulation (never reachable in release builds or normal execution).
     */
    private fun startIsolatedDemoSimulation() {
        val dLatTarget = destinationLat ?: return
        val dLngTarget = destinationLng ?: return
        var simLat = dLatTarget - 0.0110
        var simLng = dLngTarget - 0.0090
        demoSimulationJob?.cancel()
        demoSimulationJob = serviceScope.launch {
            while (isActive) {
                val dLat = dLatTarget - simLat
                val dLng = dLngTarget - simLng
                val distance = Math.hypot(dLat, dLng)
                if (distance > 0.0003) {
                    val stepRatio = (0.0008 / distance).coerceAtMost(0.25)
                    simLat += dLat * stepRatio
                    simLng += dLng * stepRatio
                }
                uploadLocation(simLat, simLng, calculateBearing(simLat, simLng, dLatTarget, dLngTarget))
                delay(6000L)
            }
        }
    }

    private fun uploadLocation(lat: Double, lng: Double, heading: Double?) {
        if (activeJobId.isBlank()) return
        serviceScope.launch {
            try {
                val supabase = HomEaseSupabaseClient.getInstance(applicationContext)
                supabase.upsertProviderLocation(
                    jobId = activeJobId,
                    providerId = activeProviderId,
                    lat = lat,
                    lng = lng,
                    heading = heading
                )

                val db = AppDatabase.getDatabase(applicationContext)
                db.providerLocationDao().upsertLocation(
                    ProviderLocationEntity(
                        jobId = activeJobId,
                        providerId = activeProviderId,
                        lat = lat,
                        lng = lng,
                        heading = heading,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to upload provider location: ${e.message}")
            }
        }
    }

    private fun stopTracking() {
        demoSimulationJob?.cancel()
        demoSimulationJob = null
        locationCallback?.let {
            try { fusedLocationClient.removeLocationUpdates(it) } catch (_: Exception) {}
        }
        locationCallback = null
        androidLocationListener?.let {
            try { androidLocationManager?.removeUpdates(it) } catch (_: Exception) {}
        }
        androidLocationListener = null
        _isServiceRunning.value = false
        _trackingState.value = LocationTrackingState.IDLE
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTracking()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun calculateBearing(startLat: Double, startLng: Double, endLat: Double, endLng: Double): Double {
        val lat1 = Math.toRadians(startLat)
        val lon1 = Math.toRadians(startLng)
        val lat2 = Math.toRadians(endLat)
        val lon2 = Math.toRadians(endLng)
        val dLon = lon2 - lon1
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return (brng + 360.0) % 360.0
    }
}
