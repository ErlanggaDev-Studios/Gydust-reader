package id.gydust.reader

import id.gydust.reader.sync.BrowserOAuth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserOAuthTest {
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
    fun oauthErrorMessagesAreClear() {
        assertEquals("Izin akun Google dibatalkan di peramban.", BrowserOAuth.oauthErrorMessage("access_denied"))
        assertTrue(BrowserOAuth.oauthErrorMessage("invalid_request", "Bad Request").contains("invalid_request"))
        assertTrue(BrowserOAuth.errorBody("""{"error":"invalid_request","error_description":"client_secret is missing."}""").contains("client_secret"))
    }
}
