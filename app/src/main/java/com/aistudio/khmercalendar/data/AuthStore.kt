package com.aistudio.khmercalendar.data

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Optional Calendar API account. The app works fully without one (all data is
 * stored on the device); signing in only turns on cloud sync.
 */
object AuthStore {
    private const val AUTH_FILE = "khmer_calendar_auth"
    private const val SESSION_KEY = "current_session"
    private const val LAST_USER_KEY = "last_active_user_id"
    private const val AUTH_BASE_URL = "https://api-calender-sigma.vercel.app/api/v1"
    private const val TIMEOUT_MS = 20_000
    private const val LOGOUT_TIMEOUT_MS = 8_000
    // Sign-in and registration were measured at 3–8 s on the server; allow a
    // slow answer rather than failing the login.
    private const val READ_TIMEOUT_MS = 60_000

    data class Session(
        val userId: String,
        val displayName: String,
        val email: String,
        val accessToken: String,
        val createdAt: String? = null
    )

    sealed class AuthResult {
        data class Success(val session: Session) : AuthResult()
        /** [message] is English; [messageKm] is the Khmer text for the same error. */
        data class Error(val message: String, val messageKm: String = message) : AuthResult()
    }

    sealed class DeleteAccountResult {
        /** The server deleted the account and its data; the local session is gone. */
        data object Deleted : DeleteAccountResult()
        /**
         * The server cannot delete the account by itself (no self-service route,
         * or it refused). The user should send a deletion request instead.
         */
        data object RequestByEmail : DeleteAccountResult()
        data class Failed(val message: String, val messageKm: String) : DeleteAccountResult()
    }

    /** A non-2xx answer from the API. */
    internal class HttpError(val code: Int, val body: String, val vercelMitigated: String?) :
        IOException("HTTP $code: ${body.take(200)}") {
        /** Vercel's firewall asked for a browser challenge, which the app cannot solve. */
        val isChallenge: Boolean
            get() = vercelMitigated.equals("challenge", ignoreCase = true) ||
                body.contains("\"challenge\"")
    }

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun prefs(c: Context) = c.getSharedPreferences(AUTH_FILE, Context.MODE_PRIVATE)

    fun currentSession(c: Context): Session? =
        prefs(c).getString(SESSION_KEY, null)?.let(::parseSession)

    fun isSignedIn(c: Context): Boolean = currentSession(c) != null

