package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.net.isTimeoutThrowable
import moe.huiguang.pixiv.data.search.ExternalPixivLinkParser
import moe.huiguang.pixiv.data.search.ExternalPixivTarget
import moe.huiguang.pixiv.data.search.OAuthCallbackResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InterruptedIOException
import java.net.SocketTimeoutException

class ExternalPixivLinkParserTest {

    @Test
    fun `parses artwork links with optional locale and query`() {
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/artworks/150930584"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/en/artworks/150930584?from=share"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("https://touch.pixiv.net/illusts/150930584"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("http://pixiv.net/i/150930584"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/member_illust.php?mode=medium&illust_id=150930584"),
        )
    }

    @Test
    fun `parses novel and novel series links`() {
        assertEquals(
            ExternalPixivTarget.Work("novel", "29404946"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/novel/show.php?id=29404946"),
        )
        assertEquals(
            ExternalPixivTarget.Work("novel", "29404946"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/en/novel/29404946"),
        )
        assertEquals(
            ExternalPixivTarget.NovelSeries("1024889"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/novel/series/1024889"),
        )
    }

    @Test
    fun `parses user and user bookmarks links`() {
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/users/3215185"),
        )
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/en/users/3215185/illustrations"),
        )
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/u/3215185"),
        )
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/member.php?id=3215185"),
        )
        assertEquals(
            ExternalPixivTarget.UserBookmarks("3215185"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/users/3215185/bookmarks/artworks"),
        )
    }

    @Test
    fun `parses tag, pixivision, jump, and pixiv_me links`() {
        assertEquals(
            ExternalPixivTarget.Tag("少女"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/tags/%E5%B0%91%E5%A5%B3/artworks"),
        )
        assertEquals(
            ExternalPixivTarget.Tag("blue archive"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/en/tags/blue%20archive/illustrations"),
        )
        assertEquals(
            ExternalPixivTarget.Pixivision("9876"),
            ExternalPixivLinkParser.parseUrl("https://www.pixivision.net/zh/a/9876"),
        )
        assertEquals(
            ExternalPixivTarget.Pixivision("9876"),
            ExternalPixivLinkParser.parseUrl("https://pixivision.net/a/9876"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "123456"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/jump.php?https%3A%2F%2Fwww.pixiv.net%2Fartworks%2F123456"),
        )
        assertEquals(
            ExternalPixivTarget.User("9988"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/jump.php?url=https%3A%2F%2Fwww.pixiv.net%2Fusers%2F9988"),
        )
        assertEquals(
            ExternalPixivTarget.ShortLink("https://pixiv.me/illustrator_demo"),
            ExternalPixivLinkParser.parseUrl("http://pixiv.me/illustrator_demo"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/zh/artworks/150930584"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseUrl("pixiv://illusts/150930584"),
        )
        assertEquals(
            ExternalPixivTarget.Work("novel", "29404946"),
            ExternalPixivLinkParser.parseUrl("pixiv://novels/29404946"),
        )
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseUrl("pixiv://users/3215185"),
        )
    }

    @Test
    fun `rejects non-pixiv, non-http, and userinfo spoofing links`() {
        assertNull(ExternalPixivLinkParser.parseUrl("https://evil.example/artworks/123"))
        assertNull(ExternalPixivLinkParser.parseUrl("https://www.pixiv.net@evil.example/artworks/123"))
        assertNull(ExternalPixivLinkParser.parseUrl("javascript:alert(1)"))
        assertNull(ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/"))
        assertNull(ExternalPixivLinkParser.parseUrl("https://pixiv.me/"))
        assertNull(ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/jump.php?https%3A%2F%2Fevil.example%2Ffoo"))
    }

    @Test
    fun `extracts pixiv links and shorthands from selected text`() {
        assertEquals(
            ExternalPixivTarget.User("3215185"),
            ExternalPixivLinkParser.parseSelection("看看这位画师的主页：https://www.pixiv.net/users/3215185，非常推荐！"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseSelection("看https://www.pixiv.net/artworks/150930584这张图"),
        )
        assertEquals(
            ExternalPixivTarget.Tag("少女"),
            ExternalPixivLinkParser.parseSelection("标签 https://www.pixiv.net/tags/少女/artworks"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "150930584"),
            ExternalPixivLinkParser.parseSelection("share pixiv.net/artworks/150930584!"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "98765432"),
            ExternalPixivLinkParser.parseSelection("推荐 artworks/98765432 给你"),
        )
        assertEquals(
            ExternalPixivTarget.NovelSeries("445566"),
            ExternalPixivLinkParser.parseSelection("连载：novel/series/445566。"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "11223344"),
            ExternalPixivLinkParser.parseSelection("11223344"),
        )
        assertEquals(
            ExternalPixivTarget.Work("illust", "11223344"),
            ExternalPixivLinkParser.parseSelection("PID: 11223344"),
        )
        assertNull(ExternalPixivLinkParser.parseSelection("今天天气不错 2026年12月1日"))
    }

    @Test
    fun `parses oauth login callback URIs and ignores non-callback pixiv links`() {
        assertEquals(
            OAuthCallbackResult(code = "abcDEF_123-xyz", error = null),
            ExternalPixivLinkParser.parseOAuthCallback("pixiv://account/login?code=abcDEF_123-xyz&via=login"),
        )
        assertEquals(
            OAuthCallbackResult(code = "code_999", error = null),
            ExternalPixivLinkParser.parseOAuthCallback("https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback?code=code_999"),
        )
        assertEquals(
            OAuthCallbackResult(code = null, error = "access_denied"),
            ExternalPixivLinkParser.parseOAuthCallback("pixiv://account/login?error=access_denied"),
        )
        assertNull(ExternalPixivLinkParser.parseOAuthCallback("pixiv://illusts/150930584"))
        assertNull(ExternalPixivLinkParser.parseOAuthCallback("https://www.pixiv.net/artworks/150930584"))
        assertNull(ExternalPixivLinkParser.parseOAuthCallback("pixiv://account/login"))
    }

    @Test
    fun `parses illust series, user short path, and short novel links`() {
        assertEquals(
            ExternalPixivTarget.IllustSeries("67890"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/user/12345/series/67890"),
        )
        assertEquals(
            ExternalPixivTarget.IllustSeries("67890"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/en/user/12345/series/67890"),
        )
        assertEquals(
            ExternalPixivTarget.User("12345"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/user/12345"),
        )
        assertEquals(
            ExternalPixivTarget.Work("novel", "998877"),
            ExternalPixivLinkParser.parseUrl("https://www.pixiv.net/n/998877"),
        )
        assertEquals(
            ExternalPixivTarget.IllustSeries("67890"),
            ExternalPixivLinkParser.parseUrl("pixiv://user/12345/series/67890"),
        )
        assertEquals(
            ExternalPixivTarget.Work("novel", "998877"),
            ExternalPixivLinkParser.parseUrl("pixiv://n/998877"),
        )
    }

    @Test
    fun `isTimeoutThrowable detects timeout exceptions and cause chains`() {
        assertTrue(isTimeoutThrowable(SocketTimeoutException("Read timed out")))
        assertTrue(isTimeoutThrowable(IllegalStateException("wrapped", InterruptedIOException("timeout"))))
        assertTrue(isTimeoutThrowable(RuntimeException("HTTP 504 Gateway Timeout")))
        assertFalse(isTimeoutThrowable(IllegalStateException("Connection refused")))
        assertFalse(isTimeoutThrowable(null))
    }
}
