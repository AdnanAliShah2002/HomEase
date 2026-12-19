package com.example.data.remote

import android.app.Activity
import android.content.Context
import com.example.BuildConfig
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthMissingActivityForRecaptchaException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class PhoneAuthStartResult {
    data class CodeSent(
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken
    ) : PhoneAuthStartResult()

    data class AutoVerified(val credential: PhoneAuthCredential) : PhoneAuthStartResult()

    data class Failed(val message: String) : PhoneAuthStartResult()
}

/**
 * Handles Firebase Phone Auth (SMS OTP) and exchanges the verified Firebase ID Token
 * for a genuine Supabase Auth session (ES256 JWT + refresh token) via the
 * `firebase-auth-exchange` Supabase Edge Function so all Supabase RLS policies work seamlessly.
 */
class FirebasePhoneAuthService(
    private val context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val TAG = "FirebasePhoneAuth"
        private const val EXCHANGE_URL = "${HomEaseSupabaseClient.SUPABASE_URL}/functions/v1/firebase-auth-exchange"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private fun isPlayStoreInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo("com.android.vending", 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun getFirebaseAuthOrNull(): FirebaseAuth? {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            if (FirebaseApp.getApps(context).isEmpty()) {
                null
            } else {
                FirebaseAuth.getInstance().apply {
                    // Official Firebase testing mode for emulators lacking Google Play Store / Chrome
                    // (e.g. Genymotion Free with Qwant Browser, which fails intent://firebase.auth/ callbacks).
                    // Firebase servers strictly restrict this mode to whitelisted Firebase Console test numbers.
                    if (BuildConfig.DEBUG && !isPlayStoreInstalled()) {
                        firebaseAuthSettings.setAppVerificationDisabledForTesting(true)
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "FirebaseAuth unavailable: ${e.message}")
            null
        }
    }

    fun signOut() {
        try {
            getFirebaseAuthOrNull()?.signOut()
        } catch (_: Exception) {}
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { e ->
            if (cont.isActive) cont.resumeWithException(e)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }

    private fun mapFirebaseError(e: Exception): String {
        val rawMsg = e.message.orEmpty()
        return when {
            e is FirebaseAuthInvalidCredentialsException -> {
                val errCode = e.errorCode
                when {
                    errCode == "ERROR_INVALID_VERIFICATION_CODE" ||
                        rawMsg.contains("verification code", ignoreCase = true) ||
                        rawMsg.contains("invalid code", ignoreCase = true) ->
                        "Incorrect 6-digit verification code. Please check the SMS and try again."
                    errCode == "ERROR_SESSION_EXPIRED" ||
                        rawMsg.contains("expired", ignoreCase = true) ->
                        "Verification code expired. Please request a new SMS code."
                    else ->
                        "Invalid phone number format. Please check your +92 number."
                }
            }
            e is FirebaseTooManyRequestsException ->
                "Too many SMS attempts. Please wait a few minutes or use a Firebase test phone number."
            e is FirebaseAuthMissingActivityForRecaptchaException ->
                "Unable to complete verification challenge. Please try again."
            rawMsg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ->
                "Firebase SMS requires a configured test phone number (Spark plan) or Blaze billing for real SMS."
            rawMsg.contains("MISSING_CLIENT_IDENTIFIER", ignoreCase = true) ->
                "On emulators without Google Play Store, use a Firebase Console test number (e.g. +92 332 5973916 -> 123456). Real SMS requires a device with Google Play Services."
            rawMsg.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ||
                rawMsg.contains("SHA", ignoreCase = true) ->
                "App SHA-1/SHA-256 fingerprint is not registered in Firebase Console for com.fyntryx.homease."
            rawMsg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ->
                "Phone Sign-In is not enabled yet in Firebase Console → Authentication → Sign-in method."
            rawMsg.isNotBlank() -> rawMsg
            else -> "Failed to send SMS verification code. Please try again."
        }
    }

    /**
     * Initiates Firebase Phone Auth SMS verification.
     * Supports both manual 6-digit OTP entry and Android instant / auto-retrieval verification.
     */
    suspend fun startPhoneVerification(
        activity: Activity,
        phone: String,
        forceResendingToken: PhoneAuthProvider.ForceResendingToken? = null,
        onLateAutoVerified: ((PhoneAuthCredential) -> Unit)? = null
    ): PhoneAuthStartResult = withContext(Dispatchers.Main) {
        val auth = getFirebaseAuthOrNull()
            ?: return@withContext PhoneAuthStartResult.Failed(
                "Firebase is not configured yet. Add google-services.json into app/ and enable Phone Auth in Firebase Console."
            )

        val formattedPhone = OtpRemoteService.normalizePhone(phone)

        suspendCancellableCoroutine<PhoneAuthStartResult> { cont ->
            val settled = AtomicBoolean(false)

            val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
                override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                    android.util.Log.i(TAG, "Phone verification auto-completed for $formattedPhone")
                    if (settled.compareAndSet(false, true)) {
                        if (cont.isActive) cont.resume(PhoneAuthStartResult.AutoVerified(credential))
                    } else {
                        // CodeSent already transitioned UI to OTP screen; trigger auto-verify seamlessly
                        onLateAutoVerified?.invoke(credential)
                    }
                }

                override fun onVerificationFailed(e: FirebaseException) {
                    android.util.Log.e(TAG, "Phone verification failed: ${e.message}", e)
                    if (settled.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(PhoneAuthStartResult.Failed(mapFirebaseError(e)))
                    }
                }

                override fun onCodeSent(
                    verificationId: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    android.util.Log.i(TAG, "SMS OTP code sent for $formattedPhone")
                    if (settled.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(PhoneAuthStartResult.CodeSent(verificationId, token))
                    }
                }
            }

            try {
                val builder = PhoneAuthOptions.newBuilder(auth)
                    .setPhoneNumber(formattedPhone)
                    .setTimeout(60L, TimeUnit.SECONDS)
                    .setActivity(activity)
                    .setCallbacks(callbacks)

                if (forceResendingToken != null) {
                    builder.setForceResendingToken(forceResendingToken)
                }

                PhoneAuthProvider.verifyPhoneNumber(builder.build())
            } catch (e: Exception) {
                android.util.Log.e(TAG, "verifyPhoneNumber threw exception", e)
                if (settled.compareAndSet(false, true) && cont.isActive) {
                    cont.resume(PhoneAuthStartResult.Failed(mapFirebaseError(e)))
                }
            }
        }
    }

    /**
     * Verifies a 6-digit SMS OTP code with Firebase Auth, obtains a Firebase ID Token,
     * and exchanges it for a Supabase Auth session.
     */
    suspend fun signInWithCodeAndExchange(
        verificationId: String,
        code: String,
        phone: String
    ): Result<OtpVerifyResult> {
        val cleanCode = code.trim()
        if (cleanCode.length != 6) {
            return Result.failure(IOException("Please enter the 6-digit verification code."))
        }
        val credential = PhoneAuthProvider.getCredential(verificationId, cleanCode)
        return signInWithCredentialAndExchange(credential, phone)
    }

    /**
     * Signs into Firebase Auth using a PhoneAuthCredential (from manual OTP or auto-retrieval)
     * and exchanges the resulting Firebase ID Token for a real Supabase Auth session.
     */
    suspend fun signInWithCredentialAndExchange(
        credential: PhoneAuthCredential,
        phone: String
    ): Result<OtpVerifyResult> = withContext(Dispatchers.IO) {
        val auth = getFirebaseAuthOrNull()
            ?: return@withContext Result.failure(
                IOException("Firebase is not configured yet. Add google-services.json into app/.")
            )

        try {
            val authResult = auth.signInWithCredential(credential).awaitResult()
            val firebaseUser = authResult.user
                ?: return@withContext Result.failure(IOException("Firebase sign-in returned no user."))

            val tokenResult = firebaseUser.getIdToken(true).awaitResult()
            val idToken = tokenResult.token
                ?: return@withContext Result.failure(IOException("Could not obtain Firebase ID token."))

            val resolvedPhone = firebaseUser.phoneNumber?.takeIf { it.isNotBlank() }
                ?: OtpRemoteService.normalizePhone(phone)

            exchangeFirebaseTokenForSupabaseSession(idToken, resolvedPhone)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Firebase credential sign-in failed: ${e.message}", e)
            Result.failure(IOException(mapFirebaseError(e), e))
        }
    }

    /**
     * Calls the `firebase-auth-exchange` Supabase Edge Function to verify the Firebase ID Token
     * and mint a native Supabase Auth session (accessToken + refreshToken + userId).
     */
    private suspend fun exchangeFirebaseTokenForSupabaseSession(
        firebaseIdToken: String,
        phone: String
    ): Result<OtpVerifyResult> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("idToken", firebaseIdToken)
                put("phone", OtpRemoteService.normalizePhone(phone))
            }.toString()

            val request = Request.Builder()
                .url(EXCHANGE_URL)
                .addHeader("apikey", HomEaseSupabaseClient.SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer ${HomEaseSupabaseClient.SUPABASE_ANON_KEY}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyString)
                    if (json.optBoolean("success", false)) {
                        val isNewUser = json.optBoolean("isNewUser", true)
                        val userId = json.optString("userId").takeIf { it.isNotBlank() && it != "null" }
                        val accessToken = json.optString("accessToken").takeIf { it.isNotBlank() && it != "null" }
                        val refreshToken = when {
                            json.has("refreshToken") && !json.isNull("refreshToken") -> json.optString("refreshToken")
                            json.has("refresh_token") && !json.isNull("refresh_token") -> json.optString("refresh_token")
                            else -> null
                        }?.takeIf { it.isNotBlank() && it != "null" }

                        if (accessToken.isNullOrBlank() || userId.isNullOrBlank()) {
                            return@withContext Result.failure(
                                IOException("Supabase session exchange returned incomplete session data.")
                            )
                        }

                        return@withContext Result.success(
                            OtpVerifyResult(
                                isNewUser = isNewUser,
                                userId = userId,
                                accessToken = accessToken,
                                refreshToken = refreshToken,
                                phone = json.optString("phone", OtpRemoteService.normalizePhone(phone))
                            )
                        )
                    } else {
                        val errMsg = json.optString("error", "Failed to create Supabase session.")
                        return@withContext Result.failure(IOException(errMsg))
                    }
                }

                if (response.code == 404) {
                    return@withContext Result.failure(
                        IOException("Supabase function 'firebase-auth-exchange' is not deployed yet.")
                    )
                }

                val errMsg = try {
                    val json = JSONObject(bodyString)
                    json.optString("error", json.optString("message", "Session exchange failed (HTTP ${response.code})"))
                } catch (_: Exception) {
                    "Session exchange failed (HTTP ${response.code}): $bodyString"
                }
                Result.failure(IOException(errMsg))
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Supabase token exchange error: ${e.message}", e)
            Result.failure(IOException("Could not complete sign-in with server: ${e.message}", e))
        }
    }
}
