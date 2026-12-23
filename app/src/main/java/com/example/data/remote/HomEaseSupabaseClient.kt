package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.data.db.UserEntity
import com.example.data.model.CallLog
import com.example.data.model.JobMessage
import com.example.data.model.MobileAppTheme
import com.example.data.model.ProviderLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * HomEase Supabase Client
 * 
 * SECURITY MANDATE:
 * 1. Initialized strictly with the ANON KEY (SUPABASE_ANON_KEY).
 * 2. The SERVICE ROLE KEY is NEVER included or used in client code.
 * 3. All direct table reads and writes authenticate using the logged-in user's
 *    session (Bearer <user_access_token>).
 * 4. RLS policies on the database enforce row-level scoping for:
 *    - `users`: Customers can only read/write their own profile row (auth.uid() = id)
 *    - `service_providers`: Providers can only read/write their own profile (auth.uid() = id)
 *    - `public_provider_profiles`: Safe view exposing ONLY name, photo, categories, rating, bio for browsing
 *    - `jobs`: Customers only see their own jobs; providers see assigned or matching category jobs
 *    - `job_ratings`: Only customer who ordered the job can rate; ratings scoped to participants
 *    - `otp_codes`: Zero client policies, blocked for all client queries
 */
data class SupabaseSession(
    val userId: String,
    val phone: String,
    val accessToken: String,
    val role: String = "customer",
    val refreshToken: String? = null
)

data class NotificationDispatchResult(
    val success: Boolean,
    val eligibleProviders: Int = 0,
    val dispatchedCount: Int = 0,
    val deduplicated: Boolean = false
)

class SessionExpiredException(
    message: String = "Your session has expired. Please sign in again."
) : IOException(message)

data class PublicProviderProfile(
    val id: String,
    val fullName: String,
    val profilePhotoUrl: String?,
    val serviceCategories: List<String>,
    val avgRating: Double,
    val totalJobs: Int,
    val bio: String?,
    val businessName: String?
)

