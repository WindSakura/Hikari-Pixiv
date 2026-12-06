package moe.huiguang.pixiv.ui.login

import moe.huiguang.pixiv.data.net.PixivOAuthClient
import moe.huiguang.pixiv.nav.ExternalLinkActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginHelperTest {

    @Test
    fun `createPkceAuthorizeSession generates valid S256 session and reuses existing verifier`() {
        val created = createPkceAuthorizeSession(existingVerifier = null)
        assertEquals(43, created.codeVerifier.length)
        assertEquals(
            PixivOAuthClient.computeCodeChallenge(created.codeVerifier),
            created.codeChallenge,
        )
        assertTrue(
            created.authorizeUrl.startsWith(
                "https://app-api.pixiv.net/web/v1/login?code_challenge=${created.codeChallenge}&code_challenge_method=S256&client=pixiv-android",
            ),
        )

        val reused = createPkceAuthorizeSession(existingVerifier = created.codeVerifier)
        assertEquals(created.codeVerifier, reused.codeVerifier)
        assertEquals(created.authorizeUrl, reused.authorizeUrl)

        val fresh = createPkceAuthorizeSession(existingVerifier = null)
        assertNotEquals(created.codeVerifier, fresh.codeVerifier)
    }

    @Test
    fun `resolvePkceVerifier prefers non-blank in-memory verifier and falls back to persisted`() {
        assertEquals("mem_v", resolvePkceVerifier("mem_v", "disk_v"))
        assertEquals("disk_v", resolvePkceVerifier("  ", "disk_v"))
        assertEquals("disk_v", resolvePkceVerifier(null, " disk_v "))
        assertNull(resolvePkceVerifier(null, ""))
    }

    @Test
    fun `canAcceptOAuthCallback requires consent and pending PKCE session`() {
        assertTrue(ExternalLinkActivity.canAcceptOAuthCallback(welcomeAccepted = true, hasPendingPkce = true))
        assertFalse(ExternalLinkActivity.canAcceptOAuthCallback(welcomeAccepted = false, hasPendingPkce = true))
        assertFalse(ExternalLinkActivity.canAcceptOAuthCallback(welcomeAccepted = true, hasPendingPkce = false))
        assertFalse(ExternalLinkActivity.canAcceptOAuthCallback(welcomeAccepted = false, hasPendingPkce = false))
    }
}
