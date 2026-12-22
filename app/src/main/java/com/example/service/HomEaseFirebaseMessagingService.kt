package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch

class HomEaseFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "HomEaseFCM"
        const val CHANNEL_JOB_PINGS = "homease_job_pings"
        const val CHANNEL_OFFERS = "homease_offers"
        const val CHANNEL_STATUS = "homease_status"
        const val CHANNEL_CHAT = "homease_chat"
        private const val PREFS_NAME = "homease_prefs"
        private const val KEY_LAST_EVENT_IDS = "recent_fcm_event_ids"
        private val seenEventIds = java.util.Collections.synchronizedSet(linkedSetOf<String>())
        val latestTokenFlow = kotlinx.coroutines.flow.MutableSharedFlow<String>(
            replay = 1,
            extraBufferCapacity = 4
        )

        private fun markEventSeen(context: Context, eventId: String): Boolean {
            if (eventId.isBlank()) return true
            if (seenEventIds.contains(eventId)) return false
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val persisted = prefs.getStringSet(KEY_LAST_EVENT_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (persisted.contains(eventId)) {
                seenEventIds.add(eventId)
                return false
            }
            seenEventIds.add(eventId)
            persisted.add(eventId)
            // Keep bounded cache of most recent 100 event IDs
            val trimmed = persisted.toList().takeLast(100).toSet()
            prefs.edit().putStringSet(KEY_LAST_EVENT_IDS, trimmed).apply()
            return true
        }

        fun createNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return

                val jobPingChannel = NotificationChannel(
                    CHANNEL_JOB_PINGS,
                    "Job Alerts (New Requests)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Urgent alerts when a customer posts a job matching your skills"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 300, 200, 300)
                }

                val offersChannel = NotificationChannel(
                    CHANNEL_OFFERS,
                    "Job Offers & Counter-Offers",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications when service providers send quotes or counter-offers"
                    enableVibration(true)
                }

                val statusChannel = NotificationChannel(
                    CHANNEL_STATUS,
                    "Job Status Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Updates on provider arrival, job start, and completion"
                }

                val chatChannel = NotificationChannel(
                    CHANNEL_CHAT,
                    "In-App Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Direct chat messages between customer and service provider"
                }

                notificationManager.createNotificationChannels(
                    listOf(jobPingChannel, offersChannel, statusChannel, chatChannel)
                )
            }
        }

        fun showChatNotification(
            context: Context,
            jobId: String,
            senderName: String,
            messageText: String
        ) {
            createNotificationChannels(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("job_id", jobId)
                putExtra("notification_type", "new_message")
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                jobId.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val builder = NotificationCompat.Builder(context, CHANNEL_CHAT)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(senderName)
                .setContentText(messageText)
                .setAutoCancel(true)
                .setSound(defaultSound)
                .setVibrate(longArrayOf(0, 250, 150, 250))
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notifId = if (jobId.isNotEmpty()) jobId.hashCode() else System.currentTimeMillis().toInt()
            notificationManager.notify(notifId, builder.build())
        }

        fun showLocalJobPingNotification(
            context: Context,
            jobId: String,
            title: String,
            body: String
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            createNotificationChannels(context)
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("job_id", jobId)
                putExtra("notification_type", "job_ping")
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                ("job_ping_$jobId").hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val builder = NotificationCompat.Builder(context, CHANNEL_JOB_PINGS)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setSound(defaultSound)
                .setVibrate(longArrayOf(0, 300, 200, 300))
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)

            try {
                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.notify(("job_ping_$jobId").hashCode(), builder.build())
            } catch (e: SecurityException) {
                Log.w(TAG, "Unable to show local job ping notification: ${e.message}")
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (!com.example.data.remote.HomEaseSupabaseClient.isGenuineFcmToken(cleanToken)) {
            Log.w(TAG, "Ignoring invalid/synthetic token in onNewToken")
            return
        }
        Log.d(TAG, "Genuine FCM token refreshed")
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("fcm_token", cleanToken).apply()
        latestTokenFlow.tryEmit(cleanToken)

        // Sync refreshed token to Supabase whenever an authenticated user session exists
        try {
            val supabase = com.example.data.remote.HomEaseSupabaseClient.getInstance(applicationContext)
            val session = supabase.getSession()
            val localSession = com.example.util.SessionManager(applicationContext).getSession()
            val activePhone = session?.phone?.ifBlank { localSession?.phone.orEmpty() } ?: localSession?.phone.orEmpty()
            val activeRole = (session?.role?.ifBlank { localSession?.role.orEmpty() } ?: localSession?.role.orEmpty())
                .lowercase()
                .let { if (it == "provider") "provider" else "customer" }

            if (session != null && supabase.isAuthenticated() && activePhone.isNotBlank()) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        val isOnline = if (activeRole == "provider") {
                            com.example.data.db.AppDatabase.getDatabase(applicationContext)
                                .userDao().getUserByPhone(activePhone)?.isOnline ?: true
                        } else true
                        val categories = if (activeRole == "provider") {
                            com.example.data.db.AppDatabase.getDatabase(applicationContext)
                                .userDao().getUserByPhone(activePhone)?.categoriesCsv
                                ?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() } ?: emptyList()
                        } else emptyList()

                        supabase.registerDeviceToken(
                            phone = activePhone,
                            role = activeRole,
                            fcmToken = cleanToken,
                            categories = categories,
                            isOnline = isOnline
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Deferred FCM token sync failed: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "onNewToken sync error: ${e.message}")
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(TAG, "FCM message received from: ${remoteMessage.from}")

        createNotificationChannels(this)

        val data = remoteMessage.data
        val notification = remoteMessage.notification

        val type = data["type"] ?: "generic"
        val jobId = data["job_id"] ?: ""
        val eventId = data["event_id"] ?: "${type}:${jobId}:${data["status"] ?: data["offer_id"] ?: remoteMessage.messageId ?: ""}"
        if (!markEventSeen(applicationContext, eventId)) {
            Log.d(TAG, "Skipping duplicate FCM notification event: $eventId")
            return
        }
        val title = notification?.title ?: data["title"] ?: when (type) {
            "job_ping" -> "New Service Request Nearby!"
            "offer_received" -> "New Offer Received"
            "offer_accepted" -> "Your Offer Was Accepted!"
            "status_update" -> "Job Status Update"
            "new_message" -> "New Message"
            else -> "HomEase Alert"
        }

        val body = notification?.body ?: data["body"] ?: when (type) {
            "job_ping" -> data["service_title"] ?: "A customer needs assistance in your area."
            "offer_received" -> "Provider quoted Rs. ${data["price_rs"] ?: ""}"
            "offer_accepted" -> "Customer accepted your quote. Tap to view job details."
            "status_update" -> data["status_text"] ?: "Job status has been updated."
            "new_message" -> data["message"] ?: "You received a new message."
            else -> "Tap to open HomEase."
        }

        val channelId = when (type) {
            "job_ping" -> CHANNEL_JOB_PINGS
            "offer_received" -> CHANNEL_OFFERS
            "offer_accepted", "status_update" -> CHANNEL_STATUS
            "new_message" -> CHANNEL_CHAT
            else -> CHANNEL_STATUS
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("job_id", jobId)
            putExtra("notification_type", type)
        }

        val pendingIntent = PendingIntent.getActivity(
            this,
            jobId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val defaultSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setSound(defaultSound)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = if (jobId.isNotEmpty()) jobId.hashCode() else System.currentTimeMillis().toInt()
        notificationManager.notify(notifId, builder.build())
    }
}
