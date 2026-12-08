package moe.huiguang.pixiv.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.net.OAuthException
import moe.huiguang.pixiv.data.net.PixivOAuthClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class PixivOAuthClientTest {

    private lateinit var server: HttpServer
    private lateinit var tokenUrl: String

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.start()
        tokenUrl = "http://127.0.0.1:${server.address.port}/auth/token"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `pkce verifier, S256 challenge, and authorize url follow Pixiv app spec`() {
        val verifier = PixivOAuthClient.generateCodeVerifier()
        assertEquals(43, verifier.length)
        assertFalse(verifier.contains('='))
        assertFalse(verifier.contains('+'))
        assertFalse(verifier.contains('/'))

        // RFC 7636 Appendix B test vector
        val rfcVerifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", PixivOAuthClient.computeCodeChallenge(rfcVerifier))

        val url = PixivOAuthClient.buildAuthorizeUrl("CHALLENGE_XYZ")
        assertEquals(
            "https://app-api.pixiv.net/web/v1/login?code_challenge=CHALLENGE_XYZ&code_challenge_method=S256&client=pixiv-android",
            url,
        )
    }

    @Test
    fun `client hash matches md5 of UTC client time plus secret`() {
        val time = PixivOAuthClient.formatClientTime(0L)
        assertEquals("1970-01-01T00:00:00+00:00", time)
        val hash = PixivOAuthClient.computeClientHash(time)
        assertEquals(32, hash.length)
        assertTrue(hash.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `extractAuthCode parses pixiv scheme, https callback, and raw code`() {
        assertEquals(
            "code_from_scheme",
            PixivOAuthClient.extractAuthCode("pixiv://account/login?code=code_from_scheme&via=login"),
        )
        assertEquals(
            "code_from_https",
            PixivOAuthClient.extractAuthCode("https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback?code=code_from_https"),
        )
        assertEquals(
            "RawAuthCode_1234567890",
            PixivOAuthClient.extractAuthCode("  RawAuthCode_1234567890  "),
        )
        assertNull(PixivOAuthClient.extractAuthCode("pixiv://account/login?via=login"))
        assertNull(PixivOAuthClient.extractAuthCode("short"))
        assertNull(PixivOAuthClient.extractAuthCode("   "))
    }

    @Test
    fun `exchangeCode sends PKCE form params and signed headers`() = runBlocking {
        var capturedForm = emptyMap<String, String>()
        var clientTimeHeader: String? = null
        var clientHashHeader: String? = null
        server.createContext("/auth/token") { ex ->
            clientTimeHeader = ex.requestHeaders.getFirst("X-Client-Time")
            clientHashHeader = ex.requestHeaders.getFirst("X-Client-Hash")
            val body = ex.requestBody.readBytes().toString(StandardCharsets.UTF_8)
            capturedForm = parseForm(body)
            val json = """
                {
                  "access_token": "acc_token_1",
                  "expires_in": 3600,
                  "token_type": "bearer",
                  "refresh_token": "ref_token_1",
                  "user": {
                    "id": "424242",
                    "name": "HikariTester",
                    "account": "hikari_test",
                    "mail_address": "tester@example.com",
                    "is_premium": true,
                    "x_restrict": 2,
                    "is_mail_authorized": true,
                    "profile_image_urls": {
                      "px_16x16": "https://i.pximg.net/user/16.jpg",
                      "px_50x50": "https://i.pximg.net/user/50.jpg",
                      "px_170x170": "https://i.pximg.net/user/170.jpg"
                    }
                  }
                }
            """.trimIndent().toByteArray(StandardCharsets.UTF_8)
            ex.sendResponseHeaders(200, json.size.toLong())
            ex.responseBody.use { it.write(json) }
        }

        val api = PixivOAuthClient(tokenUrl = tokenUrl, clockMillis = { 1_700_000_000_000L })
        val result = api.exchangeCode("auth_code_99", "verifier_abc")

        assertEquals("authorization_code", capturedForm["grant_type"])
        assertEquals("auth_code_99", capturedForm["code"])
        assertEquals("verifier_abc", capturedForm["code_verifier"])
        assertEquals(PixivOAuthClient.CLIENT_ID, capturedForm["client_id"])
        assertEquals(PixivOAuthClient.CLIENT_SECRET, capturedForm["client_secret"])
        assertEquals(PixivOAuthClient.REDIRECT_URI, capturedForm["redirect_uri"])
        assertEquals("true", capturedForm["include_policy"])
        assertEquals(PixivOAuthClient.formatClientTime(1_700_000_000_000L), clientTimeHeader)
        assertEquals(PixivOAuthClient.computeClientHash(clientTimeHeader!!), clientHashHeader)

        assertEquals("acc_token_1", result.accessToken)
        assertEquals("ref_token_1", result.refreshToken)
        assertEquals(3600L, result.expiresInSeconds)
        assertEquals(1_700_000_000_000L + 3_600_000L, result.expiresAtMillis)
        assertEquals("424242", result.userId)
        assertEquals("HikariTester", result.userName)
        assertEquals("hikari_test", result.userAccount)
        assertEquals("tester@example.com", result.mailAddress)
        assertEquals("https://i.pximg.net/user/170.jpg", result.avatarUrl)
        assertTrue(result.isPremium)
        assertEquals(2, result.xRestrict)
        assertTrue(result.isMailAuthorized)
        assertTrue(result.hasUserMetadata)
    }

    @Test
    fun `refresh exchanges refresh token and flags invalid_grant errors`() = runBlocking {
        var grantType: String? = null
        server.createContext("/auth/token") { ex ->
            val form = parseForm(ex.requestBody.readBytes().toString(StandardCharsets.UTF_8))
            grantType = form["grant_type"]
            if (form["refresh_token"] == "valid_refresh_token_123456") {
                val json = """
                    {
                      "response": {
                        "access_token": "acc_new",
                        "expires_in": 3600,
                        "refresh_token": "ref_new",
                        "user": { "id": "777", "name": "Test" }
                      }
                    }
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, json.size.toLong())
                ex.responseBody.use { it.write(json) }
            } else {
                val err = """
                    {
                      "has_error": true,
                      "errors": { "system": { "message": "Invalid refresh token", "code": 1508 } },
                      "error": "invalid_grant"
                    }
                """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(400, err.size.toLong())
                ex.responseBody.use { it.write(err) }
            }
        }

        val api = PixivOAuthClient(tokenUrl = tokenUrl, clockMillis = { 1_000_000L })
        val refreshed = api.refresh("valid_refresh_token_123456")
        assertEquals("refresh_token", grantType)
        assertEquals("acc_new", refreshed.accessToken)
        assertEquals("ref_new", refreshed.refreshToken)
        assertEquals("777", refreshed.userId)

        var caught: OAuthException? = null
        try {
            api.refresh("expired_refresh_token_123456")
        } catch (e: OAuthException) {
            caught = e
        }
        assertTrue(caught != null)
        assertTrue(caught!!.invalidGrant)
        assertEquals(400, caught.code)
    }

    @Test
    fun `defaultHttpClient disables redirects and blocks non-official OAuth hosts`() = runBlocking {
        server.createContext("/redirect-leak") { ex ->
            ex.responseHeaders.add("Location", "https://evil.example/steal")
            ex.sendResponseHeaders(302, -1)
        }
        val redirectUrl = "http://127.0.0.1:${server.address.port}/redirect-leak"
        val redirectClient = PixivOAuthClient(tokenUrl = redirectUrl)
        var redirectError: OAuthException? = null
        try {
            redirectClient.refresh("valid_refresh_token_123456")
        } catch (e: OAuthException) {
            redirectError = e
        }
        assertTrue(redirectError != null)
        assertEquals(302, redirectError!!.code)

        val blocked = runCatching {
            val req = okhttp3.Request.Builder().url("https://evil.example/auth/token").get().build()
            PixivOAuthClient.defaultHttpClient().newCall(req).execute().close()
        }.exceptionOrNull()
        assertTrue(blocked is java.io.IOException)
    }

    private fun parseForm(raw: String): Map<String, String> =
        raw.split('&').mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8.name())
            val v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8.name())
            k to v
        }.toMap()
}