    suspend fun register(
        c: Context,
        firstName: String,
        lastName: String,
        email: String,
        password: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = normalizeEmail(email)
        if (cleanEmail.isBlank()) return@withContext AuthResult.Error("Email is required", "សូមបញ្ចូលអ៊ីមែល")
        if (password.length < 8) {
            return@withContext AuthResult.Error(
                "Password must be at least 8 characters",
                "ពាក្យសម្ងាត់ត្រូវមានយ៉ាងហោចណាស់ ៨ តួ"
            )
        }
        val displayName = listOf(firstName.trim(), lastName.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { cleanEmail.substringBefore("@") }

        runCatching {
            val body = request(
                "POST",
                "/auth/register",
                payload = JSONObject()
                    .put("name", displayName)
                    .put("email", cleanEmail)
                    .put("password", password)
            )
            activateSession(c, parseAuthSession(body))
        }.getOrElse { authError(it, isSignIn = false) }
    }

    suspend fun signIn(c: Context, email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val cleanEmail = normalizeEmail(email)
        if (cleanEmail.isBlank()) return@withContext AuthResult.Error("Email is required", "សូមបញ្ចូលអ៊ីមែល")
        if (password.isBlank()) return@withContext AuthResult.Error("Password is required", "សូមបញ្ចូលពាក្យសម្ងាត់")

        runCatching {
            val body = request(
                "POST",
                "/auth/login",
                payload = JSONObject()
                    .put("email", cleanEmail)
                    .put("password", password)
            )
            activateSession(c, parseAuthSession(body))
        }.getOrElse { authError(it, isSignIn = true) }
    }

    /**
     * Sign out on this device. Local data stays on the phone, so the app keeps
     * working as before; it simply stops syncing. The server token is revoked in
     * the background (best effort: an offline sign-out still succeeds locally).
     */
    fun signOut(c: Context) {
        val token = currentSession(c)?.accessToken
        prefs(c).edit().remove(SESSION_KEY).apply()
        setInMemorySession(null)
        // Anything created while signed out is uploaded on the next sign-in.
        SyncRepository.resetInitialSync(c)
        if (!token.isNullOrBlank()) {
            backgroundScope.launch {
                runCatching { request("POST", "/auth/logout", token = token, timeoutMs = LOGOUT_TIMEOUT_MS) }
            }
        }
    }

    /**
     * Ask the server to delete the signed-in account and all of its synced data
     * (`DELETE /auth/me`). On success the local session is forgotten; the caller
     * should then erase the local copy of the user's data.
     */
    suspend fun deleteAccount(c: Context): DeleteAccountResult = withContext(Dispatchers.IO) {
        val session = currentSession(c)
            ?: return@withContext DeleteAccountResult.Failed("You are not signed in", "អ្នកមិនទាន់បានចូលគណនីទេ")
        runCatching { request("DELETE", "/auth/me", token = session.accessToken) }
            .fold(
                onSuccess = {
                    forgetAccount(c)
                    DeleteAccountResult.Deleted
                },
                onFailure = { error ->
                    when {
                        error is HttpError && error.isChallenge -> DeleteAccountResult.Failed(
                            "The server is busy. Please try again in a minute.",
                            "ម៉ាស៊ីនមេកំពុងរវល់។ សូមព្យាយាមម្តងទៀតក្នុងរយៈពេលមួយនាទី។"
                        )
                        error is HttpError -> DeleteAccountResult.RequestByEmail
                        else -> DeleteAccountResult.Failed(
                            "Cannot reach the server. Check your internet connection.",
                            "មិនអាចភ្ជាប់ទៅម៉ាស៊ីនមេបានទេ។ សូមពិនិត្យអ៊ីនធឺណិតរបស់អ្នក។"
                        )
                    }
                }
            )
    }

    /** Remove the session and the remembered account id from this device. */
    fun forgetAccount(c: Context) {
        prefs(c).edit().remove(SESSION_KEY).remove(LAST_USER_KEY).apply()
        setInMemorySession(null)
    }

    fun clearForTests(c: Context) {
        prefs(c).edit().clear().apply()
        setInMemorySession(null)
    }

    fun authHeaders(): Map<String, String> {
        val session = inMemorySession ?: return emptyMap()
        return mapOf(
            "Authorization" to "Bearer ${session.accessToken}",
            "X-Calendar-User-Id" to session.userId,
            "X-Calendar-User-Email" to session.email
        )
    }

    fun setInMemorySession(session: Session?) {
        inMemorySession = session
    }

    suspend fun fetchProfile(c: Context, accessToken: String): Session? = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(request("GET", "/auth/me", token = accessToken))
            val dataObj = root.optJSONObject("data") ?: root
            val user = dataObj.optJSONObject("user") ?: dataObj
            val userId = user.opt("id")?.toString()?.trim().orEmpty()
            val email = user.optString("email").trim()
            val name = user.optString("name").trim().ifBlank { email.substringBefore("@") }
            val createdAt = user.optString("createdAt").ifBlank { user.optString("created_at") }.trim()
            Session(
                userId = userId,
                displayName = name,
                email = email,
                accessToken = accessToken,
                createdAt = createdAt.takeIf { it.isNotBlank() }
            )
        }.getOrNull()
    }

    private var inMemorySession: Session? = null

    internal fun saveSessionForTests(c: Context, session: Session): AuthResult =
        activateSession(c, session)

    private fun activateSession(c: Context, session: Session): AuthResult {
        val userId = session.userId
        val p = prefs(c)
        val previousUserId = p.getString(LAST_USER_KEY, null)
        if (previousUserId != null && previousUserId != userId) {
            // Another account used this phone before: never upload its data
            // into this one, and stop its reminders from firing.
            LocalData.eraseAll(c)
        }
        p.edit()
            .putString(LAST_USER_KEY, userId)
            .putString(SESSION_KEY, sessionJson(session).toString())
            .apply()
        setInMemorySession(session)
        return AuthResult.Success(session)
    }

    private fun parseSession(raw: String): Session? = runCatching {
        val o = JSONObject(raw)
        if (!o.optBoolean("api_authenticated", false)) return@runCatching null
        Session(
            userId = o.optString("user_id"),
            displayName = o.optString("display_name"),
            email = o.optString("email"),
            accessToken = o.optString("access_token"),
            createdAt = o.optString("created_at").takeIf { it.isNotBlank() }
        ).takeIf { it.userId.isNotBlank() && it.accessToken.isNotBlank() }
    }.getOrNull()

    private fun sessionJson(session: Session): JSONObject = JSONObject()
        .put("user_id", session.userId)
        .put("display_name", session.displayName)
        .put("email", session.email)
        .put("access_token", session.accessToken)
        .put("created_at", session.createdAt)
        .put("api_authenticated", true)

    private fun normalizeEmail(email: String): String = email.trim().lowercase()

    /**
     * Send one request to the auth API and return the response body.
     * Throws [HttpError] for a non-2xx answer and [IOException] for network errors.
     */
    private fun request(
        method: String,
        path: String,
        token: String? = null,
        payload: JSONObject? = null,
        timeoutMs: Int = READ_TIMEOUT_MS
    ): String {
        val conn = (URL(AUTH_BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = minOf(TIMEOUT_MS, timeoutMs)
            readTimeout = timeoutMs
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KhmerCalendarAndroid/1.0")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }

        try {
            if (payload != null) {
                conn.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(payload.toString()) }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) throw HttpError(code, body, conn.getHeaderField("x-vercel-mitigated"))
            if (body.isNotBlank() && !body.trimStart().startsWith("{")) {
                throw IOException("Authentication API returned an invalid response")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun parseAuthSession(body: String): Session {
        val data = JSONObject(body).getJSONObject("data")
        val user = data.getJSONObject("user")
        val token = data.optString("token").trim()
        val userId = user.opt("id")?.toString()?.trim().orEmpty()
        val email = user.optString("email").trim()
        val name = user.optString("name").trim().ifBlank { email.substringBefore("@") }
        val createdAt = user.optString("createdAt").ifBlank { user.optString("created_at") }.trim()
        return Session(
            userId = userId,
            displayName = name,
            email = email,
            accessToken = token,
            createdAt = createdAt.takeIf { it.isNotBlank() }
        )
    }

    /** Turn a failed sign-in/registration into a message the user can act on. */
    internal fun authError(error: Throwable, isSignIn: Boolean): AuthResult.Error {
        if (error !is HttpError) {
            return when {
                error is IOException -> AuthResult.Error(
                    "Cannot reach the server. Check your internet connection.",
                    "មិនអាចភ្ជាប់ទៅម៉ាស៊ីនមេបានទេ។ សូមពិនិត្យអ៊ីនធឺណិតរបស់អ្នក។"
                )
                isSignIn -> AuthResult.Error("Sign-in failed", "ការចូលគណនីមិនបានសម្រេច")
                else -> AuthResult.Error("Registration failed", "ការចុះឈ្មោះមិនបានសម្រេច")
            }
        }
        val server = serverMessage(error.body)
        return when {
            error.isChallenge -> AuthResult.Error(
                "The server is busy. Please try again in a minute.",
                "ម៉ាស៊ីនមេកំពុងរវល់។ សូមព្យាយាមម្តងទៀតក្នុងរយៈពេលមួយនាទី។"
            )
            error.code == 401 || error.code == 403 -> AuthResult.Error(
                "Incorrect email or password",
                "អ៊ីមែល ឬពាក្យសម្ងាត់មិនត្រឹមត្រូវ"
            )
            error.code == 409 -> server?.let { AuthResult.Error(it) } ?: AuthResult.Error(
                "An account already exists for this email",
                "មានគណនីប្រើអ៊ីមែលនេះរួចហើយ"
            )
            // The API returns 422 for both duplicate-email and validation errors (e.g. a
            // password that's too short) with a human-readable "message": show it as is.
            error.code == 422 -> server?.let { AuthResult.Error(it) } ?: AuthResult.Error(
                "Please check your account details",
                "សូមពិនិត្យព័ត៌មានគណនីរបស់អ្នក"
            )
            error.code == 429 -> AuthResult.Error(
                "Too many attempts. Please wait a minute and try again.",
                "ព្យាយាមច្រើនដងពេក។ សូមរង់ចាំមួយនាទី រួចព្យាយាមម្តងទៀត។"
            )
            error.code >= 500 -> AuthResult.Error(
                "The server had a problem. Please try again later.",
                "ម៉ាស៊ីនមេមានបញ្ហា។ សូមព្យាយាមម្តងទៀតនៅពេលក្រោយ។"
            )
            isSignIn -> AuthResult.Error("Sign-in failed", "ការចូលគណនីមិនបានសម្រេច")
            else -> AuthResult.Error("Registration failed", "ការចុះឈ្មោះមិនបានសម្រេច")
        }
    }

    private fun serverMessage(body: String): String? = runCatching {
        JSONObject(body).optString("message").trim().takeIf { it.isNotBlank() }
    }.getOrNull()
}
