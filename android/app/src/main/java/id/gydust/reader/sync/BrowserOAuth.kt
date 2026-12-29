package id.gydust.reader.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

class BrowserOAuthException(message: String) : Exception(message)

/**
 * Login cadangan gaya Gydust Android: OAuth 2.0 Desktop client + PKCE,
 * pengalihan ke loopback http://127.0.0.1:53682/ lewat peramban.
 * Hanya meminta scope drive.appdata. Kode otorisasi ditukar menjadi access token
 * di aplikasi, lalu token dipakai DriveSync seperti biasa (baca saja).
 */
object BrowserOAuth {
    const val PORT = 53682
    const val REDIRECT_URI = "http://127.0.0.1:53682/"
    private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun randomToken(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun codeVerifier(): String = randomToken()

    fun randomState(): String = randomToken()

    /** S256 sesuai RFC 7636. */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun authorizeUrl(clientId: String, challenge: String, state: String): String {
        val params = listOf(
            "client_id" to clientId,
            "response_type" to "code",
            "redirect_uri" to REDIRECT_URI,
            "code_challenge" to challenge,
            "code_challenge_method" to "S256",
            "state" to state,
            "scope" to SCOPE,
            "access_type" to "offline",
            "prompt" to "select_account",
        )
        val query = params.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return "$AUTH_ENDPOINT?$query"
    }

    fun queryParams(target: String): Map<String, String> {
        val query = target.substringAfter('?', "")
        if (query.isBlank()) return emptyMap()
        return query.split('&')
            .filter { it.isNotBlank() }
            .mapNotNull { part ->
                val key = java.net.URLDecoder.decode(part.substringBefore('='), "UTF-8")
                val value = java.net.URLDecoder.decode(part.substringAfter('=', ""), "UTF-8")
                if (key.isBlank()) null else key to value
            }
            .toMap()
    }

    fun oauthErrorMessage(error: String, description: String = ""): String {
        if (error == "access_denied") return "Izin akun Google dibatalkan di peramban."
        val detail = description.trim()
        return if (detail.isNotEmpty()) "Google menolak: $error ($detail)." else "Google menolak: $error."
    }

    fun errorBody(text: String): String {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: return text.trim().take(200)
        val error = (root["error"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val description = (root["error_description"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        if (error.isBlank()) return text.trim().take(200)
        return if (description.isNotBlank()) "$error ($description)" else error
    }

    /**
     * Buka [authUrl] lewat [openBrowser], lalu tunggu balasan peramban di loopback.
     * Kode otorisasi langsung ditukar menjadi access token lewat [exchangeCode].
     * Halaman peramban baru menampilkan berhasil setelah token didapat; bila gagal,
     * halaman menampilkan gagal beserta pesan error.
     * Wajib dipanggil dari thread latar. Server ditutup setelah token didapat, gagal, atau waktu habis.
     */
    fun waitForCode(
        authUrl: String,
        expectedState: String,
        openBrowser: (String) -> Unit,
        timeoutMs: Int = 300_000,
        onCallback: () -> Unit = {},
        exchangeCode: (String) -> String,
    ): String {
        val server = ServerSocket()
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 8)
        } catch (error: IOException) {
            runCatching { server.close() }
            throw BrowserOAuthException("Port $PORT tidak bisa dibuka. Tutup aplikasi lain yang memakainya lalu coba lagi.")
        }
        try {
            try {
                openBrowser(authUrl)
            } catch (_: Exception) {
                throw BrowserOAuthException("Peramban tidak bisa dibuka. Pasang peramban lalu coba lagi.")
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) break
                server.soTimeout = minOf(1_000L, remaining.coerceAtLeast(1L)).toInt()
                val socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (e: IOException) {
                    if (Thread.currentThread().isInterrupted) {
                        throw BrowserOAuthException("Login lewat browser dibatalkan.")
                    }
                    throw BrowserOAuthException("Sambungan loopback gagal: ${e.message ?: "galat jaringan"}.")
                }
                socket.use { connection ->
                    val requestLine = readRequestLine(connection)
                    if (requestLine.isNullOrBlank()) return@use
                    val target = requestLine.split(' ').getOrNull(1).orEmpty()
                    if (!target.startsWith("/")) {
                        runCatching { writePage(connection, "Menunggu…", "Kembali ke Gydust Reader.") }
                        return@use
                    }
                    val params = queryParams(target)
                    val error = params["error"].orEmpty()
                    val description = params["error_description"].orEmpty()
                    val code = params["code"].orEmpty()
                    if (error.isNotBlank()) {
                        val message = oauthErrorMessage(error, description)
                        runCatching {
                            writePage(connection, "Sambungan dibatalkan", "$message Kembali ke Gydust Reader untuk mencoba lagi.")
                        }
                        onCallback()
                        throw BrowserOAuthException(message)
                    }
                    if (code.isBlank()) {
                        runCatching { writePage(connection, "Menunggu…", "Kembali ke Gydust Reader.") }
                        return@use
                    }
                    if (params["state"].orEmpty() != expectedState) {
                        runCatching {
                            writePage(connection, "Permintaan tidak cocok", "Coba sambungkan lagi dari Gydust Reader.")
                        }
                        onCallback()
                        throw BrowserOAuthException("Balasan peramban tidak cocok. Coba sambungkan lagi.")
                    }
                    val token = try {
                        exchangeCode(code)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        val message = e.message?.takeIf { it.isNotBlank() }
                            ?: "Google tidak mengirim token akses. Coba lagi."
                        runCatching {
                            writePage(
                                connection,
                                "Gagal menyambungkan akun",
                                "$message Kembali ke Gydust Reader untuk mencoba lagi.",
                            )
                        }
                        onCallback()
                        throw if (e is BrowserOAuthException) e else BrowserOAuthException("Login lewat peramban gagal: $message")
                    }
                    runCatching {
                        writePage(
                            connection,
                            "Akun tersambung",
                            "Gydust Reader sudah bisa memakai akun ini. Kembali ke aplikasi.",
                            autoClose = true,
                        )
                    }
                    onCallback()
                    return token
                }
            }
            throw BrowserOAuthException("Waktu login lewat browser habis (5 menit). Coba lagi.")
        } finally {
            runCatching { server.close() }
        }
    }

    private fun readRequestLine(connection: Socket): String? {
        return try {
            connection.soTimeout = 5_000
            val reader = connection.getInputStream().bufferedReader(Charsets.UTF_8)
            val requestLine = reader.readLine().orEmpty()
            var line = reader.readLine()
            var guard = 0
            while (line != null && line.isNotEmpty() && guard < 64) {
                line = reader.readLine()
                guard++
            }
            requestLine
        } catch (_: SocketTimeoutException) {
            null
        }
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun writePage(connection: Socket, title: String, body: String, autoClose: Boolean = false) {
        val script = if (autoClose) "<script>setTimeout(function(){window.close();},1200);</script>" else ""
        val safeTitle = escapeHtml(title)
        val safeBody = escapeHtml(body)
        val html = """
            <!doctype html><html lang="id"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>$safeTitle</title>
            <body style="font-family:system-ui,sans-serif;background:#F4EFE4;color:#241F18;padding:40px">
            <h1 style="font-size:22px">$safeTitle</h1>
            <p style="font-size:15px">$safeBody</p>
            <p><a href="gydust-reader://oauth/done" style="font-size:15px;color:#1F6B5A;font-weight:600">Kembali ke Gydust Reader</a></p>
            $script
            </body></html>
        """.trimIndent()
        val bytes = html.toByteArray(Charsets.UTF_8)
        val head = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        connection.getOutputStream().use { output ->
            output.write(head.toByteArray(Charsets.US_ASCII))
            output.write(bytes)
            output.flush()
        }
    }

    private fun parseTtlMs(obj: JsonObject): Long {
        val expiresIn = (obj["expires_in"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 3600L
        return (expiresIn - 120L).coerceAtLeast(60L) * 1000L
    }

    /** null = refresh token ditolak. Galat lain dilempar. */
    fun refresh(
        clientId: String,
        clientSecret: String,
        refreshToken: String,
        onExpiresInMs: (Long) -> Unit = {},
    ): String? {
        val fields = linkedMapOf("grant_type" to "refresh_token", "refresh_token" to refreshToken, "client_id" to clientId)
        if (clientSecret.isNotBlank()) fields["client_secret"] = clientSecret
        val body = fields.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }
        val conn = URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = 20_000
            conn.readTimeout = 45_000
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            if (status == 400 || status == 401) return null
            if (status !in 200..299) throw IOException("Refresh gagal ($status)")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val obj = json.parseToJsonElement(text).jsonObject
            val access = (obj["access_token"] as? JsonPrimitive)?.contentOrNull
            if (!access.isNullOrBlank()) onExpiresInMs(parseTtlMs(obj))
            return access
        } finally {
            conn.disconnect()
        }
    }

    /** Tukar kode otorisasi menjadi access token. Client secret Desktop opsional (dipakai bila ada). */
    fun exchange(
        clientId: String,
        clientSecret: String,
        code: String,
        verifier: String,
        onRefreshToken: (String) -> Unit = {},
        onExpiresInMs: (Long) -> Unit = {},
    ): String {
        val fields = linkedMapOf(
            "grant_type" to "authorization_code",
            "code" to code,
            "client_id" to clientId,
            "redirect_uri" to REDIRECT_URI,
            "code_verifier" to verifier,
        )
        if (clientSecret.isNotBlank()) fields["client_secret"] = clientSecret
        val body = fields.entries.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        val conn = (URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 45_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val text = if (status in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }
            if (status !in 200..299) {
                val detail = errorBody(text)
                val hint = if (clientSecret.isBlank() && detail.contains("client_secret", true)) {
                    " Build Reader belum memuat client secret Desktop (secret READER_GOOGLE_CLIENT_SECRET)."
                } else {
                    ""
                }
                throw BrowserOAuthException("Tukar token ditolak ($status). $detail$hint")
            }
            val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            val access = (obj?.get("access_token") as? JsonPrimitive)?.contentOrNull.orEmpty()
            if (access.isBlank()) throw BrowserOAuthException("Google tidak mengirim token akses. Coba lagi.")
            val refresh = (obj?.get("refresh_token") as? JsonPrimitive)?.contentOrNull.orEmpty()
            onRefreshToken(refresh)
            if (obj != null) onExpiresInMs(parseTtlMs(obj))
            return access
        } finally {
            conn.disconnect()
        }
    }
}
