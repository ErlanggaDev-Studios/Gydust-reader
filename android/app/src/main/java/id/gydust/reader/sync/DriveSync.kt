package id.gydust.reader.sync

import android.app.Activity
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import id.gydust.reader.BuildConfig
import id.gydust.reader.MainActivity
import id.gydust.reader.data.ImportException
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.data.applyGydustBackup
import id.gydust.reader.data.parseGydustBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

data class DriveSyncState(
    val signedIn: Boolean = false,
    val busy: Boolean = false,
    val lastSyncAt: Long = 0L,
    val lastMessage: String = "",
    val lastError: String = "",
    val bookCount: Int = 0,
    val browserWaiting: Boolean = false,
)

object DriveAuth {
    const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val WEB_CLIENT_ID = "91905330576-bscfjfjqeg6ht6k91hjekj3tt10o0dj9.apps.googleusercontent.com"
    /** OAuth client Desktop di project Google Cloud "Gydust Projects" yang sama, untuk login cadangan lewat peramban. */
    const val DESKTOP_CLIENT_ID = "91905330576-4ku4q4qaeo1jc46uekca44rgeoek3fch.apps.googleusercontent.com"
    const val FILE_NAME = "libratamentum.json"

    /**
     * Reader hanya butuh access token di perangkat ini untuk scope drive.appdata.
     * requestOfflineAccess(serverClientId) sengaja tidak dipakai: method itu meminta
     * server auth code untuk refresh token di server, tidak dipakai aplikasi, dan
     * untuk drive.appdata + client Web bisa menambah kegagalan Play Services
     * (kode 8/13/14/17). Jalur utama login ada di [BrowserOAuth]; Authorization API
     * ini hanya cadangan.
     */
    fun request(): AuthorizationRequest =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE)))
            .build()
}