class HomEaseSupabaseClient(
    private val context: Context? = null,
    httpClientOverride: OkHttpClient? = null,
    initialSession: SupabaseSession? = null
) {

    companion object {
        const val SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co"
        const val SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6Im5zcXJmYWd5bGJxcndsYnZuc3VnIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NzI5NTY4NTIsImV4cCI6MjA4ODUzMjg1Mn0.qNnOe8xR6ehutINqCGVK7tfHLBh14tBWgbhFeHvFa40"
        const val STORAGE_BUCKET = "provider-documents"

        private const val PREFS_NAME = "homease_supabase_session"
        private const val KEY_USER_ID = "session_user_id"
        private const val KEY_PHONE = "session_phone"
        private const val KEY_ACCESS_TOKEN = "session_access_token"
        private const val KEY_REFRESH_TOKEN = "session_refresh_token"
        private const val KEY_ROLE = "session_role"
        private const val OTP_PREFS_NAME = "homease_otp_prefs"
        private const val KEY_DEVICE_ID = "otp_device_id"
        private const val KEY_CHALLENGE_ID = "pending_otp_challenge_id"
        private const val KEY_CHALLENGE_PHONE = "pending_otp_challenge_phone"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()

        @Volatile
        private var instance: HomEaseSupabaseClient? = null

        fun getInstance(context: Context): HomEaseSupabaseClient {
            return instance ?: synchronized(this) {
                instance ?: HomEaseSupabaseClient(context.applicationContext).also { instance = it }
            }
        }

        fun isGenuineFcmToken(token: String?): Boolean {
            val clean = token?.trim().orEmpty()
            return clean.length >= 20 &&
                !clean.startsWith("dev_token_", ignoreCase = true) &&
                !clean.any { it.isWhitespace() }
        }
    }

    @Volatile
    private var serverTimeOffsetSecs: Long = 0L

    private fun updateServerTimeOffset(dateHeader: String?) {
        if (dateHeader.isNullOrBlank()) return
        try {
            // Parses RFC 1123 HTTP Date header e.g. "Sun, 27 Sep 2026 15:35:21 GMT"
            val format = java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", java.util.Locale.US)
            val parsedDate = format.parse(dateHeader.trim())
            if (parsedDate != null) {
                val serverSecs = parsedDate.time / 1000
                val localSecs = System.currentTimeMillis() / 1000
                serverTimeOffsetSecs = serverSecs - localSecs
            }
        } catch (_: Exception) {}
    }

    private val client: OkHttpClient = httpClientOverride ?: OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            updateServerTimeOffset(response.header("Date"))
            response
        }
        .build()

    val realtime: RealtimeClient by lazy {
        RealtimeClient(
            client = client,
            supabaseUrl = SUPABASE_URL,
            anonKey = SUPABASE_ANON_KEY,
            getLatestLocationFallback = { jobId -> getProviderLocation(jobId) },
            getLatestMessagesFallback = { jobId -> getJobMessages(jobId) },
            accessTokenProvider = { getSession()?.accessToken?.takeIf { isUserAccessTokenValid(it) } }
        )
    }

    private var inMemorySession: SupabaseSession? = initialSession
    private val refreshMutex = Mutex()

    private val _sessionExpiredEvent = MutableStateFlow<String?>(null)
    val sessionExpiredEvent: StateFlow<String?> = _sessionExpiredEvent.asStateFlow()

    fun acknowledgeSessionExpired() {
        _sessionExpiredEvent.value = null
    }

    init {
        loadSessionFromPrefs()
    }

    // ========================================================================
    // Session Management
    // ========================================================================

    @Synchronized
    fun setSession(session: SupabaseSession) {
        inMemorySession = session
        persistSession(session)
        _sessionExpiredEvent.value = null
    }

    @Synchronized
    fun getSession(): SupabaseSession? {
        if (inMemorySession == null || inMemorySession?.accessToken.isNullOrBlank()) {
            loadSessionFromPrefs()
        }
        return inMemorySession
    }

    private val otpRemoteService: OtpRemoteService by lazy { OtpRemoteService(client) }

    @Volatile
    private var pendingOtpChallengeId: String? = null

    @Volatile
    private var pendingOtpPhone: String? = null

    private fun getOrCreateOtpDeviceId(): String {
        val prefs = context?.getSharedPreferences(OTP_PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs?.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
        if (existing != null) return existing
        val generated = java.util.UUID.randomUUID().toString()
        prefs?.edit()?.putString(KEY_DEVICE_ID, generated)?.apply()
        return generated
    }

    private fun savePendingOtpChallenge(phoneE164: String, challengeId: String) {
        pendingOtpPhone = phoneE164
        pendingOtpChallengeId = challengeId
        context?.getSharedPreferences(OTP_PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.putString(KEY_CHALLENGE_PHONE, phoneE164)
            ?.putString(KEY_CHALLENGE_ID, challengeId)
            ?.apply()
    }

    private fun loadPendingOtpChallengeId(phoneE164: String): String? {
        if (pendingOtpPhone == phoneE164 && !pendingOtpChallengeId.isNullOrBlank()) {
            return pendingOtpChallengeId
        }
        val prefs = context?.getSharedPreferences(OTP_PREFS_NAME, Context.MODE_PRIVATE) ?: return null
        val savedPhone = prefs.getString(KEY_CHALLENGE_PHONE, null)
        val savedId = prefs.getString(KEY_CHALLENGE_ID, null)
        return if (savedPhone == phoneE164 && !savedId.isNullOrBlank()) savedId else null
    }

    fun clearPendingOtpChallenge() {
        pendingOtpPhone = null
        pendingOtpChallengeId = null
        context?.getSharedPreferences(OTP_PREFS_NAME, Context.MODE_PRIVATE)?.edit()
            ?.remove(KEY_CHALLENGE_PHONE)
            ?.remove(KEY_CHALLENGE_ID)
            ?.apply()
    }

    @Synchronized
    fun clearSession() {
        inMemorySession = null
        clearPendingOtpChallenge()
        val prefs = getPreferences() ?: return
        prefs.edit().clear().apply()
    }

    fun isAuthenticated(): Boolean {
        val session = getSession() ?: return false
        return (session.accessToken.isNotBlank() && session.accessToken != SUPABASE_ANON_KEY) ||
            !session.refreshToken.isNullOrBlank()
    }

    private fun getPreferences(): SharedPreferences? {
        return context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun persistSession(session: SupabaseSession) {
        val prefs = getPreferences() ?: return
        prefs.edit()
            .putString(KEY_USER_ID, session.userId)
            .putString(KEY_PHONE, session.phone)
            .putString(KEY_ACCESS_TOKEN, session.accessToken)
            .putString(KEY_REFRESH_TOKEN, session.refreshToken)
            .putString(KEY_ROLE, session.role)
            .apply()
    }

    private fun loadSessionFromPrefs() {
        val prefs = getPreferences() ?: return
        val userId = prefs.getString(KEY_USER_ID, null)
        val phone = prefs.getString(KEY_PHONE, null)
        val token = prefs.getString(KEY_ACCESS_TOKEN, null)
        val refreshToken = prefs.getString(KEY_REFRESH_TOKEN, null)
        val role = prefs.getString(KEY_ROLE, "customer") ?: "customer"

        if (!userId.isNullOrBlank() && !phone.isNullOrBlank() && (!token.isNullOrBlank() || !refreshToken.isNullOrBlank())) {
            inMemorySession = SupabaseSession(
                userId = userId,
                phone = phone,
                accessToken = token.orEmpty(),
                role = role,
                refreshToken = refreshToken
            )
        }
    }

    private fun isPermanentRefreshFailure(statusCode: Int, responseBody: String): Boolean {
        if (statusCode == 429 || statusCode >= 500) return false
        val lower = responseBody.lowercase()
        return statusCode == 400 ||
            statusCode == 401 ||
            lower.contains("refresh_token_already_used") ||
            lower.contains("refresh_token_not_found") ||
            lower.contains("invalid_grant") ||
            lower.contains("invalid refresh token") ||
            lower.contains("session_not_found") ||
            lower.contains("user_banned")
    }

    private fun handlePermanentSessionExpiration(reason: String) {
        android.util.Log.w("HomEaseSupabaseClient", "Session permanently expired ($reason); clearing local auth session")
        clearSession()
        _sessionExpiredEvent.value = "Your session has expired. Please sign in again."
    }

    /**
     * Serializes token refresh calls with a Mutex so concurrent coroutines never send the
     * same rotated refresh token twice (which triggers Supabase refresh-token reuse revocation).
     */
    suspend fun refreshSession(failedAccessToken: String? = null): Result<SupabaseSession> = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val current = getSession()
                ?: return@withContext Result.failure(SessionExpiredException("Your session has expired. Please sign in again."))

            // Double-check after acquiring lock: another coroutine may have already refreshed the token.
            if (isUserAccessTokenValid(current.accessToken) && current.accessToken != failedAccessToken) {
                return@withContext Result.success(current)
            }

            val refreshToken = current.refreshToken
            if (refreshToken.isNullOrBlank()) {
                handlePermanentSessionExpiration("no refresh token stored")
                return@withContext Result.failure(SessionExpiredException("Your session has expired. Please sign in again."))
            }

            try {
                val url = "$SUPABASE_URL/auth/v1/token?grant_type=refresh_token"
                val payload = JSONObject().apply {
                    put("refresh_token", refreshToken)
                }
                val request = Request.Builder()
                    .url(url)
                    .addHeader("apikey", SUPABASE_ANON_KEY)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(body)
                        val newAccessToken = json.getString("access_token")
                        val newRefreshToken = json.optString("refresh_token", refreshToken)
                        val newSession = current.copy(
                            accessToken = newAccessToken,
                            refreshToken = newRefreshToken
                        )
                        setSession(newSession)
                        android.util.Log.i("HomEaseSupabaseClient", "Successfully refreshed Supabase session token")
                        Result.success(newSession)
                    } else {
                        android.util.Log.e("HomEaseSupabaseClient", "Token refresh failed (HTTP ${response.code}): $body")
                        if (isPermanentRefreshFailure(response.code, body)) {
                            handlePermanentSessionExpiration("HTTP ${response.code}: $body")
                            Result.failure(SessionExpiredException("Your session has expired. Please sign in again."))
                        } else {
                            Result.failure(IOException("Failed to refresh token (HTTP ${response.code}): $body"))
                        }
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("HomEaseSupabaseClient", "Token refresh network error (keeping session): ${e.message}")
                Result.failure(e)
            }
        }
    }

    fun isUserAccessTokenValid(token: String?): Boolean {
        if (token.isNullOrBlank() || token == SUPABASE_ANON_KEY) return false
        return isTokenValid(token)
    }

    fun isTokenValid(token: String?): Boolean {
        if (token.isNullOrBlank()) return false
        if (token == SUPABASE_ANON_KEY) return true
        val parts = token.split(".")
        if (parts.size != 3) return false
        return try {
            val payloadBytes = android.util.Base64.decode(
                parts[1],
                android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING or android.util.Base64.DEFAULT
            )
            val payloadJson = JSONObject(String(payloadBytes, Charsets.UTF_8))
            val exp = payloadJson.optLong("exp", 0L)
            if (exp == 0L) return true
            val nowSecs = (System.currentTimeMillis() / 1000) + serverTimeOffsetSecs
            nowSecs < (exp - 30) // Buffer 30 seconds
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun clearInvalidToken(purgeRefresh: Boolean = false) {
        val prefs = getPreferences() ?: return
        val editor = prefs.edit().remove(KEY_ACCESS_TOKEN)
        if (purgeRefresh) {
            editor.remove(KEY_REFRESH_TOKEN)
        }
        editor.apply()
        inMemorySession = if (purgeRefresh) null else inMemorySession?.copy(accessToken = "")
    }

    private fun buildHeaders(bearerToken: String): Map<String, String> = mapOf(
        "apikey" to SUPABASE_ANON_KEY,
        "Authorization" to "Bearer $bearerToken",
        "Content-Type" to "application/json"
    )

    /**
     * Builds HTTP headers using:
     * - apikey: Anon key (public client identifier)
     * - Authorization: Bearer <user_access_token> when authenticated and valid, or Bearer <anonKey> for unauthenticated/guest calls.
     * 
     * SERVICE ROLE KEY IS NEVER USED HERE.
     */
    fun getAuthHeaders(forceAnon: Boolean = false): Map<String, String> {
        val sessionToken = getSession()?.accessToken
        val token = if (!forceAnon && isUserAccessTokenValid(sessionToken)) {
            sessionToken!!
        } else {
            val hasRefresh = !getSession()?.refreshToken.isNullOrBlank()
            if (!sessionToken.isNullOrBlank() && sessionToken != SUPABASE_ANON_KEY && !isTokenValid(sessionToken)) {
                android.util.Log.w("HomEaseSupabaseClient", "Session token expired; hasRefreshToken=$hasRefresh")
                if (!hasRefresh) {
                    clearInvalidToken(purgeRefresh = true)
                }
            }
            SUPABASE_ANON_KEY
        }

        return buildHeaders(token)
    }

    /**
     * Suspend version of getAuthHeaders that proactively refreshes an expired access token
     * using the saved refresh token if available before issuing the request.
     * Falls back to anon key only for guest / read-tolerant endpoints.
     */
    suspend fun getValidAuthHeaders(forceAnon: Boolean = false): Map<String, String> {
        if (forceAnon) return getAuthHeaders(forceAnon = true)
        val session = getSession()
        val currentToken = session?.accessToken
        if (isUserAccessTokenValid(currentToken)) {
            return buildHeaders(currentToken!!)
        }
        if (session != null && (!session.refreshToken.isNullOrBlank() || !currentToken.isNullOrBlank())) {
            val refreshed = refreshSession().getOrNull()
            if (refreshed != null && isUserAccessTokenValid(refreshed.accessToken)) {
                return buildHeaders(refreshed.accessToken)
            }
        }
        return getAuthHeaders(forceAnon = true)
    }

    /**
     * Strict authenticated header resolver for RLS-protected user writes.
     * NEVER silently falls back to SUPABASE_ANON_KEY when the user's session is expired or revoked.
     */
    suspend fun requireValidAuthHeaders(): Result<Map<String, String>> {
        val session = getSession()
            ?: return Result.failure(SessionExpiredException("Your session has expired. Please sign in again."))

        if (isUserAccessTokenValid(session.accessToken)) {
            return Result.success(buildHeaders(session.accessToken))
        }

        val refreshResult = refreshSession()
        if (refreshResult.isSuccess) {
            val refreshed = refreshResult.getOrThrow()
            if (refreshed.accessToken.isNotBlank() && refreshed.accessToken != SUPABASE_ANON_KEY) {
                return Result.success(buildHeaders(refreshed.accessToken))
            }
        }

        return Result.failure(
            refreshResult.exceptionOrNull()
                ?: SessionExpiredException("Your session has expired. Please sign in again.")
        )
    }

    /**
     * Executes an authenticated PostgREST/RPC request using a valid user JWT.
     * If the server responds with HTTP 401 (e.g. clock skew or newly expired token),
     * refreshes the session once (under Mutex) and retries automatically.
     */
    private suspend fun executeAuthenticated(
        buildRequest: (Map<String, String>) -> Request
    ): Result<okhttp3.Response> {
        val headersResult = requireValidAuthHeaders()
        if (headersResult.isFailure) {
            return Result.failure(headersResult.exceptionOrNull() ?: SessionExpiredException())
        }

        val initialHeaders = headersResult.getOrThrow()
        val usedToken = initialHeaders["Authorization"]?.removePrefix("Bearer ")
        var response = client.newCall(buildRequest(initialHeaders)).execute()

        if (response.code == 401) {
            val preview = try { response.peekBody(2048).string() } catch (_: Exception) { "" }
            val isAuthOrRls = preview.contains("JWT", ignoreCase = true) ||
                preview.contains("42501") ||
                preview.contains("PGRST301", ignoreCase = true) ||
                preview.contains("expired", ignoreCase = true) ||
                preview.isBlank()

            if (isAuthOrRls) {
                android.util.Log.i("HomEaseSupabaseClient", "Authenticated request got HTTP 401; refreshing session and retrying once")
                val refreshResult = refreshSession(failedAccessToken = usedToken)
                if (refreshResult.isSuccess) {
                    response.close()
                    val retryHeaders = buildHeaders(refreshResult.getOrThrow().accessToken)
                    response = client.newCall(buildRequest(retryHeaders)).execute()
                } else if (refreshResult.exceptionOrNull() is SessionExpiredException) {
                    response.close()
                    return Result.failure(refreshResult.exceptionOrNull()!!)
                }
            }
        }

        return Result.success(response)
    }

    // ========================================================================
    // 1. Users Table (Customers & User Profiles)
    // ========================================================================

    /**
     * Fetch user profile. RLS policy ("Users can view own profile") ensures that
     * a user can only read their own profile row matching auth.uid() = id.
     * If querying another user's ID, RLS returns empty list `[]`.
     */
    suspend fun getUserProfile(userId: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/users?id=eq.$userId&select=*"
            val execResult = executeAuthenticated { headers ->
                Request.Builder().url(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val array = JSONArray(bodyString)
                    Result.success(if (array.length() > 0) array.getJSONObject(0) else null)
                } else {
                    Result.failure(IOException("Failed to fetch user profile (HTTP ${response.code}): $bodyString"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Update user profile. RLS policy ("Users can update own profile") restricts
     * updates to the user's own row where auth.uid() = id.
     */
    suspend fun updateUserProfile(userId: String, updates: JSONObject): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/users?id=eq.$userId"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .patch(updates.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    val errorBody = response.body?.string().orEmpty()
                    Result.failure(IOException("Update rejected (HTTP ${response.code}): $errorBody"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // 2. Service Providers & Safe Public View
    // ========================================================================

    /**
     * Browsing approved providers uses the `public_provider_profiles` Postgres view.
     * This view exposes ONLY safe public fields (name, photo, categories, rating, bio, business name).
     * Sensitive fields such as CNIC number, CNIC photos, reference phone, and payout accounts
     * are NOT present in this view and cannot be accessed by customers.
     */
    suspend fun getPublicProviderProfiles(): Result<List<PublicProviderProfile>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/public_provider_profiles?select=*"
            val requestBuilder = Request.Builder().url(url)
            getAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val jsonArray = JSONArray(bodyString)
                val list = mutableListOf<PublicProviderProfile>()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    val categories = mutableListOf<String>()
                    val catArray = obj.optJSONArray("service_categories")
                    if (catArray != null) {
                        for (c in 0 until catArray.length()) {
                            categories.add(catArray.getString(c))
                        }
                    }
                    list.add(
                        PublicProviderProfile(
                            id = obj.optString("id"),
                            fullName = obj.optString("full_name"),
                            profilePhotoUrl = obj.optString("profile_photo_url").takeIf { it.isNotBlank() },
                            serviceCategories = categories,
                            avgRating = obj.optDouble("avg_rating", 0.0),
                            totalJobs = obj.optInt("total_jobs", 0),
                            bio = obj.optString("bio").takeIf { it.isNotBlank() },
                            businessName = obj.optString("business_name").takeIf { it.isNotBlank() }
                        )
                    )
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query public provider profiles (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider viewing their own profile row in `service_providers`.
     * RLS policy ("Providers can view own profile") allows access when auth.uid() = id.
     */
    suspend fun getProviderOwnProfile(providerId: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/service_providers?id=eq.$providerId&select=*"
            val execResult = executeAuthenticated { headers ->
                Request.Builder().url(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val array = JSONArray(bodyString)
                    Result.success(if (array.length() > 0) array.getJSONObject(0) else null)
                } else {
                    Result.failure(IOException("Failed to fetch provider profile (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun encodeQueryValue(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    private fun getPhoneFilterVariants(phone: String): String {
        val rawDigits = phone.filter { it.isDigit() }
        val nationalDigits = when {
            rawDigits.startsWith("920") -> rawDigits.removePrefix("920")
            rawDigits.startsWith("92") -> rawDigits.removePrefix("92")
            rawDigits.startsWith("0") -> rawDigits.removePrefix("0")
            else -> rawDigits
        }
        val formattedPlus = encodeQueryValue("+92$nationalDigits")
        val nationalZero = "0$nationalDigits"
        val intlNoPlus = "92$nationalDigits"
        return "phone.eq.$formattedPlus,phone.eq.$nationalZero,phone.eq.$intlNoPlus,phone.eq.$rawDigits"
    }

    /**
     * Looks up an existing service provider by phone number (supports local 03xx, international +923xx, etc.).
     */
    suspend fun getProviderByPhone(phone: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        if (phone.isBlank()) return@withContext Result.success(null)
        try {
            val phoneFilter = getPhoneFilterVariants(phone)
            val url = "$SUPABASE_URL/rest/v1/service_providers?or=($phoneFilter)&select=*&limit=1"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    Result.success(array.getJSONObject(0))
                } else {
                    Result.success(null)
                }
            } else {
                Result.failure(IOException("Failed to query provider by phone (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Looks up an existing user / customer by phone number.
     */
    suspend fun getUserByPhone(phone: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        if (phone.isBlank()) return@withContext Result.success(null)
        try {
            val phoneFilter = getPhoneFilterVariants(phone)
            val url = "$SUPABASE_URL/rest/v1/users?or=($phoneFilter)&select=*&limit=1"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    Result.success(array.getJSONObject(0))
                } else {
                    Result.success(null)
                }
            } else {
                Result.failure(IOException("Failed to query user by phone (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Recovers customer details (name and city) from their most recent job request if they previously posted a job.
     */
    suspend fun getCustomerLastJob(phone: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        if (phone.isBlank()) return@withContext Result.success(null)
        try {
            val rawDigits = phone.filter { it.isDigit() }
            val nationalDigits = when {
                rawDigits.startsWith("920") -> rawDigits.removePrefix("920")
                rawDigits.startsWith("92") -> rawDigits.removePrefix("92")
                rawDigits.startsWith("0") -> rawDigits.removePrefix("0")
                else -> rawDigits
            }
            val formattedPlus = encodeQueryValue("+92$nationalDigits")
            val nationalZero = "0$nationalDigits"
            val intlNoPlus = "92$nationalDigits"
            val filter = "customer_phone.eq.$formattedPlus,customer_phone.eq.$nationalZero,customer_phone.eq.$intlNoPlus,customer_phone.eq.$rawDigits"

            val url = "$SUPABASE_URL/rest/v1/jobs?or=($filter)&select=customer_name,city_area&order=created_at.desc&limit=1"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    Result.success(array.getJSONObject(0))
                } else {
                    Result.success(null)
                }
            } else {
                Result.failure(IOException("Failed to query jobs for customer (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Persists customer or user profile to Supabase `users` table so subsequent logins find them.
     */
    suspend fun upsertUser(user: UserEntity): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = if (user.phone.startsWith("+")) user.phone else "+${user.phone}"
            val currentUserId = getSession()?.userId?.takeIf { isValidUuid(it) }
                ?: return@withContext Result.failure(SessionExpiredException("Please sign in to save your profile."))

            val payload = JSONObject().apply {
                put("id", currentUserId)
                put("phone", formattedPhone)
                put("full_name", user.name)
                put("city", user.cityArea)
                put("role", user.role.lowercase())
            }

            val url = "$SUPABASE_URL/rest/v1/users"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                if (response.isSuccessful || response.code in 200..204) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Failed to upsert user profile (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Submits a provider registration.
     * Uses the authenticated user's session token and the anon key.
     */
    suspend fun submitProviderRegistration(provider: UserEntity): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = if (provider.phone.startsWith("+")) provider.phone else "+${provider.phone}"
            val currentUserId = getSession()?.userId?.takeIf { isValidUuid(it) }
                ?: return@withContext Result.failure(SessionExpiredException("Please sign in before submitting provider registration."))

            // Upload mandatory media privately to Supabase Storage — never fall back to local URIs
            val profilePhotoUrl = uploadDocument(provider.profilePhotoUri, "avatars", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("Profile photo upload failed: ${it.message}", it)) }
            val cnicFrontUrl = uploadDocument(provider.cnicFrontUri, "cnic_front", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("CNIC front photo upload failed: ${it.message}", it)) }
            val cnicBackUrl = uploadDocument(provider.cnicBackUri, "cnic_back", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("CNIC back photo upload failed: ${it.message}", it)) }
            val businessPhotoUrl = if (!provider.businessPhotoUri.isNullOrBlank()) {
                uploadDocument(provider.businessPhotoUri, "business", formattedPhone)
                    .getOrElse { return@withContext Result.failure(IOException("Business photo upload failed: ${it.message}", it)) }
            } else {
                ""
            }

            val categoriesArray = JSONArray().apply {
                provider.categoriesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                    put(it)
                }
            }

            // Fetch stored genuine FCM token if available (never accept synthetic dev_token_ fallbacks)
            val fcmTokenVal = context?.getSharedPreferences("homease_prefs", Context.MODE_PRIVATE)
                ?.getString("fcm_token", "")
                ?.trim()
                ?.takeIf { isGenuineFcmToken(it) }
                ?: ""

            val payload = JSONObject().apply {
                put("id", currentUserId)
                put("phone", formattedPhone)
                put("full_name", provider.name)
                put("profile_photo_url", profilePhotoUrl)
                put("cnic_number", provider.cnicNumber)
                put("cnic_front_url", cnicFrontUrl)
                put("cnic_back_url", cnicBackUrl)
                put("date_of_birth", provider.dateOfBirth)
                put("home_address", provider.homeAddress)
                put("city_area", provider.cityArea)
                put("service_categories", categoriesArray)
                put("years_of_experience", provider.yearsExperience)
                put("service_area", provider.cityArea)
                put("service_radius_km", provider.serviceRadiusKm.coerceIn(2, 40))
                put("business_name", provider.shopName)
                put("business_photo_url", businessPhotoUrl)
                put("bio", provider.bio)
                put("reference_name", provider.referenceName)
                put("reference_phone", provider.referencePhone)
                put("payout_method", provider.payoutMethod)
                put("payout_account_number", provider.payoutAccountNumber)
                put("status", "pending")
                put("is_online", false)
                if (fcmTokenVal.isNotBlank()) {
                    put("fcm_token", fcmTokenVal)
                }
                put("consent_agreed", provider.consentAgreed)
            }

            val requestBuilder = Request.Builder()
                .url("$SUPABASE_URL/rest/v1/service_providers")
                .addHeader("Prefer", "resolution=merge-duplicates")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))

            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            var response = try {
                client.newCall(requestBuilder.build()).execute()
            } catch (e: Exception) {
                return@withContext Result.failure(IOException("Failed to connect to Supabase: ${e.message}", e))
            }

            var responseBody = response.body?.string().orEmpty()

            // If 401 Unauthorized or JWT expired, attempt session refresh before failing
            if (!response.isSuccessful && (response.code == 401 || responseBody.contains("JWT", ignoreCase = true))) {
                android.util.Log.w("HomEaseSupabaseClient", "Got 401 JWT error on provider registration; attempting token refresh")
                val refreshed = refreshSession().getOrNull()
                if (refreshed != null && isUserAccessTokenValid(refreshed.accessToken)) {
                    val retryReq = Request.Builder()
                        .url("$SUPABASE_URL/rest/v1/service_providers")
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    buildHeaders(refreshed.accessToken).forEach { (k, v) -> retryReq.addHeader(k, v) }
                    try {
                        response = client.newCall(retryReq.build()).execute()
                        responseBody = response.body?.string().orEmpty()
                    } catch (_: Exception) {}
                }
            }

            if (!response.isSuccessful) {
                val errorMsg = try {
                    val errJson = JSONObject(responseBody)
                    val message = errJson.optString("message", "").takeIf { it != "null" } ?: ""
                    val details = errJson.optString("details", "").takeIf { it != "null" } ?: ""
                    val hint = errJson.optString("hint", "").takeIf { it != "null" } ?: ""
                    listOf(message, details, hint).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "HTTP ${response.code}: $responseBody" }
                } catch (_: Exception) {
                    "HTTP ${response.code}: $responseBody"
                }
                return@withContext Result.failure(IOException("Supabase error: $errorMsg"))
            }

            // Also upsert basic profile into profiles/users for convenience
            try {
                val userPayload = JSONObject().apply {
                    put("id", currentUserId)
                    put("phone", formattedPhone)
                    put("full_name", provider.name)
                    put("city", provider.cityArea)
                    put("role", "provider")
                    put("is_verified", false)
                }
                val userReq = Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/users")
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(userPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                getValidAuthHeaders().forEach { (k, v) -> userReq.addHeader(k, v) }
                client.newCall(userReq.build()).execute().close()
            } catch (_: Exception) {
                // Best effort
            }

            Result.success(true)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates an approved or registered provider's profile fields directly in Supabase `service_providers`.
     * Sends PATCH request for name, bio, years_of_experience, service_categories, radius, etc.
     */
    suspend fun updateProviderRemoteProfile(
        phone: String,
        name: String,
        cityArea: String,
        categories: List<String>,
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = if (phone.startsWith("+")) phone else "+$phone"
            val categoriesArray = JSONArray().apply {
                categories.filter { it.isNotBlank() }.forEach { put(it) }
            }
            val payload = JSONObject().apply {
                put("full_name", name)
                put("city_area", cityArea)
                put("service_area", cityArea)
                put("service_categories", categoriesArray)
                put("years_of_experience", yearsExperience)
                put("service_radius_km", serviceRadiusKm)
                put("bio", bio)
                put("business_name", shopName)
                put("payout_method", payoutMethod)
                put("payout_account_number", payoutAccountNumber)
                put("updated_at", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date()))
            }

            val currentUserId = getSession()?.userId?.takeIf { isValidUuid(it) }
            val patchUrl = if (currentUserId != null) {
                "$SUPABASE_URL/rest/v1/service_providers?id=eq.$currentUserId"
            } else {
                "$SUPABASE_URL/rest/v1/service_providers?phone=eq.${encodeQueryValue(formattedPhone)}"
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(patchUrl)
                    .addHeader("Prefer", "return=representation")
                    .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    val arr = runCatching { JSONArray(body) }.getOrNull()
                    if (arr != null && arr.length() == 0) {
                        Result.failure(IOException("Provider profile not found or unauthorized"))
                    } else {
                        Result.success(true)
                    }
                } else {
                    Result.failure(IOException("Failed to update remote provider profile (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Resubmits a previously rejected (or pending) provider application via `resubmit_provider_application` RPC.
     * Uploads any newly selected local photos privately and atomically resets status to `pending`.
     */
    suspend fun resubmitProviderApplication(provider: UserEntity): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = if (provider.phone.startsWith("+")) provider.phone else "+${provider.phone}"
            val profilePhotoUrl = uploadDocument(provider.profilePhotoUri, "avatars", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("Profile photo upload failed: ${it.message}", it)) }
            val cnicFrontUrl = uploadDocument(provider.cnicFrontUri, "cnic_front", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("CNIC front upload failed: ${it.message}", it)) }
            val cnicBackUrl = uploadDocument(provider.cnicBackUri, "cnic_back", formattedPhone)
                .getOrElse { return@withContext Result.failure(IOException("CNIC back upload failed: ${it.message}", it)) }
            val businessPhotoUrl = if (!provider.businessPhotoUri.isNullOrBlank()) {
                uploadDocument(provider.businessPhotoUri, "business", formattedPhone)
                    .getOrElse { return@withContext Result.failure(IOException("Business photo upload failed: ${it.message}", it)) }
            } else {
                ""
            }

            val categoriesArray = JSONArray().apply {
                provider.categoriesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                    put(it)
                }
            }

            val rpcPayload = JSONObject().apply {
                put("p_full_name", provider.name)
                put("p_cnic_number", provider.cnicNumber)
                put("p_date_of_birth", provider.dateOfBirth)
                put("p_home_address", provider.homeAddress)
                put("p_city_area", provider.cityArea)
                put("p_service_categories", categoriesArray)
                put("p_years_of_experience", provider.yearsExperience)
                put("p_service_area", provider.cityArea)
                put("p_service_radius_km", provider.serviceRadiusKm.coerceIn(2, 40))
                put("p_business_name", provider.shopName.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_bio", provider.bio.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_reference_name", provider.referenceName.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_reference_phone", provider.referencePhone.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_payout_method", provider.payoutMethod)
                put("p_payout_account_number", provider.payoutAccountNumber.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_profile_photo_url", profilePhotoUrl)
                put("p_cnic_front_url", cnicFrontUrl)
                put("p_cnic_back_url", cnicBackUrl)
                put("p_business_photo_url", businessPhotoUrl.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_consent_agreed", provider.consentAgreed)
            }

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/resubmit_provider_application")
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    Result.failure(IOException(parseAuthErrorMessage(body, "Resubmission failed (HTTP ${response.code})")))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Records provider online status, timestamped coordinates & availability window atomically via RPC.
     */
    suspend fun updateProviderPresence(
        isOnline: Boolean,
        lat: Double? = null,
        lng: Double? = null,
        availabilityWindow: String? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("p_is_online", isOnline)
                put("p_lat", lat ?: JSONObject.NULL)
                put("p_lng", lng ?: JSONObject.NULL)
                put("p_availability_window", availabilityWindow ?: JSONObject.NULL)
            }
            val url = "$SUPABASE_URL/rest/v1/rpc/update_provider_presence"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful || response.code in 200..204) {
                    Result.success(body.equals("true", ignoreCase = true))
                } else {
                    Result.failure(IOException("Failed to update provider presence (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates provider online availability directly in Supabase `service_providers` table.
     */
    suspend fun updateProviderOnlineStatus(phone: String, isOnline: Boolean): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val formattedPhone = if (phone.startsWith("+")) phone else "+$phone"
            val currentUserId = getSession()?.userId?.takeIf { isValidUuid(it) }
            val payload = JSONObject().apply {
                put("is_online", isOnline)
                put("updated_at", java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date()))
            }
            val patchUrl = if (currentUserId != null) {
                "$SUPABASE_URL/rest/v1/service_providers?id=eq.$currentUserId"
            } else {
                "$SUPABASE_URL/rest/v1/service_providers?phone=eq.${encodeQueryValue(formattedPhone)}"
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(patchUrl)
                    .addHeader("Prefer", "return=representation")
                    .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    val arr = runCatching { JSONArray(body) }.getOrNull()
                    Result.success(arr == null || arr.length() > 0)
                } else {
                    Result.failure(IOException("Failed to update online status (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Upload document to private storage bucket `provider-documents`.
     * Fails closed on missing bytes, missing session, or HTTP error so local URIs are never persisted remotely.
     */
    suspend fun uploadDocument(imageUriString: String?, folder: String, phone: String): Result<String> = withContext(Dispatchers.IO) {
        if (imageUriString.isNullOrBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Document image is required."))
        }
        val clean = imageUriString.trim()
        if (clean.startsWith("http://") || clean.startsWith("https://")) {
            if (clean.contains("/provider-documents/")) {
                return@withContext Result.success(clean)
            }
            return@withContext Result.failure(IllegalArgumentException("Document URL must belong to private provider-documents storage."))
        }

        try {
            val uri = Uri.parse(clean)
            val inputStream = context?.contentResolver?.openInputStream(uri)
                ?: return@withContext Result.failure(IOException("Unable to read selected image file."))

            val byteBuffer = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var len: Int
            while (inputStream.read(buffer).also { len = it } != -1) {
                byteBuffer.write(buffer, 0, len)
            }
            val imageBytes = byteBuffer.toByteArray()
            inputStream.close()

            if (imageBytes.isEmpty()) {
                return@withContext Result.failure(IOException("Selected image file is empty."))
            }

            val sanitizedPhone = phone.replace("+", "").replace(" ", "").trim()
            val ownerPrefix = getSession()?.userId?.takeIf { isValidUuid(it) }
                ?: return@withContext Result.failure(SessionExpiredException("Sign in before uploading documents."))
            val filename = "${ownerPrefix}/${folder}/${sanitizedPhone}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"

            val uploadUrl = "$SUPABASE_URL/storage/v1/object/$STORAGE_BUCKET/$filename"
            val headersResult = requireValidAuthHeaders()
            if (headersResult.isFailure) {
                return@withContext Result.failure(headersResult.exceptionOrNull() ?: SessionExpiredException())
            }
            val requestBuilder = Request.Builder()
                .url(uploadUrl)
                .addHeader("Content-Type", "image/jpeg")
                .addHeader("x-upsert", "true")
                .post(imageBytes.toRequestBody(JPEG_MEDIA_TYPE))

            headersResult.getOrThrow().forEach { (k, v) ->
                if (!k.equals("Content-Type", ignoreCase = true)) {
                    requestBuilder.addHeader(k, v)
                }
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("$SUPABASE_URL/storage/v1/object/authenticated/$STORAGE_BUCKET/$filename")
                } else {
                    val err = response.body?.string().orEmpty()
                    Result.failure(IOException("Document upload failed (HTTP ${response.code}): $err"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // 3. Jobs Table
    // ========================================================================

    /**
     * Customers query their own jobs.
     * RLS policy ("Customers can view own jobs") enforces auth.uid() = customer_id.
     */
    suspend fun getCustomerJobs(customerId: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/jobs?customer_id=eq.$customerId&select=*&order=created_at.desc"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val ratingsByJobId = getCustomerRatings(customerId).getOrDefault(emptyMap())
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val jid = obj.optString("id")
                    ratingsByJobId[jid]?.let { (rating, comment) ->
                        obj.put("rating_given", rating)
                        if (comment.isNotBlank()) obj.put("rating_comment", comment)
                    }
                    list.add(obj)
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query customer jobs (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCustomerRatings(customerId: String): Result<Map<String, Pair<Int, String>>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/job_ratings?customer_id=eq.$customerId&select=job_id,rating,comment"
            val execResult = executeAuthenticated { headers ->
                Request.Builder().url(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val arr = JSONArray(bodyString)
                    val map = mutableMapOf<String, Pair<Int, String>>()
                    for (i in 0 until arr.length()) {
                        val r = arr.getJSONObject(i)
                        val jid = r.optString("job_id")
                        val rating = r.optInt("rating", 0)
                        val comment = r.optString("comment", "").takeIf { it != "null" }.orEmpty()
                        if (jid.isNotBlank() && rating in 1..5) {
                            map[jid] = rating to comment
                        }
                    }
                    Result.success(map)
                } else {
                    Result.failure(IOException("Failed to fetch customer ratings (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Providers query jobs assigned to them.
     * RLS policy ("Providers can view assigned jobs") enforces auth.uid() = provider_id.
     */
    suspend fun getProviderAssignedJobs(providerId: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/jobs?provider_id=eq.$providerId&select=*"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    list.add(array.getJSONObject(i))
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query provider jobs (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Posts a new service request to the Supabase `jobs` table.
     * RLS policy enforces customer ownership (auth.uid() = customer_id).
     * MUST NOT silently fall back to anon key or mask auth/RLS errors.
     */
    suspend fun createJob(
        customerPhone: String,
        customerName: String,
        category: String,
        categoryId: String,
        serviceTitle: String,
        description: String,
        cityArea: String,
        fullAddress: String,
        budgetRs: Int,
        lat: Double? = null,
        lng: Double? = null,
        bookingType: String = "custom_quote",
        diagnosticFeeRs: Int = 0,
        clientRequestId: String? = null,
        urgency: String = "standard",
        preferredSchedule: String? = null,
        assetName: String? = null,
        dispatchMode: String = "compare_offers",
        requestedDateIso: String? = null,
        preferredTimeWindow: String? = null,
        scheduleFlexibility: String? = null,
        isSafetySensitive: Boolean = false,
        relatedPriorJobId: String? = null,
        priorServiceContext: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/jobs"
            val execResult = executeAuthenticated { headers ->
                val customerId = getSession()?.userId
                val payload = JSONObject().apply {
                    if (!customerId.isNullOrBlank()) {
                        put("customer_id", customerId)
                    }
                    put("customer_phone", customerPhone)
                    put("customer_name", customerName)
                    put("category", category)
                    put("category_id", categoryId)
                    put("service_title", serviceTitle)
                    put("description", description)
                    put("city_area", cityArea)
                    put("full_address", fullAddress)
                    put("budget_rs", budgetRs)
                    put("status", "searching")
                    put("booking_type", bookingType)
                    put("dispatch_mode", if (dispatchMode.equals("fastest_available", true)) "fastest_available" else "compare_offers")
                    put("urgency", urgency.lowercase())
                    put("is_safety_sensitive", isSafetySensitive)
                    if (!preferredSchedule.isNullOrBlank()) {
                        put("preferred_schedule", preferredSchedule.trim())
                    }
                    if (!requestedDateIso.isNullOrBlank()) {
                        put("requested_date", requestedDateIso.trim())
                    }
                    if (!preferredTimeWindow.isNullOrBlank()) {
                        put("preferred_time_window", preferredTimeWindow.trim().lowercase())
                    }
                    if (!scheduleFlexibility.isNullOrBlank()) {
                        put("schedule_flexibility", scheduleFlexibility.trim().lowercase())
                    }
                    if (!assetName.isNullOrBlank()) {
                        put("asset_name", assetName.trim().take(80))
                    }
                    if (!relatedPriorJobId.isNullOrBlank() && isValidUuid(relatedPriorJobId)) {
                        put("related_prior_job_id", relatedPriorJobId.trim())
                    }
                    if (!priorServiceContext.isNullOrBlank()) {
                        put("prior_service_context", priorServiceContext.trim().take(240))
                    }
                    if (diagnosticFeeRs > 0) {
                        put("diagnostic_fee_rs", diagnosticFeeRs)
                    }
                    if (!clientRequestId.isNullOrBlank() && isValidUuid(clientRequestId)) {
                        put("client_request_id", clientRequestId)
                    }
                    if (lat != null && !lat.isNaN()) {
                        put("lat", lat)
                    }
                    if (lng != null && !lng.isNaN()) {
                        put("lng", lng)
                    }
                }
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "return=representation")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }

            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }

            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    val arr = JSONArray(body)
                    if (arr.length() > 0) {
                        val createdId = arr.getJSONObject(0).getString("id")
                        Result.success(createdId)
                    } else {
                        Result.failure(IOException("Job created on server, but no record returned: $body"))
                    }
                } else {
                    Result.failure(IOException("Failed to create job in Supabase (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Single-transaction job creation + optional Smart Booking policy activation.
     * Any Smart Booking validation/kill-switch failure rolls back the job insert atomically.
     */
    suspend fun createJobWithSmartBooking(
        customerPhone: String,
        customerName: String,
        category: String,
        categoryId: String,
        serviceTitle: String,
        description: String,
        cityArea: String,
        fullAddress: String,
        budgetRs: Int,
        lat: Double? = null,
        lng: Double? = null,
        bookingType: String = "custom_quote",
        diagnosticFeeRs: Int = 0,
        clientRequestId: String? = null,
        urgency: String = "standard",
        preferredSchedule: String? = null,
        assetName: String? = null,
        dispatchMode: String = "compare_offers",
        requestedDateIso: String? = null,
        preferredTimeWindow: String? = null,
        scheduleFlexibility: String? = null,
        isSafetySensitive: Boolean = false,
        relatedPriorJobId: String? = null,
        priorServiceContext: String? = null,
        smartPolicyConfig: SmartBookingPolicyConfig? = null
    ): Result<Triple<String, SmartBookingPolicySnapshot?, Boolean>> = withContext(Dispatchers.IO) {
        try {
            val enableSb = smartPolicyConfig != null && smartPolicyConfig.enabled
            val payload = JSONObject().apply {
                put("p_customer_phone", customerPhone)
                put("p_customer_name", customerName)
                put("p_category", category)
                put("p_category_id", categoryId)
                put("p_service_title", serviceTitle)
                put("p_description", description)
                put("p_city_area", cityArea)
                put("p_full_address", fullAddress)
                put("p_budget_rs", budgetRs)
                put("p_lat", if (lat != null && !lat.isNaN()) lat else JSONObject.NULL)
                put("p_lng", if (lng != null && !lng.isNaN()) lng else JSONObject.NULL)
                put("p_booking_type", bookingType)
                put("p_diagnostic_fee_rs", diagnosticFeeRs.coerceAtLeast(0))
                put("p_client_request_id", clientRequestId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL)
                put("p_urgency", urgency.lowercase())
                put("p_preferred_schedule", preferredSchedule?.takeIf { it.isNotBlank() }?.trim() ?: JSONObject.NULL)
                put("p_asset_name", assetName?.takeIf { it.isNotBlank() }?.trim()?.take(80) ?: JSONObject.NULL)
                put("p_dispatch_mode", if (dispatchMode.equals("fastest_available", true)) "fastest_available" else "compare_offers")
                put("p_requested_date", requestedDateIso?.takeIf { it.isNotBlank() }?.trim() ?: JSONObject.NULL)
                put("p_preferred_time_window", preferredTimeWindow?.takeIf { it.isNotBlank() }?.trim()?.lowercase() ?: JSONObject.NULL)
                put("p_schedule_flexibility", scheduleFlexibility?.takeIf { it.isNotBlank() }?.trim()?.lowercase() ?: "same_day")
                put("p_is_safety_sensitive", isSafetySensitive)
                put("p_related_prior_job_id", relatedPriorJobId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL)
                put("p_prior_service_context", priorServiceContext?.takeIf { it.isNotBlank() }?.trim()?.take(240) ?: JSONObject.NULL)
                put("p_enable_smart_booking", enableSb)
                put("p_sb_max_price_rs", if (enableSb) smartPolicyConfig!!.maxPriceRs else JSONObject.NULL)
                put("p_sb_min_rating", if (enableSb && smartPolicyConfig!!.minRating != null) smartPolicyConfig.minRating else JSONObject.NULL)
                put("p_sb_strategy", smartPolicyConfig?.strategy ?: "best_overall")
                put("p_sb_require_same_schedule", true)
                put(
                    "p_sb_preferred_prior_provider_id",
                    smartPolicyConfig?.preferredPriorProviderId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL
                )
                put("p_sb_require_prior_provider", smartPolicyConfig?.requirePriorProvider == true)
                put("p_sb_max_wait_minutes", (smartPolicyConfig?.maxWaitMinutes ?: 30).coerceIn(5, 240))
                put("p_sb_conversation_id", JSONObject.NULL)
                put("p_sb_created_by", "manual_ui")
                put("p_sb_auto_negotiate", smartPolicyConfig?.autoNegotiate == true)
            }.toString()

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/create_job_with_smart_booking_atomic")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        BookingHttpException(
                            statusCode = resp.code,
                            message = parseAuthErrorMessage(raw, "Failed to submit request (HTTP ${resp.code})")
                        )
                    )
                }
                val json = JSONObject(raw)
                val jobId = json.optString("job_id", "").trim()
                if (!isValidUuid(jobId)) {
                    return@withContext Result.failure(IOException("Server did not return a valid booking ID."))
                }
                val sbObj = json.optJSONObject("smart_booking")
                val pObj = sbObj?.optJSONObject("policy")
                val policy = pObj?.let {
                    SmartBookingPolicySnapshot(
                        id = it.optString("id", ""),
                        jobId = it.optString("job_id", jobId),
                        status = it.optString("status", "active"),
                        maxPriceRs = it.optInt("max_price_rs", smartPolicyConfig?.maxPriceRs ?: budgetRs),
                        minRating = if (it.has("min_rating") && !it.isNull("min_rating")) it.optDouble("min_rating") else null,
                        strategy = it.optString("strategy", smartPolicyConfig?.strategy ?: "best_overall"),
                        maxWaitMinutes = it.optInt("max_wait_minutes", smartPolicyConfig?.maxWaitMinutes ?: 30),
                        expiresAt = it.optString("expires_at", ""),
                        version = it.optInt("version", 1),
                        statusReason = it.optString("status_reason", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        selectedOfferId = it.optString("selected_offer_id", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        autoNegotiate = it.optBoolean("auto_negotiate", smartPolicyConfig?.autoNegotiate == true),
                        negotiationState = it.optString("negotiation_state", "idle"),
                        negotiationCount = it.optInt("negotiation_count", 0)
                    )
                }
                val immediateExec = sbObj?.optJSONObject("execution")?.optBoolean("executed", false) == true
                Result.success(Triple(jobId, policy, immediateExec))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getJobByClientRequestId(clientRequestId: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        try {
            if (!isValidUuid(clientRequestId)) return@withContext Result.success(null)
            val url = "$SUPABASE_URL/rest/v1/jobs?client_request_id=eq.$clientRequestId&select=*&limit=1"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .get()
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Lookup by client_request_id failed (HTTP ${resp.code}): $raw"))
                }
                val arr = JSONArray(raw)
                Result.success(if (arr.length() > 0) arr.getJSONObject(0) else null)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Providers query authoritative server-filtered eligible open jobs via `get_eligible_jobs_for_provider` RPC.
     */
    suspend fun getOpenJobs(category: String? = null): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/get_eligible_jobs_for_provider"
            val rpcPayload = JSONObject().apply {
                put("p_category", if (category.isNullOrBlank() || category == "All") JSONObject.NULL else category)
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }

            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }

            execResult.getOrThrow().use { response ->
                val bodyString = response.body?.string().orEmpty()
                android.util.Log.d(
                    "HomEaseSupabaseClient",
                    "getOpenJobs(RPC): HTTP ${response.code}, count=${if (response.isSuccessful) JSONArray(bodyString).length() else -1}"
                )

                if (response.isSuccessful) {
                    val array = JSONArray(bodyString)
                    val list = mutableListOf<JSONObject>()
                    for (i in 0 until array.length()) {
                        list.add(array.getJSONObject(i))
                    }
                    Result.success(list)
                } else {
                    Result.failure(IOException("Failed to query eligible jobs (HTTP ${response.code}): $bodyString"))
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("HomEaseSupabaseClient", "getOpenJobs exception", e)
            Result.failure(e)
        }
    }

    private fun isValidUuid(str: String?): Boolean {
        if (str.isNullOrBlank()) return false
        return try {
            UUID.fromString(str)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Submits a verified same-price offer or counteroffer via `submit_job_offer_atomic` RPC.
     * Enforces server-side approval, geographical proximity, no self-booking & deduplication.
     */
    suspend fun submitJobOffer(
        jobId: String,
        providerId: String?,
        providerPhone: String,
        providerName: String,
        offerPriceRs: Int,
        counterPriceRs: Int,
        distanceKm: Double = 1.5,
        providerRating: Double = 4.8,
        offerNote: String? = null,
        proposedAvailability: String? = null,
        expectedOfferId: String? = null,
        expectedVersion: Int? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val targetPrice = if (counterPriceRs > 0) counterPriceRs else offerPriceRs
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_offer_price_rs", targetPrice)
                put("p_offer_note", offerNote?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_proposed_availability", proposedAvailability?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_expected_offer_id", expectedOfferId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL)
                put("p_expected_version", expectedVersion?.takeIf { it > 0 } ?: JSONObject.NULL)
            }

            val url = "$SUPABASE_URL/rest/v1/rpc/submit_job_offer_atomic"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful || response.code in 200..204) {
                    val cleanId = body.trim('"')
                    Result.success(if (isValidUuid(cleanId)) cleanId else UUID.randomUUID().toString())
                } else {
                    Result.failure(IOException("Failed to submit offer to Supabase (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Customer retrieves real offers submitted for a job.
     */
    suspend fun getOffersForJob(jobId: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/job_offers?job_id=eq.$jobId&select=*&order=created_at.desc"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    list.add(array.getJSONObject(i))
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query job offers (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetch a single job by id directly from Supabase (for instant status verification).
     */
    suspend fun getJobById(jobId: String): Result<JSONObject?> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/jobs?id=eq.$jobId&select=*"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    Result.success(array.getJSONObject(0))
                } else {
                    Result.success(null)
                }
            } else {
                Result.failure(IOException("Failed to query job by id (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider fetches active jobs assigned to them in Supabase.
     */
    suspend fun getProviderAcceptedJobs(providerPhone: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/jobs?provider_phone=eq.${encodeQueryValue(providerPhone)}&status=in.(accepted,ACCEPTED,on_the_way,ON_THE_WAY,arrived,ARRIVED,in_progress,IN_PROGRESS,awaiting_customer_confirmation,AWAITING_CUSTOMER_CONFIRMATION,completed,COMPLETED)&select=*&order=created_at.desc"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    list.add(array.getJSONObject(i))
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query provider accepted jobs (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider fetches accepted offers submitted by them.
     */
    suspend fun getProviderAcceptedOffers(providerPhone: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/job_offers?provider_phone=eq.${encodeQueryValue(providerPhone)}&status=in.(accepted,ACCEPTED)&select=*&order=created_at.desc"
            val requestBuilder = Request.Builder().url(url)
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    list.add(array.getJSONObject(i))
                }
                Result.success(list)
            } else {
                Result.failure(IOException("Failed to query provider accepted offers (HTTP ${response.code}): $bodyString"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getProviderSubmittedOffers(providerId: String): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/job_offers?provider_id=eq.$providerId&select=*&order=updated_at.desc"
            val execResult = executeAuthenticated { headers ->
                Request.Builder().url(url).apply { headers.forEach { (k, v) -> addHeader(k, v) } }.build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val arr = JSONArray(body)
                    val list = mutableListOf<JSONObject>()
                    for (i in 0 until arr.length()) list.add(arr.getJSONObject(i))
                    Result.success(list)
                } else {
                    Result.failure(IOException("Failed to load provider offers (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun withdrawJobOffer(
        offerId: String,
        expectedVersion: Int? = null
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rpcPayload = JSONObject().apply {
                put("p_offer_id", offerId)
                put("p_expected_version", expectedVersion?.takeIf { it > 0 } ?: JSONObject.NULL)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/withdraw_job_offer_atomic")
                    .post(rpcPayload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful) Result.success(body.equals("true", ignoreCase = true))
                else Result.failure(IOException(parseAuthErrorMessage(body, "Unable to withdraw offer (HTTP ${response.code})")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rejectJobOffer(offerId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rpcPayload = JSONObject().apply { put("p_offer_id", offerId) }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/reject_job_offer_atomic")
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful) Result.success(body.equals("true", ignoreCase = true))
                else Result.failure(IOException(parseAuthErrorMessage(body, "Unable to decline offer (HTTP ${response.code})")))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Customer accepts a specific offer atomically using the `accept_job_offer_atomic` RPC.
     * Executes the status transition, provider assignment, chosen offer acceptance,
     * and competing offers rejection in a single PostgreSQL transaction.
     */
    suspend fun acceptJobOffer(
        jobId: String,
        offerId: String,
        providerId: String?,
        providerPhone: String,
        providerName: String,
        agreedPriceRs: Int,
        offerVersion: Int? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val rpcPayload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_offer_id", offerId)
                if (!providerId.isNullOrBlank() && isValidUuid(providerId)) {
                    put("p_provider_id", providerId)
                } else {
                    put("p_provider_id", JSONObject.NULL)
                }
                put("p_provider_phone", providerPhone)
                put("p_provider_name", providerName)
                put("p_agreed_price_rs", agreedPriceRs)
                put("p_expected_version", offerVersion ?: JSONObject.NULL)
            }

            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/accept_job_offer_atomic"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { rpcResp ->
                val body = rpcResp.body?.string().orEmpty().trim()
                if (!rpcResp.isSuccessful && rpcResp.code !in 200..204) {
                    return@withContext Result.failure(IOException("Failed to accept offer via RPC (HTTP ${rpcResp.code}): $body"))
                }

                // The function returns boolean: true if job was updated, false if not found / already claimed
                val isSuccess = body.equals("true", ignoreCase = true)
                if (!isSuccess) {
                    return@withContext Result.failure(IllegalStateException("Job is no longer open or has already been accepted"))
                }

                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider directly accepts a job at the customer's asking budget.
     * Uses atomic PATCH with Prefer: return=representation.
     * If 0 rows are returned, the job was already accepted by another provider or cancelled.
     */
    suspend fun acceptJobDirectly(
        jobId: String,
        providerId: String?,
        providerPhone: String,
        providerName: String,
        priceRs: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Primary path: atomic server-side RPC verifying approval, category & authoritative budget_rs
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/accept_job_direct_atomic"
            val rpcPayload = JSONObject().apply { put("p_job_id", jobId) }
            val rpcExec = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(rpcPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (rpcExec.isFailure) {
                return@withContext Result.failure(rpcExec.exceptionOrNull() ?: SessionExpiredException())
            }
            rpcExec.getOrThrow().use { rpcResp ->
                val body = rpcResp.body?.string().orEmpty().trim()
                if (rpcResp.isSuccessful || rpcResp.code in 200..204) {
                    return@withContext if (body.equals("true", ignoreCase = true)) {
                        Result.success(Unit)
                    } else {
                        Result.failure(IllegalStateException("Job is no longer open or was already claimed by another provider"))
                    }
                }
                Result.failure(IOException("Failed to accept job in Supabase (HTTP ${rpcResp.code}): $body"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Updates status of a job in Supabase (e.g. 'on_the_way', 'arrived', 'in_progress', 'completed').
     */
    suspend fun updateJobStatus(jobId: String, status: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val isoNow = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())

            val payload = JSONObject().apply {
                put("status", status.lowercase())
                put("status_updated_at", isoNow)
                if (status.equals("completed", ignoreCase = true)) {
                    put("completed_at", isoNow)
                }
            }
            val url = "$SUPABASE_URL/rest/v1/jobs?id=eq.$jobId"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "return=representation")
                    .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    val arr = runCatching { JSONArray(body) }.getOrNull()
                    if (arr != null && arr.length() == 0) {
                        Result.failure(IOException("Booking not found or permission denied for status update."))
                    } else {
                        Result.success(Unit)
                    }
                } else {
                    Result.failure(IOException("Failed to update job status in Supabase (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Cancels a job in Supabase, recording the cancelling party, reason, and cancellation timestamp.
     */
    suspend fun cancelJob(
        jobId: String,
        cancelledBy: String,
        cancellationReason: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val isoNow = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())

            val payload = JSONObject().apply {
                put("status", "cancelled")
                put("status_updated_at", isoNow)
                put("cancelled_by", cancelledBy)
                put("cancellation_reason", cancellationReason)
                put("cancelled_at", isoNow)
            }
            val url = "$SUPABASE_URL/rest/v1/jobs?id=eq.$jobId"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "return=representation")
                    .patch(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    val arr = runCatching { JSONArray(body) }.getOrNull()
                    if (arr != null && arr.length() == 0) {
                        Result.failure(IOException("Booking not found or permission denied for cancellation."))
                    } else {
                        Result.success(Unit)
                    }
                } else {
                    Result.failure(IOException("Failed to cancel job in Supabase (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // 4. Job Ratings Table
    // ========================================================================

    /**
     * Submits a rating for a completed job.
     * RLS policy ("Customers can rate own jobs") ensures:
     * - auth.uid() = customer_id
     * - exists (select 1 from jobs where id = job_id and customer_id = auth.uid())
     */
    suspend fun submitJobRating(
        jobId: String,
        customerId: String,
        providerId: String,
        rating: Int,
        comment: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("job_id", jobId)
                put("customer_id", customerId)
                put("provider_id", providerId)
                put("rating", rating)
                put("comment", comment)
            }

            val url = "$SUPABASE_URL/rest/v1/job_ratings"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    val body = response.body?.string().orEmpty()
                    Result.failure(IOException("Rating submission failed (HTTP ${response.code}): $body"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // 5. FCM Device Token Registration & Dispatch
    // ========================================================================

    /**
     * Registers a genuine Firebase-issued FCM token via `register_device_token_atomic`.
     * Rejects synthetic/placeholder tokens cleanly and handles shared-device account transfer.
     */
    suspend fun registerDeviceToken(
        phone: String,
        role: String,
        fcmToken: String,
        categories: List<String> = emptyList(),
        isOnline: Boolean = true
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanToken = fcmToken.trim()
            if (!isGenuineFcmToken(cleanToken)) {
                return@withContext Result.failure(IllegalArgumentException("Synthetic or invalid FCM token rejected"))
            }

            val normalizedRole = if (role.trim().equals("provider", ignoreCase = true)) "provider" else "customer"
            val categoriesJson = JSONArray().apply {
                categories.map { it.trim() }.filter { it.isNotBlank() }.forEach { put(it) }
            }
            val payload = JSONObject().apply {
                put("p_fcm_token", cleanToken)
                put("p_role", normalizedRole)
                put("p_categories", categoriesJson)
                put("p_is_online", isOnline)
            }

            val url = "$SUPABASE_URL/rest/v1/rpc/register_device_token_atomic"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    val err = response.body?.string().orEmpty()
                    Result.failure(IOException("Failed to register device token (HTTP ${response.code}): $err"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Unregisters a device's FCM token from `device_tokens` and clears role table references
     * on explicit logout, session expiry, or account switch. Accepts an optional access-token
     * snapshot captured prior to clearing local session state.
     */
    suspend fun unregisterDeviceToken(
        fcmToken: String? = null,
        accessTokenSnapshot: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val cleanToken = fcmToken?.trim()?.takeIf { isGenuineFcmToken(it) }
            val bearer = accessTokenSnapshot
                ?.trim()
                ?.takeIf { it.isNotBlank() && it != SUPABASE_ANON_KEY }
                ?: requireValidAuthHeaders().getOrNull()?.get("Authorization")?.removePrefix("Bearer ")?.trim()
                ?: return@withContext Result.success(Unit)

            val payload = JSONObject().apply {
                if (cleanToken != null) put("p_fcm_token", cleanToken)
                else put("p_fcm_token", JSONObject.NULL)
            }
            val request = Request.Builder()
                .url("$SUPABASE_URL/rest/v1/rpc/unregister_device_token")
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $bearer")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(IOException("Failed to unregister device token (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Triggers the notify-job-event Edge Function directly.
     * Functions as an immediate trigger alongside Postgres Database Webhooks.
     */
    suspend fun dispatchNotificationEvent(
        eventType: String,
        table: String,
        record: JSONObject
    ): Result<NotificationDispatchResult> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/functions/v1/notify-job-event"
            val payload = JSONObject().apply {
                put("type", eventType)
                put("table", table)
                put("record", record)
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                Result.success(
                    NotificationDispatchResult(
                        success = json?.optBoolean("success", response.isSuccessful) ?: response.isSuccessful,
                        eligibleProviders = json?.optInt("eligible_providers", 0) ?: 0,
                        dispatchedCount = json?.optInt("dispatched_count", 0) ?: 0,
                        deduplicated = json?.optBoolean("deduplicated", false) ?: false
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // 5. OTP Codes (Restricted / Zero Client Access)
    // ========================================================================

    /**
     * Direct query to `otp_codes` from client application.
     * Because `otp_codes` has RLS enabled with ZERO policies for anon/authenticated roles,
     * this query MUST return empty or be denied (HTTP 401/403 or empty array).
     */
    suspend fun attemptQueryOtpCodes(): Result<List<JSONObject>> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/otp_codes?select=*"
            val requestBuilder = Request.Builder().url(url)
            getAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JSONObject>()
                for (i in 0 until array.length()) {
                    list.add(array.getJSONObject(i))
                }
                // Under RLS with zero policies, array is empty []
                Result.success(list)
            } else {
                // Denied by Supabase PostgREST
                Result.failure(IOException("Access denied to otp_codes (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches the active theme record from the Supabase `app_themes` table.
     * Uses the anon key for public read access.
     */
    suspend fun fetchActiveThemeRemote(): MobileAppTheme? = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/app_themes?is_active=eq.true&select=*&limit=1"
            val request = Request.Builder()
                .url(url)
                .addHeader("apikey", SUPABASE_ANON_KEY)
                .addHeader("Authorization", "Bearer $SUPABASE_ANON_KEY")
                .addHeader("Accept", "application/json")
                .get()
                .build()

            val response = client.newCall(request).execute()
            val bodyString = response.body?.string().orEmpty()

            if (response.isSuccessful && bodyString.isNotBlank()) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    val obj = array.getJSONObject(0)
                    return@withContext MobileAppTheme.fromJson(obj)
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    // ========================================================================
    // 6. Provider Live Location Tracking (InDrive Style)
    // ========================================================================

    /**
     * Upserts provider location for an active job into `provider_locations`.
     * Overwrites existing row for this job (job_id is primary key).
     */
    suspend fun upsertProviderLocation(
        jobId: String,
        providerId: String,
        lat: Double,
        lng: Double,
        heading: Double?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/provider_locations"
            val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())

            val resolvedProviderId = if (isValidUuid(providerId)) providerId else (getSession()?.userId ?: providerId)

            val bodyObj = JSONObject().apply {
                put("job_id", jobId)
                put("provider_id", resolvedProviderId)
                put("lat", lat)
                put("lng", lng)
                if (heading != null) put("heading", heading)
                put("updated_at", isoTime)
            }

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "resolution=merge-duplicates")
                    .post(bodyObj.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                if (response.isSuccessful || response.code in 200..204) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Failed to upsert provider location (HTTP ${response.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Retrieves current provider location for a job.
     */
    suspend fun getProviderLocation(jobId: String): ProviderLocation? = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/provider_locations?job_id=eq.$jobId&select=*&limit=1"
            val requestBuilder = Request.Builder().url(url).get()
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }

            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()
            if (response.isSuccessful && bodyString.isNotBlank()) {
                val array = JSONArray(bodyString)
                if (array.length() > 0) {
                    return@withContext ProviderLocation.fromJson(array.getJSONObject(0))
                }
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    // ========================================================================
    // In-App Messaging
    // ========================================================================

    suspend fun getJobMessages(jobId: String): List<JobMessage> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/job_messages?job_id=eq.$jobId&order=created_at.asc"
            val requestBuilder = Request.Builder().url(url).get()
            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }
            val response = client.newCall(requestBuilder.build()).execute()
            val bodyString = response.body?.string().orEmpty()
            if (response.isSuccessful && bodyString.isNotBlank()) {
                val array = JSONArray(bodyString)
                val list = mutableListOf<JobMessage>()
                for (i in 0 until array.length()) {
                    list.add(JobMessage.fromJson(array.getJSONObject(i)))
                }
                list
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun sendJobMessage(
        jobId: String,
        senderId: String,
        senderType: String,
        messageText: String,
        messageId: String = UUID.randomUUID().toString()
    ): Result<JobMessage> = withContext(Dispatchers.IO) {
        val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date())
        val id = messageId
        val resolvedSenderId = if (isValidUuid(senderId)) senderId else (getSession()?.userId ?: senderId)

        val bodyObj = JSONObject().apply {
            put("id", id)
            put("job_id", jobId)
            put("sender_id", resolvedSenderId)
            put("sender_type", senderType)
            put("message", messageText)
            put("created_at", isoTime)
        }

        val eventName = if (messageText.startsWith("[[CALL_SIGNAL:")) "call_signal" else "chat_message"

        // 1. Instant Realtime WebSocket broadcast to all subscribers on this job
        try {
            val jobChannel = realtime.channel("job-chat-$jobId")
            jobChannel.sendBroadcast(eventName, bodyObj)

            // Also broadcast on global chat channel for in-app notifications if other party is on another screen
            val globalChannel = realtime.channel("homease-global-chat")
            globalChannel.sendBroadcast(eventName, bodyObj)
        } catch (e: Exception) {
            android.util.Log.w("HomEaseSupabaseClient", "Realtime broadcast failed: ${e.message}")
        }

        // 2. Background persistence to PostgREST job_messages table
        try {
            val url = "$SUPABASE_URL/rest/v1/job_messages"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .addHeader("Prefer", "return=representation")
                    .post(bodyObj.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.isSuccessful || response.code in 200..204) {
                    if (bodyString.isNotBlank() && bodyString.startsWith("[")) {
                        val arr = JSONArray(bodyString)
                        if (arr.length() > 0) {
                            return@withContext Result.success(JobMessage.fromJson(arr.getJSONObject(0)))
                        }
                    }
                    Result.success(JobMessage(id, jobId, resolvedSenderId, senderType, messageText, isoTime))
                } else {
                    Result.failure(IOException("Failed to send message (HTTP ${response.code}): $bodyString"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markMessagesAsRead(jobId: String, readerId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val resolvedReaderId = if (isValidUuid(readerId)) readerId else (getSession()?.userId ?: readerId)

            val url = "$SUPABASE_URL/rest/v1/job_messages?job_id=eq.$jobId&sender_id=neq.$resolvedReaderId&read_at=is.null"
            val bodyObj = JSONObject().apply {
                put("read_at", isoTime)
            }

            val requestBuilder = Request.Builder()
                .url(url)
                .patch(bodyObj.toString().toRequestBody(JSON_MEDIA_TYPE))

            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }
            val response = client.newCall(requestBuilder.build()).execute()
            if (response.isSuccessful || response.code in 200..204) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("Failed to mark messages read (HTTP ${response.code})"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // Call Logs (Agora Voice History)
    // ========================================================================

    suspend fun logCallStart(jobId: String, callerId: String): Result<String> = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        try {
            val url = "$SUPABASE_URL/rest/v1/call_logs"
            val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())
            val resolvedCallerId = if (isValidUuid(callerId)) callerId else (getSession()?.userId ?: callerId)

            val bodyObj = JSONObject().apply {
                put("id", id)
                put("job_id", jobId)
                put("caller_id", resolvedCallerId)
                put("started_at", isoTime)
            }

            val requestBuilder = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA_TYPE))

            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }
            client.newCall(requestBuilder.build()).execute()
            Result.success(id)
        } catch (e: Exception) {
            Result.success(id)
        }
    }

    suspend fun logCallEnd(callId: String, durationSeconds: Int): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/rest/v1/call_logs?id=eq.$callId"
            val isoTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.format(java.util.Date())

            val bodyObj = JSONObject().apply {
                put("ended_at", isoTime)
                put("duration_seconds", durationSeconds)
            }

            val requestBuilder = Request.Builder()
                .url(url)
                .patch(bodyObj.toString().toRequestBody(JSON_MEDIA_TYPE))

            getValidAuthHeaders().forEach { (k, v) -> requestBuilder.addHeader(k, v) }
            client.newCall(requestBuilder.build()).execute()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reportJobDispute(
        jobId: String,
        reporterRole: String,
        category: String,
        description: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val reporterId = getSession()?.userId?.takeIf { isValidUuid(it) }
                ?: return@withContext Result.failure(SessionExpiredException("Please sign in to report an issue."))
            val payload = JSONObject().apply {
                put("job_id", jobId)
                put("reporter_id", reporterId)
                put("reporter_role", reporterRole.lowercase())
                put("category", category)
                put("description", description)
                put("status", "open")
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/job_disputes")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { resp ->
                if (resp.isSuccessful || resp.code in 200..204) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Failed to submit dispute (HTTP ${resp.code}): ${resp.body?.string().orEmpty()}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitGeneralIssueReport(
        reporterRole: String,
        category: String,
        description: String,
        reporterName: String = "",
        reporterPhone: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val reporterId = getSession()?.userId?.takeIf { isValidUuid(it) }
                ?: return@withContext Result.failure(SessionExpiredException("Please sign in to submit an issue report."))
            val payload = JSONObject().apply {
                put("reporter_id", reporterId)
                put("reporter_role", reporterRole.lowercase())
                put("category", category)
                put("description", description)
                if (reporterName.isNotBlank()) put("reporter_name", reporterName)
                if (reporterPhone.isNotBlank()) put("reporter_phone", reporterPhone)
                put("status", "open")
            }
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/issue_reports")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { resp ->
                if (resp.isSuccessful || resp.code in 200..204) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Failed to submit support report (HTTP ${resp.code}): ${resp.body?.string().orEmpty()}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ========================================================================
    // WhatsApp-First Authentication (Native Supabase Phone Auth + Send SMS Hook)
    // ========================================================================

    private fun parseAuthErrorMessage(bodyStr: String, fallback: String): String {
        return try {
            val json = JSONObject(bodyStr)
            listOf("msg", "error_description", "message", "error")
                .firstNotNullOfOrNull { key ->
                    json.optString(key, "").takeIf { it.isNotBlank() && it != "null" }
                } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Triggers OTP.com WhatsApp template verification via Edge Function `/functions/v1/send-otp`.
     * Stores only the server-issued `challengeId` bound to the normalized E.164 phone number.
     */
    suspend fun sendWhatsAppOtp(phone: String, locale: String = "en"): Result<Boolean> = withContext(Dispatchers.IO) {
        val e164 = OtpRemoteService.normalizePhone(phone)
        if (!OtpRemoteService.isValidPakistanOrE164(e164)) {
            return@withContext Result.failure(
                IOException("Please enter a valid Pakistani mobile number (+92 3XX XXXXXXX).")
            )
        }
        val result = otpRemoteService.sendOtp(
            phone = e164,
            locale = locale,
            deviceId = getOrCreateOtpDeviceId()
        )
        if (result.isSuccess) {
            val sendRes = result.getOrThrow()
            savePendingOtpChallenge(e164, sendRes.challengeId)
            Result.success(true)
        } else {
            val err = result.exceptionOrNull()
            android.util.Log.w("HomEaseSupabaseClient", "WhatsApp OTP dispatch rejected: ${err?.message}")
            Result.failure(err ?: IOException("Could not send WhatsApp verification code."))
        }
    }

    /**
     * Verifies the 6-digit OTP via `/functions/v1/verify-otp` for the server-issued `challengeId`
     * and establishes a genuine Supabase Auth session (access + refresh tokens) without duplicates.
     */
    suspend fun verifyWhatsAppOtp(phone: String, code: String): Result<OtpVerifyResult> = withContext(Dispatchers.IO) {
        val e164 = OtpRemoteService.normalizePhone(phone)
        val cleanCode = code.filter { it.isDigit() }
        if (cleanCode.length != 6) {
            return@withContext Result.failure(IOException("Please enter the 6-digit verification code."))
        }
        val challengeId = loadPendingOtpChallengeId(e164)
            ?: return@withContext Result.failure(
                IOException("Your verification session expired. Please request a new WhatsApp code.")
            )

        val verifyRes = otpRemoteService.verifyOtp(
            phone = e164,
            code = cleanCode,
            challengeId = challengeId
        )
        if (verifyRes.isFailure) {
            val err = verifyRes.exceptionOrNull()
            android.util.Log.w("HomEaseSupabaseClient", "WhatsApp OTP verify failed: ${err?.message}")
            return@withContext Result.failure(err ?: IOException("Incorrect or expired verification code."))
        }

        val payload = verifyRes.getOrThrow()
        val userId = payload.userId
        val accessToken = payload.accessToken
        val refreshToken = payload.refreshToken
        if (userId.isNullOrBlank() || accessToken.isNullOrBlank() || refreshToken.isNullOrBlank()) {
            return@withContext Result.failure(IOException("Authentication succeeded but session was incomplete."))
        }

        clearPendingOtpChallenge()

        // Persist genuine Supabase session so authenticated PostgREST profile checks succeed
        setSession(
            SupabaseSession(
                userId = userId,
                phone = payload.phone ?: e164,
                accessToken = accessToken,
                role = inMemorySession?.role ?: "customer",
                refreshToken = refreshToken
            )
        )

        val existingUser = getUserProfile(userId).getOrNull()
        val existingProvider = getProviderByPhone(e164).getOrNull()
            ?: getProviderOwnProfile(userId).getOrNull()
        val isNewUser = !payload.isNewUser || existingUser != null || existingProvider != null

        Result.success(
            OtpVerifyResult(
                isNewUser = !isNewUser,
                userId = userId,
                accessToken = accessToken,
                refreshToken = refreshToken,
                phone = payload.phone ?: e164
            )
        )
    }

    /**
     * Submits a diagnostic repair quote from the assigned provider on site via
     * `submit_job_quote_atomic`. Never alters agreed price until the customer approves.
     */
    suspend fun submitJobQuote(jobId: String, quotedRepairPriceRs: Int): Result<Boolean> = withContext(Dispatchers.IO) {
        if (quotedRepairPriceRs <= 0) {
            return@withContext Result.failure(IOException("Quote amount must be greater than Rs 0."))
        }
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/submit_job_quote_atomic"
            val rpcPayload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_quoted_repair_price_rs", quotedRepairPriceRs)
            }.toString()

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(rpcPayload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful && body == "true") {
                    Result.success(true)
                } else {
                    val err = parseAuthErrorMessage(body, "Unable to submit repair quote (HTTP ${response.code}).")
                    Result.failure(IOException(err))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Customer approves the authoritative provider-submitted diagnostic quote via
     * `approve_job_quote_atomic`. Backend enforces quote existence and authoritative amount.
     */
    suspend fun approveJobQuote(jobId: String, expectedQuotedPriceRs: Int? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/approve_job_quote_atomic"
            val rpcPayload = JSONObject().apply {
                put("p_job_id", jobId)
                if (expectedQuotedPriceRs != null) put("p_approved_price_rs", expectedQuotedPriceRs)
            }.toString()

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(rpcPayload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful && body == "true") {
                    Result.success(true)
                } else {
                    val err = parseAuthErrorMessage(body, "Unable to approve repair quote (HTTP ${response.code}).")
                    Result.failure(IOException(err))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class AgoraTokenResponse(
        val token: String,
        val channelName: String,
        val uid: Int,
        val expiresIn: Int,
        val appId: String = ""
    )

    /**
     * Associates a completed or active booking with a named household asset via `update_job_asset_name`.
     */
    suspend fun updateJobAssetName(jobId: String, assetName: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/update_job_asset_name"
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_asset_name", assetName.trim().take(80))
            }.toString()

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val body = response.body?.string().orEmpty().trim()
                if (response.isSuccessful) Result.success(body == "true")
                else Result.failure(IOException("Unable to update asset label (HTTP ${response.code})."))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches a short-lived Agora RTC voice token from the secure Supabase Edge Function
     * (/functions/v1/generate-agora-token) to keep the Agora master certificate off the client binary.
     */
    suspend fun fetchAgoraToken(channelName: String, jobId: String): Result<AgoraTokenResponse> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/functions/v1/generate-agora-token"
            val payload = JSONObject().apply {
                put("channelName", channelName)
                put("jobId", jobId)
            }.toString()

            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    val token = json.optString("token").ifBlank { null }
                    if (token != null) {
                        Result.success(
                            AgoraTokenResponse(
                                token = token,
                                channelName = json.optString("channelName", channelName),
                                uid = json.optInt("uid", 0),
                                expiresIn = json.optInt("expiresIn", 1800),
                                appId = json.optString("appId", "")
                            )
                        )
                    } else {
                        Result.failure(IOException(json.optString("error", "Voice token service returned empty token.")))
                    }
                } else {
                    val err = try {
                        JSONObject(bodyStr).optString("error", "Voice token service unavailable (HTTP ${response.code})")
                    } catch (_: Exception) {
                        "Voice token service unavailable (HTTP ${response.code})"
                    }
                    Result.failure(IOException(err))
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("HomEaseSupabaseClient", "Could not fetch remote Agora token")
            Result.failure(IOException("Voice calling unavailable: ${e.message}", e))
        }
    }

    /**
     * Permanently deletes the caller's authenticated HomEase account and personal PII
     * via the authenticated `delete-account` Edge Function.
     */
    suspend fun deleteAccount(): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val url = "$SUPABASE_URL/functions/v1/delete-account"
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(url)
                    .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) {
                return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            }
            execResult.getOrThrow().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    Result.success(true)
                } else {
                    val err = try {
                        JSONObject(bodyStr).optString("error", "Unable to delete account right now.")
                    } catch (_: Exception) {
                        "Unable to delete account right now (HTTP ${response.code})."
                    }
                    Result.failure(IOException(err))
                }
            }
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Unable to delete account right now.", e))
        }
    }

    /**
     * Fetches deterministic server-ranked offers via `rank_job_offers` RPC.
     */
    suspend fun fetchRankedJobOffers(
        jobId: String,
        strategy: String = "best_overall",
        maxPriceRs: Int? = null,
        minRating: Double? = null
    ): Result<List<com.example.data.model.ServerRankedOfferOverride>> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/rank_job_offers"
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_strategy", strategy)
                put("p_max_price_rs", maxPriceRs ?: JSONObject.NULL)
                put("p_min_rating", minRating ?: JSONObject.NULL)
                put("p_prior_provider_id", JSONObject.NULL)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Unable to rank offers (HTTP ${resp.code}): $raw"))
                }
                val arr = if (raw.startsWith("[")) JSONArray(raw) else JSONArray()
                val out = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val offerId = o.optString("offer_id", "").trim()
                        if (offerId.isEmpty()) continue
                        add(
                            com.example.data.model.ServerRankedOfferOverride(
                                offerId = offerId,
                                effectivePriceRs = o.optInt("effective_price_rs", 0),
                                priceScope = o.optString("price_scope", "full_job_offer"),
                                ratingCount = o.optInt("rating_count", 0),
                                completedJobs = o.optInt("completed_jobs", 0),
                                experienceYears = o.optInt("experience_years", 0),
                                distanceKm = if (o.has("distance_km") && !o.isNull("distance_km")) o.optDouble("distance_km") else null,
                                proximitySource = o.optString("proximity_source", "uncertain").takeIf { it != "null" },
                                isPriorProvider = o.optBoolean("is_prior_provider", false),
                                priorPositiveHistory = o.optBoolean("prior_positive_history", false),
                                eligible = o.optBoolean("eligible", true),
                                ineligibleReason = o.optString("ineligible_reason", "").takeIf { it.isNotBlank() && it != "null" },
                                meetsConstraints = o.optBoolean("meets_constraints", true),
                                constraintFailureReason = o.optString("constraint_failure_reason", "").takeIf { it.isNotBlank() && it != "null" },
                                score = o.optDouble("score", 0.0),
                                rankPosition = o.optInt("rank_position", i + 1),
                                isRecommended = o.optBoolean("is_recommended", false),
                                recommendationReason = o.optString("recommendation_reason", "").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    }
                }
                Result.success(out)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Enables a confirmed, time-bound, revocable Smart Booking policy atomically.
     */
    suspend fun enableSmartBookingPolicy(
        jobId: String,
        maxPriceRs: Int,
        minRating: Double? = null,
        strategy: String = "best_overall",
        maxWaitMinutes: Int = 30,
        requirePriorProvider: Boolean = false,
        priorProviderId: String? = null,
        createdBy: String = "manual_ui",
        autoNegotiate: Boolean = false
    ): Result<Pair<SmartBookingPolicySnapshot?, Boolean>> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/enable_smart_booking_policy_atomic"
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_max_price_rs", maxPriceRs)
                put("p_min_rating", minRating ?: JSONObject.NULL)
                put("p_strategy", strategy)
                put("p_require_same_schedule", true)
                put("p_preferred_prior_provider_id", priorProviderId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL)
                put("p_require_prior_provider", requirePriorProvider)
                put("p_max_wait_minutes", maxWaitMinutes.coerceIn(5, 240))
                put("p_conversation_id", JSONObject.NULL)
                put("p_created_by", createdBy)
                put("p_auto_negotiate", autoNegotiate)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    val msg = try {
                        JSONObject(raw).optString("message", "").ifBlank { raw }
                    } catch (_: Exception) { raw }
                    return@withContext Result.failure(IOException(msg.ifBlank { "Unable to enable Smart Booking" }))
                }
                val json = JSONObject(raw)
                val pObj = json.optJSONObject("policy")
                val policy = pObj?.let {
                    SmartBookingPolicySnapshot(
                        id = it.optString("id", ""),
                        jobId = it.optString("job_id", jobId),
                        status = it.optString("status", "active"),
                        maxPriceRs = it.optInt("max_price_rs", maxPriceRs),
                        minRating = if (it.has("min_rating") && !it.isNull("min_rating")) it.optDouble("min_rating") else null,
                        strategy = it.optString("strategy", strategy),
                        maxWaitMinutes = it.optInt("max_wait_minutes", maxWaitMinutes),
                        expiresAt = it.optString("expires_at", ""),
                        version = it.optInt("version", 1),
                        statusReason = it.optString("status_reason", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        selectedOfferId = it.optString("selected_offer_id", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        autoNegotiate = it.optBoolean("auto_negotiate", autoNegotiate),
                        negotiationState = it.optString("negotiation_state", "idle"),
                        negotiationCount = it.optInt("negotiation_count", 0)
                    )
                }
                val executed = json.optJSONObject("execution")?.optBoolean("executed", false) == true
                Result.success(policy to executed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Immediately stops an active Smart Booking policy without cancelling the open job.
     */
    suspend fun cancelSmartBookingPolicy(
        jobId: String,
        policyId: String? = null,
        reason: String = "Stopped by customer"
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/cancel_smart_booking_policy_atomic"
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_policy_id", policyId?.takeIf { isValidUuid(it) } ?: JSONObject.NULL)
                put("p_reason", reason)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Unable to stop Smart Booking (HTTP ${resp.code}): $raw"))
                val cancelled = JSONObject(raw).optBoolean("cancelled", false)
                Result.success(cancelled)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Fetches authoritative staged dispatch & latest Smart Booking policy state for a customer job.
     */
    suspend fun fetchCustomerDispatchStatus(jobId: String): Result<DispatchProgressSnapshot> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/get_customer_dispatch_status"
            val payload = JSONObject().apply { put("p_job_id", jobId) }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Dispatch status error (HTTP ${resp.code})"))
                val json = JSONObject(raw)
                val dr = json.optJSONObject("dispatch_run")
                val lp = json.optJSONObject("latest_policy")
                val policy = lp?.let {
                    SmartBookingPolicySnapshot(
                        id = it.optString("id", ""),
                        jobId = it.optString("job_id", jobId),
                        status = it.optString("status", "active"),
                        maxPriceRs = it.optInt("max_price_rs", 0),
                        minRating = if (it.has("min_rating") && !it.isNull("min_rating")) it.optDouble("min_rating") else null,
                        strategy = it.optString("strategy", "best_overall"),
                        maxWaitMinutes = it.optInt("max_wait_minutes", 30),
                        expiresAt = it.optString("expires_at", ""),
                        version = it.optInt("version", 1),
                        statusReason = it.optString("status_reason", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        selectedOfferId = it.optString("selected_offer_id", "").takeIf { s -> s.isNotBlank() && s != "null" },
                        autoNegotiate = it.optBoolean("auto_negotiate", false),
                        negotiationState = it.optString("negotiation_state", "idle"),
                        negotiationCount = it.optInt("negotiation_count", 0)
                    )
                }
                val negArr = json.optJSONArray("negotiation_events")
                val negEvents = buildList {
                    if (negArr != null) {
                        for (i in 0 until negArr.length()) {
                            val ev = negArr.optJSONObject(i) ?: continue
                            add(
                                NegotiationEventSnapshot(
                                    id = ev.optString("id", ""),
                                    eventType = ev.optString("event_type", ""),
                                    actor = ev.optString("actor", "system"),
                                    providerName = ev.optString("provider_name", "").takeIf { s -> s.isNotBlank() && s != "null" },
                                    amountRs = if (ev.has("amount_rs") && !ev.isNull("amount_rs")) ev.optInt("amount_rs") else null,
                                    previousAmountRs = if (ev.has("previous_amount_rs") && !ev.isNull("previous_amount_rs")) ev.optInt("previous_amount_rs") else null,
                                    summary = ev.optString("summary", ""),
                                    createdAt = ev.optString("created_at", "")
                                )
                            )
                        }
                    }
                }
                Result.success(
                    DispatchProgressSnapshot(
                        jobId = json.optString("job_id", jobId),
                        jobStatus = json.optString("job_status", "searching"),
                        assignmentSource = json.optString("assignment_source", "manual"),
                        pendingOffersCount = json.optInt("pending_offers_count", 0),
                        eligibleOnlineCount = json.optInt("eligible_online_count", 0),
                        currentStage = dr?.optInt("current_stage", 1) ?: 1,
                        stageRadiusKm = dr?.optDouble("stage_radius_km", 10.0) ?: 10.0,
                        maxRadiusKm = dr?.optDouble("max_radius_km", 40.0) ?: 40.0,
                        notifiedCountTotal = dr?.optInt("notified_count_total", 0) ?: 0,
                        dispatchStatus = dr?.optString("status", "active") ?: "active",
                        latestPolicy = policy,
                        negotiationStage = json.optString("negotiation_stage", "searching"),
                        activeCounteroffersCount = json.optInt("active_counteroffers_count", 0),
                        negotiationEvents = negEvents
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Provider responds to an autonomous HomEase counteroffer: accept | decline | revise.
     */
    suspend fun respondToHomeaseCounteroffer(
        offerId: String,
        action: String,
        expectedVersion: Int,
        revisedPriceRs: Int? = null,
        offerNote: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val rpcUrl = "$SUPABASE_URL/rest/v1/rpc/respond_to_homease_counteroffer_atomic"
            val payload = JSONObject().apply {
                put("p_offer_id", offerId)
                put("p_action", action.lowercase())
                put("p_expected_version", expectedVersion)
                put("p_revised_price_rs", revisedPriceRs ?: JSONObject.NULL)
                put("p_offer_note", offerNote?.takeIf { it.isNotBlank() }?.trim()?.take(240) ?: JSONObject.NULL)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url(rpcUrl)
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    val msg = try {
                        JSONObject(raw).optString("message", "").ifBlank { raw }
                    } catch (_: Exception) { raw }
                    return@withContext Result.failure(IOException(msg.ifBlank { "Unable to respond to counteroffer" }))
                }
                val out = JSONObject(raw)
                if (!out.optBoolean("success", true)) {
                    return@withContext Result.failure(IOException(out.optString("message", "Counteroffer is no longer valid.")))
                }
                Result.success(out)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchProviderDashboardSummary(): Result<ProviderDashboardSummary> = withContext(Dispatchers.IO) {
        try {
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/get_provider_dashboard_summary")
                    .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Dashboard summary error (HTTP ${resp.code}): $raw"))
                val obj = JSONObject(raw)
                val sched = obj.optJSONObject("schedule")
                val earn = obj.optJSONObject("earnings")
                val chk = obj.optJSONObject("onboarding_checklist")
                val offersObj = obj.optJSONObject("offers")
                val reasons = buildList {
                    val arr = obj.optJSONArray("no_jobs_reasons") ?: JSONArray()
                    for (i in 0 until arr.length()) arr.optString(i, "").takeIf { it.isNotBlank() }?.let { add(it) }
                }
                Result.success(
                    ProviderDashboardSummary(
                        hasProviderProfile = obj.optBoolean("has_provider_profile", false),
                        verificationStatus = obj.optString("verification_status", "pending"),
                        isApproved = obj.optBoolean("is_approved", false),
                        rejectionReason = obj.optString("rejection_reason", "").takeIf { it.isNotBlank() && it != "null" },
                        isOnline = obj.optBoolean("is_online", false),
                        availabilityWindow = obj.optString("availability_window", "all_day"),
                        serviceRadiusKm = obj.optInt("service_radius_km", 10),
                        avgRating = obj.optDouble("avg_rating", 0.0),
                        ratingCount = obj.optInt("rating_count", 0),
                        pendingOffersCount = offersObj?.optInt("pending_count", 0) ?: 0,
                        hasGpsFix = obj.optBoolean("has_gps_fix", false),
                        schedule = ProviderScheduleSummary(
                            todayAssignedCount = sched?.optInt("today_assigned_count", 0) ?: 0,
                            upcomingScheduledCount = sched?.optInt("upcoming_scheduled_count", 0) ?: 0,
                            activeAssignedCount = sched?.optInt("active_assigned_count", 0) ?: 0,
                            awaitingConfirmationCount = sched?.optInt("awaiting_confirmation_count", 0) ?: 0,
                            completedCount = sched?.optInt("completed_count", 0) ?: 0,
                            eligibleOpportunitiesCount = sched?.optInt("eligible_opportunities_count", 0) ?: 0
                        ),
                        earnings = ProviderEarningsSummary(
                            completedAgreedValueRs = earn?.optLong("completed_agreed_value_rs", 0L) ?: 0L,
                            awaitingConfirmationValueRs = earn?.optLong("awaiting_confirmation_value_rs", 0L) ?: 0L,
                            activePipelineValueRs = earn?.optLong("active_pipeline_value_rs", 0L) ?: 0L,
                            recordedInAppPaymentsRs = earn?.optLong("recorded_in_app_payments_rs", 0L) ?: 0L,
                            paymentStatusSummary = earn?.optString("payment_status_summary", "agreed_value_only_no_inapp_settlement_ledger")
                                ?: "agreed_value_only_no_inapp_settlement_ledger"
                        ),
                        onboardingChecklist = ProviderOnboardingChecklist(
                            hasProfilePhoto = chk?.optBoolean("has_profile_photo", false) ?: false,
                            hasCnicNumber = chk?.optBoolean("has_cnic_number", false) ?: false,
                            hasCnicFront = chk?.optBoolean("has_cnic_front", false) ?: false,
                            hasCnicBack = chk?.optBoolean("has_cnic_back", false) ?: false,
                            hasHomeAddress = chk?.optBoolean("has_home_address", false) ?: false,
                            hasCategories = chk?.optBoolean("has_categories", false) ?: false,
                            hasPayoutMethod = chk?.optBoolean("has_payout_method", false) ?: false
                        ),
                        noJobsReasons = reasons
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchProviderRankedOpportunities(
        category: String? = null,
        filter: String = "all"
    ): Result<List<ProviderRankedOpportunity>> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("p_category", category?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                put("p_filter", filter.ifBlank { "all" })
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/get_provider_ranked_opportunities")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) return@withContext Result.failure(IOException("Ranked opportunities error (HTTP ${resp.code}): $raw"))
                val arr = JSONArray(raw)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            ProviderRankedOpportunity(
                                id = o.optString("id", ""),
                                categoryId = o.optString("category_id", "plumbing"),
                                serviceTitle = o.optString("service_title", "Service"),
                                description = o.optString("description", ""),
                                cityArea = o.optString("city_area", ""),
                                budgetRs = o.optInt("budget_rs", 0),
                                bookingType = o.optString("booking_type", "custom_quote"),
                                diagnosticFeeRs = o.optInt("diagnostic_fee_rs", 0),
                                urgency = o.optString("urgency", "standard"),
                                preferredSchedule = o.optString("preferred_schedule", "").takeIf { it.isNotBlank() && it != "null" },
                                requestedDate = o.optString("requested_date", "").takeIf { it.isNotBlank() && it != "null" },
                                preferredTimeWindow = o.optString("preferred_time_window", "").takeIf { it.isNotBlank() && it != "null" },
                                distanceKm = if (o.has("distance_km") && !o.isNull("distance_km")) o.optDouble("distance_km") else null,
                                proximitySource = o.optString("proximity_source", "").takeIf { it.isNotBlank() && it != "null" },
                                matchScore = o.optDouble("match_score", 0.0),
                                matchReason = o.optString("match_reason", "").takeIf { it.isNotBlank() && it != "null" },
                                hasMyOffer = o.optBoolean("has_my_offer", false),
                                myOfferId = o.optString("my_offer_id", "").takeIf { it.isNotBlank() && it != "null" },
                                myOfferPriceRs = if (o.has("my_offer_price_rs") && !o.isNull("my_offer_price_rs")) o.optInt("my_offer_price_rs") else null,
                                myOfferStatus = o.optString("my_offer_status", "").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    }
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun advanceProviderJobStatusAtomic(
        jobId: String,
        nextStatus: String,
        etaNote: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("p_job_id", jobId)
                put("p_next_status", nextStatus)
                put("p_eta_note", etaNote?.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
            }.toString()
            val execResult = executeAuthenticated { headers ->
                Request.Builder()
                    .url("$SUPABASE_URL/rest/v1/rpc/advance_provider_job_status_atomic")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()
            }
            if (execResult.isFailure) return@withContext Result.failure(execResult.exceptionOrNull() ?: SessionExpiredException())
            execResult.getOrThrow().use { resp ->
                val raw = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException(parseAuthErrorMessage(raw, "Status update failed (HTTP ${resp.code})")))
                }
                Result.success(JSONObject(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

