package id.gydust.reader

import id.gydust.reader.sync.BrowserOAuth
import id.gydust.reader.sync.BrowserOAuthException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

class BrowserOAuthTest {
    private fun startBrowserCallback(query: String, page: AtomicReference<String>): Thread =
        Thread {
            val conn = (URL("http://127.0.0.1:${BrowserOAuth.PORT}/?$query").openConnection() as HttpURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 5000
            }
            try {
                val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
                page.set(stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
            } finally {
                conn.disconnect()
            }
        }.also { it.start() }

    @Test
    fun authorizeUrlUsesDesktopClientLoopbackAndDriveScope() {
        val verifier = BrowserOAuth.codeVerifier()
        val challenge = BrowserOAuth.codeChallenge(verifier)
        val url = BrowserOAuth.authorizeUrl("client-desktop.apps.googleusercontent.com", challenge, "state-123")
        assertTrue(url.startsWith("https://accounts.google.com/o/oauth2/v2/auth?"))
        assertTrue(url.contains("client_id=client-desktop.apps.googleusercontent.com"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("redirect_uri=http%3A%2F%2F127.0.0.1%3A53682%2F"))
        assertTrue(url.contains("scope=https%3A%2F%2Fwww.googleapis.com%2Fauth%2Fdrive.appdata"))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("state=state-123"))
        assertTrue(challenge.isNotBlank() && challenge != verifier)
    }

    @Test
    fun queryParamsReadsCallbackCodeAndState() {
        val params = BrowserOAuth.queryParams("/?code=abc%2Fdef&state=s1&scope=drive.appdata")
        assertEquals("abc/def", params["code"])
        assertEquals("s1", params["state"])
    }

    @Test
    fun waitForCodeShowsSuccessOnlyAfterTokenExchange() {
        val page = AtomicReference("")
        var exchangedCode = ""
        val browser = AtomicReference<Thread?>()
        val token = BrowserOAuth.waitForCode(
            authUrl = "https://example.invalid/auth",
            expectedState = "s1",
            openBrowser = { browser.set(startBrowserCallback("code=abc&state=s1", page)) },
            timeoutMs = 5000,
            exchangeCode = { code ->
                exchangedCode = code
                "token-123"
            },
        )
        browser.get()?.join(5000)
        assertEquals("token-123", token)
        assertEquals("abc", exchangedCode)
        assertTrue(page.get().contains("Akun tersambung"))
    }

    @Test
    fun waitForCodeShowsFailurePageWhenTokenExchangeFails() {
        val page = AtomicReference("")
        val browser = AtomicReference<Thread?>()
        try {
            BrowserOAuth.waitForCode(
                authUrl = "https://example.invalid/auth",
                expectedState = "s1",
                openBrowser = { browser.set(startBrowserCallback("code=abc&state=s1", page)) },
                timeoutMs = 5000,
                exchangeCode = {
                    throw BrowserOAuthException("Tukar token ditolak (401). invalid_client (The provided client secret is invalid.)")
                },
            )
            fail("Seharusnya gagal saat tukar token ditolak")
        } catch (e: BrowserOAuthException) {
            assertTrue(e.message.orEmpty().contains("invalid_client"))
        }
        browser.get()?.join(5000)
        val html = page.get()
        assertTrue(html.contains("Gagal menyambungkan akun"))
        assertTrue(html.contains("invalid_client"))
        assertFalse(html.contains("Akun tersambung"))
    }

    @Test
    fun oauthErrorMessagesAreClear() {
        assertEquals("Izin akun Google dibatalkan di peramban.", BrowserOAuth.oauthErrorMessage("access_denied"))
        assertTrue(BrowserOAuth.oauthErrorMessage("invalid_request", "Bad Request").contains("invalid_request"))
        assertTrue(BrowserOAuth.errorBody("""{"error":"invalid_request","error_description":"client_secret is missing."}""").contains("client_secret"))
    }
}
