package com.example.data.remote

import android.content.SharedPreferences
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

class BookingHttpException(
    val statusCode: Int,
    message: String
) : IOException(message)

interface IdempotencyKeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun remove(key: String)
}

class SharedPrefsIdempotencyStore(
    private val prefs: SharedPreferences
) : IdempotencyKeyValueStore {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String?) {
        prefs.edit().apply {
            if (value == null) remove(key) else putString(key, value)
        }.apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

data class PendingBookingSubmission(
    val clientRequestId: String,
    val signature: String
)

/**
 * Persists booking idempotency keys (`client_request_id`) across retries,
 * dropped HTTP responses, and Android process restarts.
 */
class BookingIdempotencyStore(
    private val store: IdempotencyKeyValueStore,
    private val uuidGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    private val lock = Any()

    companion object {
        private const val KEY_ID_PREFIX = "booking_idemp_id_"
        private const val KEY_SIG_PREFIX = "booking_idemp_sig_"

        fun computeSignature(
            categoryId: String,
            serviceTitle: String,
            fullAddress: String,
            budgetRs: Int,
            dispatchMode: String,
            bookingType: String = "custom_quote",
            smartBookingMaxRs: Int? = null,
            requestedDateIso: String? = null,
            preferredTimeWindow: String? = null,
            preferredSchedule: String? = null,
            scheduleFlexibility: String? = null,
            urgency: String? = null,
            cityArea: String? = null,
            assetName: String? = null,
            smartBookingStrategy: String? = null,
            smartBookingMinRating: Double? = null
        ): String {
            val raw = listOf(
                categoryId.trim().lowercase(),
                serviceTitle.trim().lowercase(),
                fullAddress.trim().lowercase(),
                budgetRs.toString(),
                dispatchMode.trim().lowercase(),
                bookingType.trim().lowercase(),
                smartBookingMaxRs?.toString().orEmpty(),
                requestedDateIso?.trim()?.lowercase().orEmpty(),
                preferredTimeWindow?.trim()?.lowercase().orEmpty(),
                preferredSchedule?.trim()?.lowercase().orEmpty(),
                scheduleFlexibility?.trim()?.lowercase().orEmpty(),
                urgency?.trim()?.lowercase().orEmpty(),
                cityArea?.trim()?.lowercase().orEmpty(),
                assetName?.trim()?.lowercase().orEmpty(),
                smartBookingStrategy?.trim()?.lowercase().orEmpty(),
                smartBookingMinRating?.toString().orEmpty()
            ).joinToString("|")
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun isRetryableSubmissionFailure(throwable: Throwable?): Boolean {
            if (throwable is BookingHttpException) {
                val code = throwable.statusCode
                if (code in 400..499 && code != 408 && code != 429) {
                    return false
                }
            }
            return true
        }
    }

    fun resolveOrCreateKey(userId: String?, signature: String): String = synchronized(lock) {
        val scope = userId?.takeIf { it.isNotBlank() } ?: "anon"
        val existingId = store.getString("$KEY_ID_PREFIX$scope")
        val existingSig = store.getString("$KEY_SIG_PREFIX$scope")
        if (!existingId.isNullOrBlank() && existingSig == signature) {
            return existingId
        }
        val fresh = uuidGenerator()
        store.putString("$KEY_ID_PREFIX$scope", fresh)
        store.putString("$KEY_SIG_PREFIX$scope", signature)
        return fresh
    }

    fun peekPendingSubmission(userId: String?): PendingBookingSubmission? = synchronized(lock) {
        val scope = userId?.takeIf { it.isNotBlank() } ?: "anon"
        val id = store.getString("$KEY_ID_PREFIX$scope")?.takeIf { it.isNotBlank() } ?: return null
        val sig = store.getString("$KEY_SIG_PREFIX$scope").orEmpty()
        return PendingBookingSubmission(clientRequestId = id, signature = sig)
    }

    fun clearKey(userId: String?) = synchronized(lock) {
        val scope = userId?.takeIf { it.isNotBlank() } ?: "anon"
        store.remove("$KEY_ID_PREFIX$scope")
        store.remove("$KEY_SIG_PREFIX$scope")
    }
}