class DriveSync(private val context: Context, private val store: ReaderStore) {
    private val prefs = context.getSharedPreferences("gydust-reader-drive", Context.MODE_PRIVATE)
    private val vault = RefreshVault(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private var browserLoginJob: Job? = null
<<<<<<< Updated upstream
    private val stateLock = Any()
=======
    @Volatile private var browserCallbackReceived = false
>>>>>>> Stashed changes

    private val _state = MutableStateFlow(
        DriveSyncState(
            signedIn = prefs.getBoolean("signedIn", false),
            lastSyncAt = prefs.getLong("lastSyncAt", 0L),
            lastMessage = prefs.getString("lastMessage", "").orEmpty(),
            bookCount = prefs.getInt("bookCount", 0),
        )
    )
    val state: StateFlow<DriveSyncState> = _state.asStateFlow()

    private sealed interface RefreshResult {
        data class Success(val token: String) : RefreshResult
        data object Expired : RefreshResult
        data class Failed(val message: String) : RefreshResult
    }

    /** Status login dan sync hanya dibaca dari StateFlow agar tidak menyimpang dari prefs. */
    fun isSignedIn(): Boolean = _state.value.signedIn

    /** Satu-satunya pintu ubah state: StateFlow dan field persisten selalu diperbarui bersama. */
    private fun updateState(transform: (DriveSyncState) -> DriveSyncState): DriveSyncState {
        synchronized(stateLock) {
            val next = transform(_state.value)
            prefs.edit()
                .putBoolean("signedIn", next.signedIn)
                .putLong("lastSyncAt", next.lastSyncAt)
                .putString("lastMessage", next.lastMessage)
                .putInt("bookCount", next.bookCount)
                .apply()
            _state.value = next
            return next
        }
    }

    private fun setError(message: String) {
        updateState { it.copy(busy = false, lastMessage = "", lastError = message) }
    }

    fun reportError(message: String) {
        setError(message)
    }

    private fun clearToken() {
        prefs.edit().remove("token").putLong("tokenExpiresAt", 0L).apply()
    }

    private fun tokenOrNull(): String? {
        val token = prefs.getString("token", "").orEmpty()
        val expiresAt = prefs.getLong("tokenExpiresAt", 0L)
        val valid = token.isNotBlank() && expiresAt > System.currentTimeMillis() + 30_000
        if (!valid && (token.isNotBlank() || expiresAt != 0L)) clearToken()
        return token.takeIf { valid }
    }

    private fun saveToken(token: String, ttlMs: Long = DEFAULT_TOKEN_TTL_MS) {
        prefs.edit()
            .putString("token", token)
            .putLong("tokenExpiresAt", System.currentTimeMillis() + ttlMs)
            .apply()
<<<<<<< Updated upstream
        updateState { it.copy(signedIn = true, browserWaiting = false, lastError = "") }
=======
        _state.update { it.copy(signedIn = true, lastError = "") }
>>>>>>> Stashed changes
    }

    /** Token kedaluwarsa dan tidak bisa diperpanjang: sesi ditutup konsisten di StateFlow dan token. */
    private fun markSessionExpired(message: String) {
        clearToken()
        vault.clear()
        updateState {
            it.copy(
                signedIn = false,
                busy = false,
                browserWaiting = false,
                lastMessage = "",
                lastError = message,
            )
        }
    }

    private suspend fun refreshAccessToken(): RefreshResult {
        if (!isSignedIn()) return RefreshResult.Expired
        val refresh = vault.read() ?: return RefreshResult.Expired
        var ttlMs = DEFAULT_TOKEN_TTL_MS
        val result = withContext(Dispatchers.IO) {
            try {
                Result.success(
                    BrowserOAuth.refresh(
                        DriveAuth.DESKTOP_CLIENT_ID,
                        BuildConfig.GOOGLE_CLIENT_SECRET.trim(),
                        refresh,
                        onExpiresInMs = { ttlMs = it },
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }
        if (!isSignedIn()) return RefreshResult.Expired
        if (result.isFailure) {
            val error = result.exceptionOrNull() ?: IOException("Refresh gagal")
            return RefreshResult.Failed(friendlyMessage(error))
        }
        val fresh = result.getOrNull()
<<<<<<< Updated upstream
        if (fresh == null) {
            vault.clear()
            return RefreshResult.Expired
        }
        saveToken(fresh, ttlMs)
        return RefreshResult.Success(fresh)
=======
        if (fresh == null) vault.clear() else saveToken(fresh, ttlMs)
        return fresh
    }

    private fun setStatus(message: String = _state.value.lastMessage, error: String = "", busy: Boolean = false) {
        _state.update { it.copy(busy = busy, lastMessage = message, lastError = error) }
        prefs.edit().putString("lastMessage", message).apply()
>>>>>>> Stashed changes
    }

    /** Dipanggil setelah token dari Authorization API diterima. */
    fun acceptTokenAndSync(token: String, ttlMs: Long = DEFAULT_TOKEN_TTL_MS) {
        saveToken(token, ttlMs)
        scope.launch { syncWithToken(token) }
    }

    private fun missingAccessMessage(): String =
        "Akun Google ini tidak memberi izin akses Google Drive. Coba akun lain atau izinkan akses saat diminta."

    private fun statusName(code: Int): String = when (code) {
        1 -> "SERVICE_MISSING"
        2 -> "SERVICE_VERSION_UPDATE_REQUIRED"
        3 -> "SERVICE_DISABLED"
        4 -> "SIGN_IN_REQUIRED"
        5 -> "INVALID_ACCOUNT"
        6 -> "RESOLUTION_REQUIRED"
        7 -> "NETWORK_ERROR"
        8 -> "INTERNAL_ERROR"
        10 -> "DEVELOPER_ERROR"
        13 -> "ERROR"
        14 -> "INTERRUPTED"
        15 -> "TIMEOUT"
        16 -> "CANCELED"
        17 -> "API_NOT_CONNECTED"
        else -> "STATUS_$code"
    }

    /** Pesan jelas untuk kegagalan Google Authorization API, selalu dengan kode status asli. */
    private fun authErrorMessage(e: Throwable): String {
        val code = (e as? ApiException)?.statusCode
        val raw = e.localizedMessage?.trim().orEmpty()
        val detail = listOfNotNull(
            code?.let { "kode $it (${statusName(it)})" },
            raw.takeIf { it.isNotBlank() },
        ).joinToString(" — ")
        fun withDetail(base: String): String = if (detail.isBlank()) base else "$base Detail: $detail."
        return when {
            code == 16 || raw.contains("canceled", true) || raw.contains("cancelled", true) ->
                withDetail("Izin Google Drive dibatalkan.")
            code == 4 || raw.contains("SIGN_IN_REQUIRED", true) || raw.contains("No credentials", true) ||
                raw.contains("no accounts", true) ->
                withDetail("Belum ada akun Google yang bisa dipakai di perangkat ini. Tambahkan akun Google di Setelan HP, lalu coba lagi.")
            code == 7 || code == 15 || raw.contains("NETWORK_ERROR", true) || raw.contains("timeout", true) ->
                withDetail("Tidak bisa terhubung ke Google. Periksa internet lalu coba lagi.")
            code == 1 || code == 2 || code == 3 ->
                withDetail("Layanan Google Play Services tidak tersedia atau perlu diperbarui.")
            code == 10 || raw.contains("DEVELOPER_ERROR", true) || raw.contains("28444") ->
                withDetail("Konfigurasi Google Cloud belum cocok (client ID Android dan SHA-1). Hubungi Putra.")
            code == 8 || code == 13 || code == 14 || code == 17 ->
                withDetail("Layanan Google sedang bermasalah. Coba lagi beberapa saat.")
            raw.isNotBlank() -> withDetail("Izin Google Drive gagal.")
            else -> withDetail("Izin Google Drive gagal. Coba lagi.")
        }
    }

    /**
     * Minta izin Google Drive langsung lewat Authorization API (tanpa Credential Manager / ID token).
     * Bila perlu persetujuan pengguna, kembalikan pendingIntent lewat onResolution.
     */
    fun requestAuthorization(
        activity: Activity,
        onResolution: (IntentSender) -> Unit,
        onError: (String) -> Unit,
        onAuthorized: () -> Unit = {},
    ) {
        Identity.getAuthorizationClient(activity)
            .authorize(DriveAuth.request())
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pending = result.pendingIntent
                    if (pending != null) {
                        updateState { it.copy(busy = false, lastMessage = "Menunggu izin Google Drive…", lastError = "") }
                        onResolution(pending.intentSender)
                    } else {
                        onError("Google Drive tidak memberi jendela izin. Coba lagi.")
                    }
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        onAuthorized()
                        vault.clear()
                        acceptTokenAndSync(token)
                    } else {
                        onError(missingAccessMessage())
                    }
                }
            }
            .addOnFailureListener { e ->
                onError(authErrorMessage(e))
            }
    }

    /**
     * Login cadangan gaya Gydust Android: buka peramban ke OAuth Desktop + loopback 127.0.0.1:53682.
     * Kode otorisasi ditukar menjadi access token, lalu alur sync baca saja yang sama dipakai.
     */
    fun signInWithBrowser() {
        if (browserLoginJob?.isActive == true) return
<<<<<<< Updated upstream
        clearToken()
        updateState {
            it.copy(
                signedIn = false,
                busy = false,
                browserWaiting = true,
                lastError = "",
                lastMessage = "Membuka peramban untuk izin Google…",
            )
        }
=======
        browserCallbackReceived = false
        _state.update { it.copy(browserWaiting = true, lastError = "") }
        setStatus(message = "Membuka peramban untuk izin Google…")
>>>>>>> Stashed changes
        val keepAlive = Intent(context, LoginService::class.java)
        browserLoginJob = scope.launch {
            try {
                val clientId = DriveAuth.DESKTOP_CLIENT_ID
                val clientSecret = BuildConfig.GOOGLE_CLIENT_SECRET.trim()
                val verifier = BrowserOAuth.codeVerifier()
                val state = BrowserOAuth.randomState()
                val url = BrowserOAuth.authorizeUrl(clientId, BrowserOAuth.codeChallenge(verifier), state)
                updateState { it.copy(busy = false, lastMessage = "Menunggu izin Google di peramban…", lastError = "") }
                var tokenTtlMs = DEFAULT_TOKEN_TTL_MS
                val token = withContext(Dispatchers.IO) {
                    runInterruptible {
                        BrowserOAuth.waitForCode(
                            authUrl = url,
                            expectedState = state,
                            openBrowser = { address ->
                                context.startService(keepAlive)
                                if (!openBrowser(address)) {
                                    throw BrowserOAuthException("Peramban tidak bisa dibuka. Pasang peramban lalu coba lagi.")
                                }
                            },
                            onCallback = {
                                browserCallbackReceived = true
                                returnToApp()
                            },
                            exchangeCode = { code ->
                                updateState { it.copy(busy = false, lastMessage = "Menukar token Google…", lastError = "") }
                                BrowserOAuth.exchange(
                                    clientId,
                                    clientSecret,
                                    code,
                                    verifier,
                                    onRefreshToken = { vault.write(it) },
                                    onExpiresInMs = { tokenTtlMs = it },
                                )
                            },
                        )
                    }
                }
<<<<<<< Updated upstream
                acceptTokenAndSync(token, tokenTtlMs)
            } catch (e: CancellationException) {
                updateState {
                    if (it.browserWaiting) {
                        it.copy(browserWaiting = false, busy = false, lastMessage = "Login lewat peramban dibatalkan.", lastError = "")
                    } else {
                        it.copy(browserWaiting = false, busy = false)
                    }
                }
=======
                _state.update { it.copy(browserWaiting = false) }
                acceptTokenAndSync(token, tokenTtlMs)
            } catch (e: CancellationException) {
                _state.update { it.copy(browserWaiting = false, busy = false) }
                setStatus(message = "Login lewat peramban dibatalkan.", error = "")
>>>>>>> Stashed changes
                throw e
            } catch (e: Throwable) {
                val msg = when (e) {
                    is BrowserOAuthException -> e.message ?: "Login lewat peramban gagal. Coba lagi."
                    else -> "Login lewat peramban gagal: ${e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName}"
                }
<<<<<<< Updated upstream
                updateState { it.copy(browserWaiting = false, busy = false, lastMessage = "", lastError = msg) }
=======
                _state.update { it.copy(browserWaiting = false, busy = false) }
                setStatus(error = msg)
>>>>>>> Stashed changes
            } finally {
                context.stopService(keepAlive)
            }
        }
    }

    fun cancelBrowserLogin() {
        browserCallbackReceived = false
        browserLoginJob?.cancel()
        browserLoginJob = null
    }

    /** Batalkan login peramban bila pengguna kembali tanpa menyelesaikan izin. */
    private fun cancelBrowserLoginIfAbandoned() {
        if (browserLoginJob?.isActive != true) return
        if (!browserCallbackReceived) cancelBrowserLogin()
    }

    var host: java.lang.ref.WeakReference<android.app.Activity>? = null

    /** Tab 85% layar: aplikasi tetap terlihat di belakangnya, sehingga tidak dibekukan. */
    private fun openBrowser(url: String): Boolean = runCatching {
        val plain = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = host?.get()
        if (activity == null) {
            context.startActivity(plain)
        } else {
            activity.runOnUiThread {
                runCatching {
                    val height = (activity.resources.displayMetrics.heightPixels * 0.85).toInt()
                    val tab = CustomTabsIntent.Builder()
                        .setInitialActivityHeightPx(height, CustomTabsIntent.ACTIVITY_HEIGHT_FIXED)
                        .build()
                    tab.intent.data = Uri.parse(url)
                    activity.startActivityForResult(tab.intent, 1001)
                }.onFailure { runCatching { context.startActivity(plain) } }
            }
        }
        true
    }.getOrDefault(false)

    /** Bawa aplikasi kembali ke depan setelah peramban mengirim balasan loopback. */
    private fun returnToApp() {
        runCatching {
            val intent = Intent(context, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
            context.startActivity(intent)
        }
    }

    /** Baca hasil jendela izin Google Drive (ActivityResult). */
    fun handleAuthorizationResult(activity: Activity, data: Intent?): String? {
        if (data == null) return "Izin Google Drive dibatalkan."
        return try {
            val result = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                val msg = missingAccessMessage()
                setError(msg)
                msg
            } else {
                vault.clear()
                acceptTokenAndSync(token)
                null
            }
        } catch (e: Throwable) {
            val msg = authErrorMessage(e)
            setError(msg)
            msg
        }
    }

    /** Tombol "Sinkronkan sekarang". Token masih berlaku dipakai langsung; bila tidak, minta izin ulang. */
    fun syncNow(
        activity: Activity,
        onResolution: (IntentSender) -> Unit,
        onError: (String) -> Unit,
    ) {
        if (!isSignedIn()) {
            onError("Masuk dengan Google dulu untuk menarik backup.")
            return
        }
        val token = tokenOrNull()
        if (token != null) {
            scope.launch { syncWithToken(token) }
        } else {
            scope.launch {
                when (val refreshed = refreshAccessToken()) {
                    is RefreshResult.Success -> syncWithToken(refreshed.token)
                    is RefreshResult.Expired -> if (isSignedIn()) signInWithBrowser()
                    is RefreshResult.Failed -> if (isSignedIn()) setError(refreshed.message)
                }
            }
        }
    }

    /** Tarik otomatis tanpa jendela izin. Bila sesi habis, status login ikut ditutup dan pesan pasif dipasang. */
    fun silentPull(activity: Activity?) {
        if (!isSignedIn()) return
        if (_state.value.busy) return
        val token = tokenOrNull()
        if (token != null) {
            scope.launch { syncWithToken(token) }
            return
        }
        if (vault.read() != null) {
            scope.launch {
                when (val refreshed = refreshAccessToken()) {
                    is RefreshResult.Success -> syncWithToken(refreshed.token)
                    is RefreshResult.Expired -> if (isSignedIn()) {
                        markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
                    }
                    is RefreshResult.Failed -> if (isSignedIn()) {
                        updateState { it.copy(busy = false, lastMessage = refreshed.message, lastError = "") }
                    }
                }
            }
            return
        }
        if (activity == null) {
            if (isSignedIn()) markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
            return
        }
        Identity.getAuthorizationClient(activity)
            .authorize(DriveAuth.request())
            .addOnSuccessListener { result ->
                if (!isSignedIn()) return@addOnSuccessListener
                if (result.hasResolution()) {
                    markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
                } else {
                    val fresh = result.accessToken
                    if (!fresh.isNullOrBlank()) {
                        saveToken(fresh)
                        scope.launch { syncWithToken(fresh) }
                    } else {
                        markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
                    }
                }
            }
            .addOnFailureListener {
                if (isSignedIn()) markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
            }
    }

    fun disconnect() {
<<<<<<< Updated upstream
        cancelBrowserLogin()
=======
        browserCallbackReceived = false
>>>>>>> Stashed changes
        vault.clear()
        prefs.edit()
            .remove("token")
            .putLong("tokenExpiresAt", 0L)
            .remove("lastAppliedDocId")
            .apply()
<<<<<<< Updated upstream
        updateState {
=======
        cancelBrowserLogin()
        _state.update {
>>>>>>> Stashed changes
            it.copy(
                signedIn = false,
                busy = false,
                lastError = "",
                lastMessage = "Akun diputuskan di perangkat ini.",
                browserWaiting = false,
            )
        }
    }

    private suspend fun syncWithToken(token: String, allowRefreshRetry: Boolean = true) {
        if (_state.value.busy) return
<<<<<<< Updated upstream
        if (!isSignedIn()) return
        updateState { it.copy(busy = true, lastError = "", lastMessage = "Menyinkronkan…") }
=======
        _state.update { it.copy(busy = true, lastError = "", lastMessage = "Menyinkronkan…") }
>>>>>>> Stashed changes
        try {
            val outcome = withContext(Dispatchers.IO) { pullAndApply(token) }
            if (!isSignedIn()) {
                updateState { it.copy(busy = false) }
                return
            }
            val now = System.currentTimeMillis()
            if (outcome.lastDocId != null) {
                prefs.edit().putString("lastAppliedDocId", outcome.lastDocId).apply()
            }
<<<<<<< Updated upstream
            updateState {
=======
            _state.update {
>>>>>>> Stashed changes
                it.copy(
                    busy = false,
                    signedIn = true,
                    lastSyncAt = now,
                    lastMessage = outcome.message,
                    lastError = "",
                    bookCount = outcome.bookCount,
<<<<<<< Updated upstream
                    browserWaiting = false,
                )
=======
                )
            }
        } catch (e: Throwable) {
            val message = friendlyMessage(e)
            _state.update { it.copy(busy = false, lastError = message) }
            prefs.edit().putString("lastMessage", "").apply()
            if (message.contains("Sesi Google habis")) {
                prefs.edit().remove("token").putLong("tokenExpiresAt", 0L).apply()
>>>>>>> Stashed changes
            }
        } catch (e: CancellationException) {
            updateState { it.copy(busy = false) }
            throw e
        } catch (e: Throwable) {
            if (!isSignedIn()) {
                updateState { it.copy(busy = false) }
                return
            }
            if (e is DriveHttpException && e.code == 401) {
                clearToken()
                if (allowRefreshRetry) {
                    when (val refreshed = refreshAccessToken()) {
                        is RefreshResult.Success -> {
                            updateState { it.copy(busy = false) }
                            syncWithToken(refreshed.token, allowRefreshRetry = false)
                            return
                        }
                        is RefreshResult.Expired -> {
                            markSessionExpired("Sesi Google habis, tekan Masuk ulang.")
                            return
                        }
                        is RefreshResult.Failed -> {
                            updateState { it.copy(busy = false, lastMessage = "", lastError = refreshed.message) }
                            return
                        }
                    }
                }
                markSessionExpired(friendlyMessage(e))
                return
            }
            val message = friendlyMessage(e)
            updateState { it.copy(busy = false, lastMessage = "", lastError = message) }
        }
    }

    private data class PullOutcome(
        val bookCount: Int,
        val message: String,
        val lastDocId: String?,
    )

    private fun friendlyMessage(e: Throwable): String = when (e) {
        is ImportException -> e.message ?: "Backup Gydust tidak bisa dibaca."
        is DriveHttpException -> when (e.code) {
            401 -> "Sesi Google habis, tekan Masuk ulang."
            403 -> "Akses Google Drive ditolak. Pastikan scope drive.appdata diizinkan."
            404 -> "Backup Gydust tidak ditemukan di Google Drive."
            else -> "Google Drive menolak permintaan (${e.code}). ${e.detail}".trim()
        }
        is SocketTimeoutException -> "Google Drive tidak menjawab. Periksa internet lalu coba lagi."
        is IOException -> "Tidak bisa terhubung ke Google Drive. Periksa internet lalu coba lagi."
        else -> e.message?.takeIf { it.isNotBlank() } ?: "Sinkronisasi gagal."
    }

    private fun pullAndApply(token: String): PullOutcome {
        val id = findFileId(token)
            ?: return PullOutcome(0, "Belum ada backup Gydust di Google Drive akun ini.", null)
        val text = downloadFile(token, id)
        val data = parseGydustBackup(text)
        val scopeStore = store
        val oldDoc = prefs.getString("lastAppliedDocId", null)
        val result = applyGydustBackup(scopeStore, data, oldDoc)
        val message = when {
            result.bookCount == 0 -> "Backup Gydust belum berisi buku."
            result.importedProgressBook != null -> "Tersinkron. ${result.bookCount} buku tersedia; posisi baca terakhir ikut dipulihkan."
            else -> "Tersinkron. ${result.bookCount} buku tersedia di Pustaka."
        }
        return PullOutcome(result.bookCount, message, data.lastDocId)
    }

    private fun findFileId(token: String): String? {
        val q = URLEncoder.encode("name contains 'libratamentum' and trashed = false", "UTF-8")
        val fields = URLEncoder.encode("files(id,name,modifiedTime,trashed)", "UTF-8")
        val order = URLEncoder.encode("modifiedTime desc", "UTF-8")
        val url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&q=$q&fields=$fields&orderBy=$order&pageSize=50"
        val body = httpGet(token, url)
        val root = json.parseToJsonElement(body).jsonObject
        val files = root["files"] as? JsonArray ?: return null
        var bestId: String? = null
        var bestTime = Long.MIN_VALUE
        for (item in files) {
            val obj = item.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: continue
            val name = obj["name"]?.jsonPrimitive?.content ?: continue
            val trashed = obj["trashed"]?.jsonPrimitive?.content == "true"
            if (id.isBlank() || trashed || !BACKUP_FILE_PATTERN.matches(name)) continue
            val modifiedAt = obj["modifiedTime"]?.jsonPrimitive?.content
                ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: 0L
            if (bestId == null || modifiedAt > bestTime) {
                bestId = id
                bestTime = modifiedAt
            }
        }
        return bestId
    }

    private fun downloadFile(token: String, id: String): String {
        return httpGet(token, "https://www.googleapis.com/drive/v3/files/$id?alt=media")
    }

    private class DriveHttpException(val code: Int, val detail: String) : IOException("HTTP $code")

    private fun httpGet(token: String, url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20_000
            readTimeout = 45_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            if (code == 401 || code == 403) throw DriveHttpException(code, "")
            if (code !in 200..299) {
                val errText = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() }.getOrDefault("")
                val detail = runCatching {
                    json.parseToJsonElement(errText).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content.orEmpty()
                }.getOrDefault("")
                throw DriveHttpException(code, detail)
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val DEFAULT_TOKEN_TTL_MS = 50 * 60 * 1000L
        private val BACKUP_FILE_PATTERN = Regex("^libratamentum(?:-[^.]+)?\\.json$")
    }
}

fun formatSyncTime(millis: Long): String {
    if (millis <= 0L) return "Belum pernah"
    return SimpleDateFormat("d MMM yyyy, HH.mm", Locale("id", "ID")).format(Date(millis))
}
