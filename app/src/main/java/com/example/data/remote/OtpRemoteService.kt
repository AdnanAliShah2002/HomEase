package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class OtpSendResult(
    val challengeId: String,
    val expiresInSeconds: Int = 300,
    val cooldownSeconds: Int = 45,
    val maskedPhone: String? = null
)

data class OtpVerifyResult(
    val isNewUser: Boolean,
    val userId: String? = null,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val phone: String? = null
)

class OtpRemoteService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co"
        const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im5zcXJmYWd5bGJxcndsYnZuc3VnIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzI5NTY4NTIsImV4cCI6MjA4ODUzMjg1Mn0.qNnOe8xR6ehutINqCGVK7tfHLBh14tBWgbhFeHvFa40"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun normalizePhone(phone: String): String {
            val digits = phone.filter { it.isDigit() }
            if (digits.isEmpty()) return ""
            val nationalNumber = when {
                digits.startsWith("920") -> digits.removePrefix("920")
                digits.startsWith("92") -> digits.removePrefix("92")
                digits.startsWith("0") -> digits.removePrefix("0")
                else -> digits
            }
            return "+92$nationalNumber"
        }

        fun isValidPakistanOrE164(phoneE164: String): Boolean {
            return Regex("^\\+923\\d{9}$").matches(phoneE164) ||
                Regex("^\\+[1-9]\\d{7,14}$").matches(phoneE164)
        }

        fun sanitizeFriendlyOtpSendError(statusCode: Int, bodyString: String): String {
            val serverMsg = extractErrorMessage(bodyString)
            if (statusCode == 429) {
                return serverMsg?.takeIf { !containsProviderInternals(it) }
                    ?: "Please wait a moment before requesting another WhatsApp verification code."
            }
            if (statusCode == 422 || statusCode == 400) {
                return serverMsg?.takeIf { !containsProviderInternals(it) }
                    ?: "Please check your Pakistani mobile number (+92 3XX XXXXXXX) and try again."
            }
            if (statusCode >= 500) {
                return "WhatsApp verification is temporarily unavailable. Please try again shortly."
            }
            return serverMsg?.takeIf { !containsProviderInternals(it) }
                ?: "Could not send WhatsApp verification code. Please try again."
        }

        fun sanitizeFriendlyOtpVerifyError(statusCode: Int, bodyString: String): String {
            val serverMsg = extractErrorMessage(bodyString)
            if (statusCode == 429) {
                return serverMsg?.takeIf { !containsProviderInternals(it) }
                    ?: "Too many incorrect attempts. Please request a new WhatsApp code."
            }
            if (statusCode >= 500) {
                return "Verification is temporarily unavailable. Please try again shortly."
            }
            if (serverMsg != null && !containsProviderInternals(serverMsg)) {
                return serverMsg
            }
            return if (statusCode == 400 || statusCode == 401 || statusCode == 403) {
                "Incorrect or expired 6-digit WhatsApp verification code. Please check and try again."
            } else {
                "Could not verify code right now. Please try again."
            }
        }

        private fun extractErrorMessage(bodyString: String): String? {
            if (bodyString.isBlank()) return null
            return try {
                val json = JSONObject(bodyString)
                listOf("error", "message", "msg")
                    .firstNotNullOfOrNull { key ->
                        json.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
                    }
            } catch (_: Exception) {
                null
            }
        }

        private fun containsProviderInternals(msg: String): Boolean {
            val lower = msg.lowercase()
            return lower.contains("otpcom") ||
                lower.contains("otp_live") ||
                lower.contains("otp_test") ||
                lower.contains("api.otp.com") ||
                lower.contains("service_role") ||
                lower.contains("postgres")
        }
    }

    /**
     * Initiates a WhatsApp OTP verification challenge via `/functions/v1/send-otp` (backed by OTP.com).
     * Returns only the server-issued `challengeId` and window metadata (never the code or provider OTP ID).
     */
    suspend fun sendOtp(
        phone: String,
        locale: String = "en",
        deviceId: String? = null
    ): Result<OtpSendResult> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = normalizePhone(phone)
            if (!isValidPakistanOrE164(formattedPhone)) {
                return@withContext Result.failure(
                    IOException("Please enter a valid Pakistani mobile number (+92 3XX XXXXXXX).")
                )
            }
            val payload = JSONObject().apply {
                put("phone", formattedPhone)
                put("locale", if (locale.equals("ur", ignoreCase = true)) "ur" else "en")
                if (!deviceId.isNullOrBlank()) {
                    put("device_id", deviceId)
                }
            }.toString()

            val request = Request.Builder()
                .url("$SUPABASE_URL/functions/v1/send-otp")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $SUPABASE_ANON_KEY")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = try { JSONObject(bodyString) } catch (_: Exception) { JSONObject() }
                    val challengeId = json.optString("challengeId", "").trim()
                    if (json.optBoolean("success", false) && challengeId.isNotBlank()) {
                        Result.success(
                            OtpSendResult(
                                challengeId = challengeId,
                                expiresInSeconds = json.optInt("expiresInSeconds", 300),
                                cooldownSeconds = json.optInt("cooldownSeconds", 45),
                                maskedPhone = json.optString("maskedPhone", "").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    } else {
                        Result.failure(IOException(sanitizeFriendlyOtpSendError(response.code, bodyString)))
                    }
                } else {
                    Result.failure(IOException(sanitizeFriendlyOtpSendError(response.code, bodyString)))
                }
            }
        } catch (e: IOException) {
            Result.failure(IOException("Network error while sending WhatsApp code. Please check your connection.", e))
        } catch (e: Exception) {
            Result.failure(IOException("Could not send WhatsApp verification code. Please try again.", e))
        }
    }

    /**
     * Verifies the 6-digit OTP against `/functions/v1/verify-otp` for the server-issued `challengeId`.
     * Returns genuine Supabase access + refresh tokens on success.
     */
    suspend fun verifyOtp(
        phone: String,
        code: String,
        challengeId: String
    ): Result<OtpVerifyResult> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = normalizePhone(phone)
            val cleanCode = code.filter { it.isDigit() }
            if (challengeId.isBlank()) {
                return@withContext Result.failure(
                    IOException("Your verification session expired. Please request a new WhatsApp code.")
                )
            }
            if (cleanCode.length !in 4..8) {
                return@withContext Result.failure(IOException("Please enter the 6-digit WhatsApp verification code."))
            }

            val payload = JSONObject().apply {
                put("challengeId", challengeId)
                put("phone", formattedPhone)
                put("code", cleanCode)
            }.toString()

            val request = Request.Builder()
                .url("$SUPABASE_URL/functions/v1/verify-otp")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $SUPABASE_ANON_KEY")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(sanitizeFriendlyOtpVerifyError(response.code, bodyString)))
                }

                val json = JSONObject(bodyString)
                if (!json.optBoolean("success", false)) {
                    return@withContext Result.failure(IOException(sanitizeFriendlyOtpVerifyError(response.code, bodyString)))
                }

                val userId = json.optString("userId", "").takeIf { it.isNotBlank() && it != "null" }
                val accessToken = json.optString("accessToken", "").takeIf { it.isNotBlank() && it != "null" }
                val refreshToken = when {
                    json.has("refreshToken") && !json.isNull("refreshToken") -> json.optString("refreshToken")
                    json.has("refresh_token") && !json.isNull("refresh_token") -> json.optString("refresh_token")
                    else -> null
                }?.takeIf { it.isNotBlank() && it != "null" }

                if (userId == null || accessToken == null || refreshToken == null) {
                    return@withContext Result.failure(
                        IOException("Authentication succeeded but session was incomplete. Please try again.")
                    )
                }

                Result.success(
                    OtpVerifyResult(
                        isNewUser = json.optBoolean("isNewUser", true),
                        userId = userId,
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        phone = json.optString("phone", formattedPhone).takeIf { it.isNotBlank() && it != "null" }
                            ?: formattedPhone
                    )
                )
            }
        } catch (e: IOException) {
            Result.failure(IOException("Network error during verification. Please check your connection and try again.", e))
        } catch (e: Exception) {
            Result.failure(IOException("Verification failed. Please try again.", e))
        }
    }
}
