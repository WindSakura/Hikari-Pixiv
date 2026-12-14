package moe.huiguang.pixiv.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.model.SearchAiFilter
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchDateRange
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.SearchRatingFilter
import moe.huiguang.pixiv.data.model.SearchSortOrder
import moe.huiguang.pixiv.data.net.PixivApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class SearchApiHttpTest {

    @Test
    fun `web searchArtworksPage and searchNovelsPage hit only their own endpoint and forward date and category`() =
        runBlocking {
            val artworkCalls = AtomicInteger()
            val novelCalls = AtomicInteger()
            var lastArtQuery = ""
            var lastNovelQuery = ""
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { ex ->
                    val path = ex.requestURI.rawPath
                    val query = ex.requestURI.rawQuery.orEmpty()
                    val (code, body) = when {
                        path.startsWith("/ajax/search/manga/") -> {
                            artworkCalls.incrementAndGet()
                            lastArtQuery = query
                            200 to """
                                {
                                  "error": false,
                                  "body": {
                                    "manga": {
                                      "total": 120,
                                      "data": [
                                        {
                                          "id": "101",
                                          "title": "Manga 101",
                                          "illustType": 1,
                                          "xRestrict": 0,
                                          "url": "https://i.pximg.net/c/250x250_80_a2/img-master/101_square1200.jpg",
                                          "userId": "10",
                                          "userName": "A",
                                          "width": 800,
                                          "height": 1200,
                                          "pageCount": 5,
                                          "tags": ["風景"]
                                        }
                                      ]
                                    }
                                  }
                                }
                            """.trimIndent()
                        }
                        path.startsWith("/ajax/search/novels/") -> {
                            novelCalls.incrementAndGet()
                            lastNovelQuery = query
                            200 to """
                                {
                                  "error": false,
                                  "body": {
                                    "novel": {
                                      "total": 1,
                                      "data": [
                                        {
                                          "id": "201",
                                          "title": "Novel 201",
                                          "xRestrict": 0,
                                          "url": "https://i.pximg.net/c/240x480/novel/201.jpg",
                                          "userId": "20",
                                          "userName": "B",
                                          "textCount": 3200,
                                          "readingTime": 400,
                                          "tags": ["風景"]
                                        }
                                      ]
                                    }
                                  }
                                }
                            """.trimIndent()
                        }
                        else -> 404 to "{}"
                    }
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(code, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val api = PixivApi(
                    baseUrl = "http://127.0.0.1:${server.address.port}",
                    clockMillis = { 1_765_324_800_000L },
                )
                val artPage = api.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    order = SearchSortOrder.OLDEST,
                    rating = SearchRatingFilter.SAFE,
                    dateRange = SearchDateRange.LAST_WEEK,
                    category = SearchCategory.MANGA,
                )
                assertEquals(1, artworkCalls.get())
                assertEquals(0, novelCalls.get())
                assertEquals(listOf("101"), artPage.items.map { it.id })
                assertTrue(artPage.hasMore)
                assertEquals(2, artPage.nextPage)
                assertTrue(lastArtQuery.contains("type=manga"))
                assertTrue(lastArtQuery.contains("order=date"))
                assertTrue(lastArtQuery.contains("mode=safe"))
                assertTrue(lastArtQuery.contains("scd="))
                assertTrue(lastArtQuery.contains("ecd="))

                val novelPage = api.searchNovelsPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    dateRange = SearchDateRange.LAST_MONTH,
                )
                assertEquals(1, artworkCalls.get())
                assertEquals(1, novelCalls.get())
                assertEquals(listOf("201"), novelPage.items.map { it.id })
                assertFalse(novelPage.hasMore)
                assertTrue(lastNovelQuery.contains("scd="))
                assertTrue(lastNovelQuery.contains("ecd="))
                for ((scope, art, novel) in listOf(
                    Triple(SearchMode.TAG, "s_tag", "s_tag_only"),
                    Triple(SearchMode.EXACT, "s_tag_full", "s_tag_full"),
                    Triple(SearchMode.TITLE, "s_tc", "s_tc"),
                    Triple(SearchMode.ALL, "s_tag_tc", "s_tag"),
                )) {
                    val query = "海 ~#朝 ~#夕 -夜"
                    api.searchArtworksPage(query, scope, category = SearchCategory.MANGA)
                    api.searchNovelsPage(query, scope)
                    assertTrue("s_mode=$art" in lastArtQuery.split('&'))
                    assertTrue("s_mode=$novel" in lastNovelQuery.split('&'))
                    for (params in listOf(lastArtQuery, lastNovelQuery)) {
                        assertTrue(java.net.URLDecoder.decode(params, "UTF-8").contains("word=海 -夜 (朝 OR 夕)&"))
                    }
                }
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `app api searchArtworksPage keeps hasMore true when next_url exists despite client rating filtering`() =
        runBlocking {
            val novelCalls = AtomicInteger()
            var capturedArtQuery = ""
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { ex ->
                    val path = ex.requestURI.rawPath
                    val query = ex.requestURI.rawQuery.orEmpty()
                    val (code, body) = when (path) {
                        "/v1/search/illust" -> {
                            capturedArtQuery = query
                            200 to """
                                {
                                  "illusts": [
                                    {
                                      "id": "501",
                                      "title": "Safe Only",
                                      "type": "illust",
                                      "x_restrict": 0,
                                      "image_urls": { "square_medium": "https://i.pximg.net/s501.jpg", "medium": "https://i.pximg.net/m501.jpg" },
                                      "user": { "id": "10", "name": "Auth" },
                                      "width": 800,
                                      "height": 1000,
                                      "page_count": 1,
                                      "tags": []
                                    }
                                  ],
                                  "next_url": "https://app-api.pixiv.net/v1/search/illust?offset=30"
                                }
                            """.trimIndent()
                        }
                        "/v1/search/novel" -> {
                            novelCalls.incrementAndGet()
                            200 to """{"novels":[]}"""
                        }
                        else -> 404 to "{}"
                    }
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(code, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val url = "http://127.0.0.1:${server.address.port}"
                val api = PixivApi(
                    baseUrl = url,
                    appApiBaseUrl = url,
                    oauthTokenProvider = { "oauth-token" },
                    oauthRefreshTokenProvider = { "refresh-token" },
                    oauthExpiresAtProvider = { Long.MAX_VALUE },
                    oauthUserIdProvider = { "1001" },
                    clockMillis = { 1_765_324_800_000L },
                )
                val result = api.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    rating = SearchRatingFilter.R18,
                    dateRange = SearchDateRange.LAST_YEAR,
                )
                assertEquals(0, novelCalls.get())
                assertTrue(result.items.isEmpty())
                assertTrue(result.hasMore)
                assertEquals(2, result.nextPage)
                assertTrue(capturedArtQuery.contains("start_date="))
                assertTrue(capturedArtQuery.contains("end_date="))
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `searchTagAutocomplete parses web and app candidates, skips PIDs and URLs, and caches repeat queries`() =
        runBlocking {
            val webCalls = AtomicInteger()
            val appCalls = AtomicInteger()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { ex ->
                    val path = ex.requestURI.rawPath
                    val (code, body) = when (path) {
                        "/rpc/cps.php" -> {
                            webCalls.incrementAndGet()
                            200 to """
                                {
                                  "candidates": [
                                    {"tag_name": "初音ミク", "tag_translation": "初音未来"},
                                    {"tag_name": "初音ミク", "tag_translation": "duplicate"},
                                    {"tag_name": "初音ミク1000users入り", "tag_translation": null}
                                  ]
                                }
                            """.trimIndent()
                        }
                        "/v2/search/autocomplete" -> {
                            appCalls.incrementAndGet()
                            200 to """
                                {
                                  "tags": [
                                    {"name": "風景", "translated_name": "scenery"},
                                    {"name": "夜景", "translated_name": "夜景"}
                                  ]
                                }
                            """.trimIndent()
                        }
                        else -> 404 to "{}"
                    }
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(code, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val url = "http://127.0.0.1:${server.address.port}"
                var now = 10_000L
                val webApi = PixivApi(baseUrl = url, clockMillis = { now })

                assertTrue(webApi.searchTagAutocomplete("12345678").isEmpty())
                assertTrue(webApi.searchTagAutocomplete("https://www.pixiv.net/artworks/123").isEmpty())
                assertEquals(0, webCalls.get())

                val webSuggestions = webApi.searchTagAutocomplete("初音")
                assertEquals(2, webSuggestions.size)
                assertEquals("初音ミク", webSuggestions[0].tag)
                assertEquals("初音未来", webSuggestions[0].translatedName)
                assertEquals("", webSuggestions[1].translatedName)

                // Cached hit within 60s TTL.
                webApi.searchTagAutocomplete("初音")
                assertEquals(1, webCalls.get())

                val appApi = PixivApi(
                    baseUrl = url,
                    appApiBaseUrl = url,
                    oauthTokenProvider = { "oauth-token" },
                    oauthRefreshTokenProvider = { "refresh-token" },
                    oauthExpiresAtProvider = { Long.MAX_VALUE },
                    oauthUserIdProvider = { "1001" },
                    clockMillis = { now },
                )
                val appSuggestions = appApi.searchTagAutocomplete("風")
                assertEquals(2, appSuggestions.size)
                assertEquals("風景", appSuggestions[0].tag)
                assertEquals("scenery", appSuggestions[0].translatedName)
                assertEquals("", appSuggestions[1].translatedName)
                assertEquals(1, appCalls.get())
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `search target follows selected scope regardless of token count`() =
        runBlocking {
            val queries = mutableListOf<String>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/v1/search/illust") { ex ->
                    queries += ex.requestURI.rawQuery.orEmpty()
                    val body = """{"illusts": [], "next_url": null}"""
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val url = "http://127.0.0.1:${server.address.port}"
                val appApi = PixivApi(
                    baseUrl = url,
                    appApiBaseUrl = url,
                    oauthTokenProvider = { "oauth-token" },
                    oauthRefreshTokenProvider = { "refresh-token" },
                    oauthExpiresAtProvider = { Long.MAX_VALUE },
                    oauthUserIdProvider = { "1001" },
                )
                appApi.searchArtworksPage(word = "風景", mode = SearchMode.TAG, page = 1)
                appApi.searchArtworksPage(word = "風景 青空 -AI", mode = SearchMode.TAG, page = 1)
                appApi.searchArtworksPage(word = "風景 ~#青空 ~#海 -AI", mode = SearchMode.EXACT)
                appApi.searchArtworksPage(word = "風景 -AI", mode = SearchMode.TITLE)
                assertEquals(4, queries.size)
                assertTrue(queries[0].contains("search_target=partial_match_for_tags"))
                assertTrue(queries[1].contains("search_target=partial_match_for_tags"))
                assertTrue(queries[2].contains("search_target=exact_match_for_tags"))
                assertTrue(java.net.URLDecoder.decode(queries[2], "UTF-8").contains("word=風景 -AI (青空 OR 海)&"))
                assertTrue(queries[3].contains("search_target=title_and_caption"))
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `tagCoverPreview caches web cover lookups cleanly`() =
        runBlocking {
            val coverCalls = AtomicInteger()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { ex ->
                    coverCalls.incrementAndGet()
                    val body = """
                        {
                          "error": false,
                          "body": {
                            "illust": {
                              "data": [
                                {"id": "77", "title": "T", "url": "https://i.pximg.net/77.jpg", "userId": "1", "userName": "U", "xRestrict": 0}
                              ]
                            }
                          }
                        }
                    """.trimIndent()
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val api = PixivApi(baseUrl = "http://127.0.0.1:${server.address.port}")
                val first = api.tagCoverPreview("初音ミク")
                val second = api.tagCoverPreview("#初音ミク")
                assertEquals("https://i.pximg.net/77.jpg", first)
                assertEquals(first, second)
                assertEquals(1, coverCalls.get())
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `app api handles popular preview fallback and AI and minBookmarks filtering`() =
        runBlocking {
            val illustQueries = mutableListOf<String>()
            val previewQueries = mutableListOf<String>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/v1/search/illust") { ex ->
                    val query = ex.requestURI.rawQuery.orEmpty()
                    illustQueries += query
                    val (code, body) = if (query.contains("sort=popular_desc") || query.contains("bookmark_num_min=")) {
                        400 to """{"error": {"user_message": "premium_required"}}"""
                    } else {
                        200 to """
                            {
                              "illusts": [
                                {
                                  "id": 10,
                                  "title": "Human Low",
                                  "type": "illust",
                                  "x_restrict": 0,
                                  "illust_ai_type": 1,
                                  "total_bookmarks": 50,
                                  "width": 600,
                                  "height": 800,
                                  "page_count": 1,
                                  "tags": [{"name": "風景"}],
                                  "image_urls": {"medium": "https://i.pximg.net/10.jpg", "large": "https://i.pximg.net/10_l.jpg"},
                                  "user": {"id": 1, "name": "U1"}
                                },
                                {
                                  "id": 20,
                                  "title": "AI High",
                                  "type": "illust",
                                  "x_restrict": 0,
                                  "illust_ai_type": 2,
                                  "total_bookmarks": 1500,
                                  "width": 600,
                                  "height": 800,
                                  "page_count": 1,
                                  "tags": [{"name": "風景"}],
                                  "image_urls": {"medium": "https://i.pximg.net/20.jpg", "large": "https://i.pximg.net/20_l.jpg"},
                                  "user": {"id": 2, "name": "U2"}
                                },
                                {
                                  "id": 30,
                                  "title": "Human High",
                                  "type": "illust",
                                  "x_restrict": 0,
                                  "illust_ai_type": 1,
                                  "total_bookmarks": 1200,
                                  "width": 600,
                                  "height": 800,
                                  "page_count": 1,
                                  "tags": [{"name": "風景"}],
                                  "image_urls": {"medium": "https://i.pximg.net/30.jpg", "large": "https://i.pximg.net/30_l.jpg"},
                                  "user": {"id": 3, "name": "U3"}
                                }
                              ],
                              "next_url": null
                            }
                        """.trimIndent()
                    }
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(code, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                createContext("/v1/search/popular-preview/illust") { ex ->
                    previewQueries += ex.requestURI.rawQuery.orEmpty()
                    val body = """
                        {
                          "illusts": [
                            {
                              "id": 99,
                              "title": "Popular Preview",
                              "type": "illust",
                              "x_restrict": 0,
                              "illust_ai_type": 1,
                              "total_bookmarks": 5000,
                              "width": 800,
                              "height": 1000,
                              "page_count": 1,
                              "tags": [{"name": "風景"}],
                              "image_urls": {"medium": "https://i.pximg.net/99.jpg", "large": "https://i.pximg.net/99_l.jpg"},
                              "user": {"id": 9, "name": "U9"}
                            }
                          ]
                        }
                    """.trimIndent()
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val url = "http://127.0.0.1:${server.address.port}"
                val appApi = PixivApi(
                    baseUrl = url,
                    appApiBaseUrl = url,
                    oauthTokenProvider = { "oauth-token" },
                    oauthRefreshTokenProvider = { "refresh-token" },
                    oauthExpiresAtProvider = { Long.MAX_VALUE },
                    oauthUserIdProvider = { "1001" },
                )

                val pop1 = appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    order = SearchSortOrder.POPULAR,
                )
                assertEquals(listOf("99"), pop1.items.map { it.id })
                assertFalse(pop1.hasMore)
                assertEquals(1, previewQueries.size)

                // Subsequent page 1 skips gated /v1/search/illust and hits preview directly.
                appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    order = SearchSortOrder.POPULAR,
                )
                assertEquals(1, illustQueries.size)
                assertEquals(2, previewQueries.size)

                // Premium-gated bookmark_num_min accelerates TAG queries via `<N>users入り` + partial_match_for_tags.
                val hiddenAiHigh = appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    aiFilter = SearchAiFilter.HIDE_AI,
                    minBookmarks = 1000,
                )
                assertEquals(listOf("30"), hiddenAiHigh.items.map { it.id })
                assertTrue(illustQueries.last().contains("search_ai_type=0"))
                assertTrue(illustQueries.last().contains("1000users%E5%85%A5%E3%82%8A"))
                assertTrue(illustQueries.last().contains("search_target=partial_match_for_tags"))

                // Once gated for the session, subsequent TAG minBookmarks queries go straight to `users入り` without probing bookmark_num_min.
                val beforeFollowUpCount = illustQueries.size
                appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    minBookmarks = 5000,
                )
                assertEquals(beforeFollowUpCount + 1, illustQueries.size)
                assertFalse(illustQueries.last().contains("bookmark_num_min"))
                assertTrue(illustQueries.last().contains("5000users%E5%85%A5%E3%82%8A"))

                // KEYWORD mode preserves title_and_caption instead of injecting tag-only `users入り`.
                appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.KEYWORD,
                    page = 1,
                    minBookmarks = 1000,
                )
                assertTrue(illustQueries.last().contains("search_target=title_and_caption"))
                assertFalse(illustQueries.last().contains("1000users"))

                val onlyAi = appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    aiFilter = SearchAiFilter.ONLY_AI,
                )
                assertEquals(listOf("20"), onlyAi.items.map { it.id })
            } finally {
                server.stop(0)
            }
        }

    @Test
    fun `app api detects silently ignored bookmark_num_min on HTTP 200 and switches session to users入り`() =
        runBlocking {
            val queries = mutableListOf<String>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/v1/search/illust") { ex ->
                    val query = ex.requestURI.rawQuery.orEmpty()
                    queries += query
                    val body = if (query.contains("5000users")) {
                        """
                            {
                              "illusts": [
                                {
                                  "id": 777,
                                  "title": "High Tagged",
                                  "type": "illust",
                                  "x_restrict": 0,
                                  "illust_ai_type": 1,
                                  "total_bookmarks": 8200,
                                  "width": 800,
                                  "height": 1000,
                                  "page_count": 1,
                                  "tags": [{"name": "白髪"}, {"name": "白髪5000users入り"}],
                                  "image_urls": {"medium": "https://i.pximg.net/777.jpg", "large": "https://i.pximg.net/777_l.jpg"},
                                  "user": {"id": 7, "name": "U7"}
                                }
                              ],
                              "next_url": null
                            }
                        """.trimIndent()
                    } else {
                        // Server returns HTTP 200 with low-bookmark works, ignoring bookmark_num_min.
                        """
                            {
                              "illusts": [
                                {
                                  "id": 111,
                                  "title": "Low Ignored",
                                  "type": "illust",
                                  "x_restrict": 0,
                                  "illust_ai_type": 1,
                                  "total_bookmarks": 12,
                                  "width": 600,
                                  "height": 800,
                                  "page_count": 1,
                                  "tags": [{"name": "白髪"}],
                                  "image_urls": {"medium": "https://i.pximg.net/111.jpg", "large": "https://i.pximg.net/111_l.jpg"},
                                  "user": {"id": 1, "name": "U1"}
                                }
                              ],
                              "next_url": "https://app-api.pixiv.net/v1/search/illust?offset=30"
                            }
                        """.trimIndent()
                    }
                    val bytes = body.toByteArray()
                    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                    ex.sendResponseHeaders(200, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                start()
            }
            try {
                val url = "http://127.0.0.1:${server.address.port}"
                val appApi = PixivApi(
                    baseUrl = url,
                    appApiBaseUrl = url,
                    oauthTokenProvider = { "oauth-token" },
                    oauthRefreshTokenProvider = { "refresh-token" },
                    oauthExpiresAtProvider = { Long.MAX_VALUE },
                    oauthUserIdProvider = { "1001" },
                )

                val page1 = appApi.searchArtworksPage(
                    word = "白髪",
                    mode = SearchMode.TAG,
                    page = 1,
                    minBookmarks = 5000,
                )
                assertEquals(listOf("777"), page1.items.map { it.id })
                assertEquals(2, queries.size)
                assertTrue(queries[0].contains("bookmark_num_min=5000"))
                assertTrue(queries[1].contains("5000users%E5%85%A5%E3%82%8A"))
                assertTrue(queries[1].contains("search_target=partial_match_for_tags"))

                // Subsequent request uses `users入り` directly in 1 call without probing bookmark_num_min.
                val pageNext = appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.EXACT,
                    page = 1,
                    minBookmarks = 5000,
                )
                assertEquals(listOf("777"), pageNext.items.map { it.id })
                assertEquals(3, queries.size)
                assertFalse(queries[2].contains("bookmark_num_min"))
                assertTrue(queries[2].contains("5000users%E5%85%A5%E3%82%8A"))
                assertTrue(queries[2].contains("search_target=exact_match_for_tags"))
            } finally {
                server.stop(0)
            }
        }
}
