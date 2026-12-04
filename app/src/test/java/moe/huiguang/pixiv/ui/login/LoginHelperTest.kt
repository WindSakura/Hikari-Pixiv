package moe.huiguang.pixiv.ui.login

import moe.huiguang.pixiv.data.store.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class LoginHelperTest {

    @Test
    fun `sanitizeWebViewUserAgent removes wv and Version markers`() {
        val raw = "Mozilla/5.0 (Linux; Android 16; Pixel 8 Build/AP2A.240605.024; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.200 Mobile Safari/537.36"
        val expected = "Mozilla/5.0 (Linux; Android 16; Pixel 8 Build/AP2A.240605.024) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.200 Mobile Safari/537.36"
        assertEquals(expected, sanitizeWebViewUserAgent(raw))
    }

    @Test
    fun `sanitizeWebViewUserAgent leaves regular Chrome UA intact`() {
        val chromeUa = "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        assertEquals(chromeUa, sanitizeWebViewUserAgent(chromeUa))
    }

    @Test
    fun `buildLoginUrl uses mobile touch flow and maps app languages`() {
        assertEquals(
            "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=zh&source=touch&view_type=page",
            buildLoginUrl(AppLanguage.SIMPLIFIED_CHINESE),
        )
        assertEquals(
            "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=zh_tw&source=touch&view_type=page",
            buildLoginUrl(AppLanguage.TRADITIONAL_CHINESE_HK),
        )
        assertEquals(
            "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=ja&source=touch&view_type=page",
            buildLoginUrl(AppLanguage.JAPANESE),
        )
        assertEquals(
            "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=en&source=touch&view_type=page",
            buildLoginUrl(AppLanguage.ENGLISH),
        )
        assertEquals(
            "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=ja&source=touch&view_type=page",
            buildLoginUrl(AppLanguage.SYSTEM, Locale.JAPAN),
        )
    }

    @Test
    fun `isAllowedLoginHost allows Pixiv, challenge, and SSO hosts only over https`() {
        assertTrue(isAllowedLoginHost("https", "accounts.pixiv.net"))
        assertTrue(isAllowedLoginHost("https", "www.pixiv.net"))
        assertTrue(isAllowedLoginHost("https", "www.google.com"))
        assertTrue(isAllowedLoginHost("https", "accounts.google.com"))
        assertTrue(isAllowedLoginHost("https", "www.recaptcha.net"))
        assertTrue(isAllowedLoginHost("https", "challenges.cloudflare.com"))
        assertTrue(isAllowedLoginHost("https", "idmsa.apple.com"))
        assertTrue(isAllowedLoginHost("https", "x.com"))

        assertFalse(isAllowedLoginHost("http", "accounts.pixiv.net"))
        assertFalse(isAllowedLoginHost("javascript", "accounts.pixiv.net"))
        assertFalse(isAllowedLoginHost("https", "pixiv.net.evil.com"))
        assertFalse(isAllowedLoginHost("https", "evil.com"))
        assertFalse(isAllowedLoginHost("https", null))
    }

    @Test
    fun `isPostLoginLandingUrl matches main site destinations but not accounts`() {
        assertTrue(isPostLoginLandingUrl("https://www.pixiv.net/"))
        assertTrue(isPostLoginLandingUrl("https://www.pixiv.net/en/"))
        assertTrue(isPostLoginLandingUrl("https://touch.pixiv.net/"))

        assertFalse(isPostLoginLandingUrl("https://accounts.pixiv.net/login"))
        assertFalse(isPostLoginLandingUrl("https://challenges.cloudflare.com/cdn-cgi/"))
        assertFalse(isPostLoginLandingUrl("http://www.pixiv.net/"))
        assertFalse(isPostLoginLandingUrl(null))
    }
}
