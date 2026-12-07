package moe.huiguang.pixiv.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.model.HomeFeed
import moe.huiguang.pixiv.data.model.HomeFeedCodec
import moe.huiguang.pixiv.data.model.RecommendFilterConfig
import moe.huiguang.pixiv.data.model.RecommendQualityEngine
import moe.huiguang.pixiv.data.model.RecommendQualityLevel
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.InMemoryKeyValueStore
import moe.huiguang.pixiv.data.store.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class RecommendQualityTest {

    private fun work(
        id: String,
        category: SearchCategory = SearchCategory.ILLUST,
        userId: String = "u$id",
        width: Int = 1000,
        height: Int = 1400,
        textCount: Int = if (category == SearchCategory.NOVEL) 2400 else 0,
        bookmarkCount: Int = -1,
        viewCount: Int = -1,
        isBookmarked: Boolean = false,
        isMuted: Boolean = false,
    ) = SearchItem(
        id = id,
        category = category,
        title = "Work $id",
        thumbUrl = "https://i.pximg.net/thumb/$id.jpg",
        fullUrl = "https://i.pximg.net/full/$id.jpg",
        userId = userId,
        userName = "Author $userId",
        xRestrict = 0,
        width = width,
        height = height,
        pageCount = 1,
        textCount = textCount,
        tags = listOf("original"),
        seriesTitle = null,
        bookmarkCount = bookmarkCount,
        viewCount = viewCount,
        isBookmarked = isBookmarked,
        isMuted = isMuted,
    )

    @Test
    fun `standard curation filters muted, low conversion, tiny icons, and stub novels`() {
        val batch = listOf(
            work("muted", bookmarkCount = 500, viewCount = 1000, isMuted = true),
            work("dead", bookmarkCount = 0, viewCount = 180),
            work("lowConv", bookmarkCount = 2, viewCount = 350),
            work("tiny", width = 128, height = 128, bookmarkCount = 5, viewCount = 40),
            work("freshGem", bookmarkCount = 3, viewCount = 18),
            work("unknownStats", bookmarkCount = -1, viewCount = -1),
            work("solid", bookmarkCount = 240, viewCount = 2000),
            work("stubNovel", category = SearchCategory.NOVEL, textCount = 120, bookmarkCount = 4, viewCount = 50),
            work("goodNovel", category = SearchCategory.NOVEL, textCount = 4500, bookmarkCount = 35, viewCount = 600),
        )
        val curated = RecommendQualityEngine.curateBatch(
            batch,
            RecommendFilterConfig(level = RecommendQualityLevel.STANDARD, hideBookmarked = false),
        )
        val ids = curated.map { it.id }.toSet()
        assertFalse("muted" in ids)
        assertFalse("dead" in ids)
        assertFalse("lowConv" in ids)
        assertFalse("tiny" in ids)
        assertFalse("stubNovel" in ids)
        assertTrue("freshGem" in ids)
        assertTrue("unknownStats" in ids)
        assertTrue("solid" in ids)
        assertTrue("goodNovel" in ids)
    }

    @Test
    fun `strict curation enforces higher engagement and hides bookmarked when requested`() {
        val batch = listOf(
            work("low", bookmarkCount = 4, viewCount = 140),
            work("bookmarked", bookmarkCount = 900, viewCount = 3000, isBookmarked = true),
            work("popular", bookmarkCount = 320, viewCount = 2200),
        )
        val curated = RecommendQualityEngine.curateBatch(
            batch,
            RecommendFilterConfig(level = RecommendQualityLevel.STRICT, hideBookmarked = true),
        )
        assertEquals(listOf("popular"), curated.map { it.id })
    }

    @Test
    fun `off mode retains low engagement items while removing muted and optionally bookmarked`() {
        val batch = listOf(
            work("muted", isMuted = true, bookmarkCount = 100, viewCount = 100),
            work("bookmarked", isBookmarked = true, bookmarkCount = 100, viewCount = 100),
            work("zeroBm", bookmarkCount = 0, viewCount = 900),
        )
        val curated = RecommendQualityEngine.curateBatch(
            batch,
            RecommendFilterConfig(level = RecommendQualityLevel.OFF, hideBookmarked = true),
        )
        assertEquals(listOf("zeroBm"), curated.map { it.id })
    }

    @Test
    fun `same author works are capped at front and deferred to tail`() {
        val batch = listOf(
            work("a1", userId = "same", bookmarkCount = 400, viewCount = 2000),
            work("a2", userId = "same", bookmarkCount = 380, viewCount = 2000),
            work("a3", userId = "same", bookmarkCount = 360, viewCount = 2000),
            work("b1", userId = "other", bookmarkCount = 120, viewCount = 1000),
        )
        val curated = RecommendQualityEngine.curateBatch(
            batch,
            RecommendFilterConfig(level = RecommendQualityLevel.STANDARD),
        )
        assertEquals(listOf("a1", "a2", "b1", "a3"), curated.map { it.id })
    }

    @Test
    fun `codec preserves new quality stats and remains backward compatible with old json`() {
        val feed = HomeFeed(
            recommended = listOf(
                work(
                    id = "777",
                    bookmarkCount = 420,
                    viewCount = 5100,
                    isBookmarked = true,
                    isMuted = false,
                ).copy(sanityLevel = 4, createDate = "2026-12-01T12:00:00+09:00"),
            ),
        )
        val decoded = HomeFeedCodec.decode(HomeFeedCodec.encode(feed))
        assertNotNull(decoded)
        val item = decoded!!.recommended.single()
        assertEquals(420, item.bookmarkCount)
        assertEquals(5100, item.viewCount)
        assertEquals(4, item.sanityLevel)
        assertTrue(item.isBookmarked)
        assertEquals("2026-12-01T12:00:00+09:00", item.createDate)

        val legacyJson = """
            {"v":2,"fallback":false,"novelFallback":false,"tags":[],"ranking":[],"following":[],"pixivision":[],
             "recommended":[{"id":"12","cat":"ILLUST","title":"old","thumb":"t","full":"f","uid":"1","user":"u","x":0,"w":500,"h":700,"pages":1,"text":0,"tags":[]}]}
        """.trimIndent()
        val legacyDecoded = HomeFeedCodec.decode(legacyJson)!!
        val legacyItem = legacyDecoded.recommended.single()
        assertEquals(-1, legacyItem.bookmarkCount)
        assertEquals(-1, legacyItem.viewCount)
        assertFalse(legacyItem.isBookmarked)
        assertFalse(legacyItem.isMuted)
    }

    @Test
    fun `settings store persists recommend quality level and hideBookmarked toggle`() {
        val store = InMemoryKeyValueStore()
        val s1 = SettingsStore(store)
        assertEquals(RecommendQualityLevel.STANDARD, s1.current.recommendQuality)
        assertFalse(s1.current.hideBookmarkedInRecommend)

        s1.setRecommendQuality(RecommendQualityLevel.STRICT)
        s1.setHideBookmarkedInRecommend(true)

        val s2 = SettingsStore(store)
        assertEquals(RecommendQualityLevel.STRICT, s2.current.recommendQuality)
        assertTrue(s2.current.hideBookmarkedInRecommend)
    }

    @Test
    fun `app api parses recommend metrics, routes manga content_type, and stops on exhausted cursor`() = runBlocking {
        val requests = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val pathAndQuery = exchange.requestURI.rawPath +
                (exchange.requestURI.rawQuery?.let { "?$it" }.orEmpty())
            requests += pathAndQuery
            val json = when {
                pathAndQuery.contains("content_type=manga") && pathAndQuery.contains("offset=30") -> """
                    {"illusts":[
                      {"id":"902","title":"Manga 2","type":"manga","x_restrict":0,
                       "image_urls":{"square_medium":"https://i.pximg.net/m2s.jpg","medium":"https://i.pximg.net/m2.jpg","large":"https://i.pximg.net/m2l.jpg"},
                       "user":{"id":"22","name":"M2"},"width":800,"height":1200,"page_count":12,"tags":[],
                       "total_bookmarks":88,"total_view":900,"sanity_level":2,"is_bookmarked":true,"is_muted":false,"create_date":"2026-12-01T00:00:00+09:00"}
                    ],"next_url":null}
                """.trimIndent()
                pathAndQuery.contains("content_type=manga") -> """
                    {"illusts":[
                      {"id":"901","title":"Manga 1","type":"manga","x_restrict":0,
                       "image_urls":{"square_medium":"https://i.pximg.net/m1s.jpg","medium":"https://i.pximg.net/m1.jpg","large":"https://i.pximg.net/m1l.jpg"},
                       "user":{"id":"21","name":"M1"},"width":800,"height":1200,"page_count":8,"tags":[],
                       "total_bookmarks":150,"total_view":1200,"sanity_level":2,"is_bookmarked":false,"is_muted":false,"create_date":"2026-12-01T00:00:00+09:00"}
                    ],"next_url":"https://app-api.pixiv.net/v1/illust/recommended?content_type=manga&filter=for_android&offset=30"}
                """.trimIndent()
                else -> """{"illusts":[],"next_url":null}"""
            }
            val bytes = json.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val api = PixivApi(
                baseUrl = url,
                appApiBaseUrl = url,
                oauthTokenProvider = { "test-access-token" },
                oauthRefreshTokenProvider = { "test-refresh" },
                oauthExpiresAtProvider = { Long.MAX_VALUE },
                oauthUserIdProvider = { "1001" },
            )
            val page2 = api.homeSectionMore(section = 0, category = 2, page = 2)
            assertEquals(1, page2.size)
            assertEquals(SearchCategory.MANGA, page2[0].category)
            assertEquals(150, page2[0].bookmarkCount)
            assertEquals(1200, page2[0].viewCount)

            val page3 = api.homeSectionMore(section = 0, category = 2, page = 3)
            assertEquals("902", page3.single().id)
            assertTrue(page3.single().isBookmarked)

            // Cursor is exhausted (next_url=null); page 4 must not loop back to page 1.
            val beforeExhaustedHits = requests.size
            val page4 = api.homeSectionMore(section = 0, category = 2, page = 4)
            assertTrue(page4.isEmpty())
            assertEquals(beforeExhaustedHits, requests.size)
        } finally {
            server.stop(0)
        }
    }
}
