package moe.huiguang.pixiv.data

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.model.SearchAiFilter
import moe.huiguang.pixiv.data.model.SearchBookmarkPresets
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchDateRange
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.SearchRatingFilter
import moe.huiguang.pixiv.data.model.SearchSortOrder
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.PixivException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class SearchApiHttpTest {

    @Test
    fun `web search rejects invalid responses and accepts a valid empty page on retry`() = runBlocking {
        val responses = listOf("invalid", """{"error":true}""", """{"body":{"illust":{}}}""",
            """{"body":{"illust":{"data":[],"total":0}}}""")
        val calls = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/ajax/search/") { ex ->
                val body = responses[calls.getAndIncrement()].toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val api = PixivApi(baseUrl = "http://127.0.0.1:${server.address.port}")
            suspend fun search() = api.searchArtworksPage("海", SearchMode.TAG, category = SearchCategory.ILLUST)
            repeat(3) { assertTrue(runCatching { search() }.exceptionOrNull() is PixivException) }
            val page = search()
            assertTrue(page.items.isEmpty())
            assertFalse(page.hasMore)
            assertFalse(page.filteredByConditions)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `negative only tags filter recommendations including late novel tags and preserve scope and thresholds`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/ajax/") { ex ->
                val path = ex.requestURI.path
                val key = if (path == "/ajax/novel/discovery") "novels" else "illusts"
                val body = """{"body":{"$key":[
                    {"id":1,"tags":["1","2","3","4","5","6","夜"],"bookmarkCount":5000},
                    {"id":2,"tags":["海"],"bookmarkCount":100},
                    {"id":3,"tags":["夜空"],"bookmarkCount":200},
                    {"id":4,"tags":["AI"],"bookmarkCount":1000},
                    {"id":5,"tags":["海"],"bookmarkCount":99},
                    {"id":6,"tags":["海"],"bookmarkCount":101,"illustType":1},
                    {"id":7,"tags":["海"],"bookmarkCount":500,"xRestrict":1}
                ]}}""".toByteArray()
                ex.sendResponseHeaders(if (path.endsWith("/discovery")) 200 else 400, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val api = PixivApi(baseUrl = "http://127.0.0.1:${server.address.port}")
            suspend fun works(mode: SearchMode, category: SearchCategory) = api.searchArtworksPage(
                "-夜 -ai", mode, category = category, rating = SearchRatingFilter.SAFE, minBookmarks = 100,
            ).items.map { it.id }
            assertEquals(listOf("2"), works(SearchMode.TAG, SearchCategory.ILLUST))
            assertEquals(listOf("2", "3"), works(SearchMode.EXACT, SearchCategory.ILLUST))
            assertEquals(listOf("6"), works(SearchMode.TAG, SearchCategory.MANGA))
            val novels = api.searchNovelsPage("-夜 -ai", SearchMode.TAG, rating = SearchRatingFilter.SAFE, minBookmarks = 100)
            assertEquals(listOf("2", "6"), novels.items.map { it.id })
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `missing web counts are checked in bounded batches without skipping the tail or refetching the page`() = runBlocking {
        val pageCalls = AtomicInteger()
        val lookedUp = mutableListOf<Int>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/ajax/search/") { ex ->
                pageCalls.incrementAndGet()
                val missing = (1..13).joinToString(",") { """{"id":$it}""" }
                val data = """[$missing,{"id":14,"bookmarkCount":12000},{"id":15,"aiType":2}]"""
                val body = """{"body":{"illust":{"data":$data,"total":15}}}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            createContext("/ajax/illust/") { ex ->
                val id = ex.requestURI.path.substringAfterLast('/').toInt()
                lookedUp += id
                val count = when (id) {
                    1 -> 5000
                    13 -> 1000
                    else -> 999
                }
                val body = """{"body":{"bookmarkCount":$count}}""".toByteArray()
                ex.sendResponseHeaders(if (id == 4) 404 else 200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val api = PixivApi(baseUrl = "http://127.0.0.1:${server.address.port}")
            val unrestricted = api.searchArtworksPage("海", SearchMode.TAG, category = SearchCategory.ILLUST)
            assertEquals(15, unrestricted.items.size)
            assertTrue(lookedUp.isEmpty())
            val first = api.searchArtworksPage(
                "海", SearchMode.TAG, category = SearchCategory.ILLUST, aiFilter = SearchAiFilter.HIDE_AI, minBookmarks = 1000,
            )
            assertEquals(listOf("1"), first.items.map { it.id })
            assertEquals((1..6).toList(), lookedUp.sorted())
            assertTrue(first.hasMore)
            var tail = first
            repeat(2) {
                tail = api.searchArtworksPage(
                    "海", SearchMode.TAG, page = tail.nextPage, category = SearchCategory.ILLUST,
                    aiFilter = SearchAiFilter.HIDE_AI, minBookmarks = 1000, bookmarkContinuation = tail.bookmarkContinuation,
                )
            }
            assertEquals(listOf("13", "14"), tail.items.map { it.id })
            assertEquals(listOf(1000, 12000), tail.items.map { it.bookmarkCount })
            assertEquals((1..13).toList(), lookedUp.sorted())
            assertEquals(2, pageCalls.get())
            assertFalse(tail.hasMore)
            val stricter = api.searchArtworksPage(
                "海", SearchMode.TAG, category = SearchCategory.ILLUST, aiFilter = SearchAiFilter.HIDE_AI, minBookmarks = 5000,
            )
            assertEquals(listOf("1", "14"), stricter.items.map { it.id })
            // Only the inaccessible work should require a second request.
            assertEquals(listOf(4), lookedUp.drop(13))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `web bookmark check skips single item 500 error and keeps verified matches`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/ajax/search/") { ex ->
                val body = """{"body":{"illust":{"data":[{"id":1},{"id":2},{"id":3}],"total":3}}}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            createContext("/ajax/illust/") { ex ->
                val id = ex.requestURI.path.substringAfterLast('/').toInt()
                if (id == 2) {
                    val body = """{"error":true}""".toByteArray()
                    ex.sendResponseHeaders(500, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                } else {
                    val body = """{"body":{"bookmarkCount":${if (id == 3) 2000 else 100}}}""".toByteArray()
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
            }
            start()
        }
        try {
            val api = PixivApi(baseUrl = "http://127.0.0.1:${server.address.port}")
            val result = api.searchArtworksPage(
                "海", SearchMode.TAG, category = SearchCategory.ILLUST, minBookmarks = 1000,
            )
            assertEquals(listOf("3"), result.items.map { it.id })
            assertTrue(result.filteredByConditions)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `app api searchNovelsPage marks filteredByConditions when client filter drops items`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/search/novel") { ex ->
                val body = """
                    {
                      "novels": [
                        {
                          "id": "901",
                          "title": "Low",
                          "x_restrict": 0,
                          "total_bookmarks": 50,
                          "text_length": 1000,
                          "tags": [],
                          "image_urls": {"medium": "https://i.pximg.net/n901.jpg"},
                          "user": {"id": "1", "name": "U"}
                        }
                      ],
                      "next_url": "https://app-api.pixiv.net/v1/search/novel?offset=30"
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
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
            )
            val result = api.searchNovelsPage("海", SearchMode.TAG, minBookmarks = 1000)
            assertTrue(result.items.isEmpty())
            assertTrue(result.hasMore)
            assertTrue(result.filteredByConditions)
        } finally {
            server.stop(0)
        }
    }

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
                                          "bookmarkCount": 10000,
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
                                          "bookmarkCount": 1000,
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
                    val manga = api.searchArtworksPage(query, scope, category = SearchCategory.MANGA, minBookmarks = 1000)
                    assertEquals(listOf("101"), manga.items.map { it.id })
                    assertEquals(listOf("201"), api.searchNovelsPage(query, scope, minBookmarks = 1000).items.map { it.id })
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

                // The fallback must keep the original query, including its match scope.
                val hiddenAiHigh = appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    aiFilter = SearchAiFilter.HIDE_AI,
                    minBookmarks = 1000,
                )
                assertEquals(listOf("30"), hiddenAiHigh.items.map { it.id })
                assertTrue(illustQueries.last().contains("search_ai_type=0"))
                assertTrue(illustQueries[1].contains("bookmark_num_min=1000"))
                assertFalse(illustQueries.last().contains("users"))
                assertTrue(illustQueries.last().contains("search_target=partial_match_for_tags"))

                // Subsequent queries skip the rejected parameter for this session.
                val beforeFollowUpCount = illustQueries.size
                appApi.searchArtworksPage(
                    word = "風景",
                    mode = SearchMode.TAG,
                    page = 1,
                    minBookmarks = 5000,
                )
                assertEquals(beforeFollowUpCount + 1, illustQueries.size)
                assertFalse(illustQueries.last().contains("bookmark_num_min"))
                assertFalse(illustQueries.last().contains("users"))

                val preview = appApi.searchArtworksPage(
                    word = "風景", mode = SearchMode.TAG, order = SearchSortOrder.POPULAR, minBookmarks = 1000,
                )
                assertEquals(listOf("99"), preview.items.map { it.id })
                assertFalse(previewQueries.last().contains("users"))

                // KEYWORD mode preserves title_and_caption.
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
    fun `ignored minimum keeps all qualifying works and the original query across pages`() = runBlocking {
        val queries = mutableListOf<String>()
        val novelQueries = mutableListOf<String>()
        val counts = SearchBookmarkPresets.flatMap { listOf(it - 1, it, it + 1) } + 50000
        val works = counts.joinToString(",") { count ->
            val tag = if (count == 50000) "白髪50000users入り" else "白髪"
            """{"id":$count,"type":"illust","total_bookmarks":$count,"tags":[{"name":"$tag"}]}"""
        }
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/search/novel") { ex ->
                novelQueries += ex.requestURI.rawQuery
                val body = """{"novels":[{"id":1,"total_bookmarks":5000}],"next_url":"next"}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            createContext("/v1/search/illust") { ex ->
                queries += java.net.URLDecoder.decode(ex.requestURI.rawQuery, "UTF-8")
                val body = """{"illusts":[$works,{"id":99999}],"next_url":"next"}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val api = PixivApi(
                baseUrl = url, appApiBaseUrl = url,
                oauthTokenProvider = { "oauth-token" }, oauthRefreshTokenProvider = { "refresh-token" },
                oauthExpiresAtProvider = { Long.MAX_VALUE }, oauthUserIdProvider = { "1001" },
            )
            for (page in 1..2) {
                val novels = api.searchNovelsPage("白髪", SearchMode.TAG, page = page, minBookmarks = 5000)
                assertEquals(5000, novels.items.single().bookmarkCount)
            }
            assertEquals(2, novelQueries.size)
            assertTrue(novelQueries.all { it.contains("bookmark_num_min=5000") })
            for (minimum in SearchBookmarkPresets) {
                val result = api.searchArtworksPage(
                    word = "白髪", mode = SearchMode.EXACT, order = SearchSortOrder.POPULAR, minBookmarks = minimum,
                )
                assertEquals(counts.filter { it >= minimum }, result.items.map { it.bookmarkCount })
                assertTrue(result.hasMore)
                assertEquals(2, result.nextPage)
            }
            assertEquals(SearchBookmarkPresets.size, queries.size)
            assertTrue(queries.first().contains("bookmark_num_min=100"))
            assertTrue(queries.all { it.contains("word=白髪&search_target=exact_match_for_tags") })
            api.searchArtworksPage("白髪", SearchMode.EXACT, page = 2, order = SearchSortOrder.POPULAR, minBookmarks = 10000)
            assertTrue(queries.last().contains("sort=popular_desc&offset=30"))
            assertFalse(queries.last().contains("bookmark_num_min"))
            assertFalse(queries.last().contains("users"))
            val unrestricted = api.searchArtworksPage("白髪 5000users入り", SearchMode.TAG)
            assertTrue(queries.last().contains("word=白髪 5000users入り&"))
            assertEquals(-1, unrestricted.items.last().bookmarkCount)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `novel app search omits illust filter and uses popular preview for popular order`() = runBlocking {
        val novelQueries = mutableListOf<String>()
        val previewQueries = mutableListOf<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/search/novel") { ex ->
                novelQueries += ex.requestURI.rawQuery.orEmpty()
                val body = """{"novels":[{"id":"7","title":"Zombie"}],"next_url":"next"}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            createContext("/v1/search/popular-preview/novel") { ex ->
                previewQueries += ex.requestURI.rawQuery.orEmpty()
                val body = """{"novels":[{"id":"8","title":"Popular Zombie"}]}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val api = PixivApi(
                baseUrl = url, appApiBaseUrl = url,
                oauthTokenProvider = { "oauth-token" }, oauthRefreshTokenProvider = { "refresh-token" },
                oauthExpiresAtProvider = { Long.MAX_VALUE }, oauthUserIdProvider = { "1001" },
            )
            val newest = api.searchNovelsPage("丧尸", SearchMode.TAG, order = SearchSortOrder.NEWEST)
            assertEquals(listOf("7"), newest.items.map { it.id })
            val query = novelQueries.single()
            assertTrue(query.contains("search_target=partial_match_for_tags"))
            assertTrue(query.contains("sort=date_desc"))
            assertTrue(query.contains("include_translated_tag_results=true"))
            assertTrue(query.contains("merge_plain_keyword_results=true"))
            assertFalse(query.contains("filter=for_android"))

            val popular = api.searchNovelsPage("丧尸", SearchMode.TAG, order = SearchSortOrder.POPULAR)
            assertEquals(listOf("8"), popular.items.map { it.id })
            assertEquals(1, novelQueries.size)
            val previewQuery = previewQueries.single()
            assertTrue(previewQuery.contains("search_target=partial_match_for_tags"))
            assertFalse(previewQuery.contains("sort="))
            assertFalse(previewQuery.contains("filter=for_android"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `novel search falls back to web results when app api returns HTTP 400`() = runBlocking {
        val appCalls = AtomicInteger()
        val webCalls = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/search/novel") { ex ->
                appCalls.incrementAndGet()
                val body = """{"error":{"message":"bad request"}}""".toByteArray()
                ex.sendResponseHeaders(400, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            createContext("/ajax/search/novels/") { ex ->
                webCalls.incrementAndGet()
                val body = """
                    {"error":false,"body":{"novel":{"total":1,"data":[
                      {"id":"301","title":"Web Zombie","bookmarkCount":1000,"xRestrict":0,
                       "url":"https://i.pximg.net/c/240x480/novel/301.jpg","userId":"20",
                       "userName":"B","textCount":3200,"readingTime":400,"tags":["丧尸"]}
                    ]}}}
                """.trimIndent().toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val url = "http://127.0.0.1:${server.address.port}"
            val api = PixivApi(
                baseUrl = url, appApiBaseUrl = url,
                oauthTokenProvider = { "oauth-token" }, oauthRefreshTokenProvider = { "refresh-token" },
                oauthExpiresAtProvider = { Long.MAX_VALUE }, oauthUserIdProvider = { "1001" },
            )
            val result = api.searchNovelsPage("丧尸", SearchMode.TAG)
            assertEquals(1, appCalls.get())
            assertEquals(1, webCalls.get())
            assertEquals(listOf("301"), result.items.map { it.id })
        } finally {
            server.stop(0)
        }
    }
}
