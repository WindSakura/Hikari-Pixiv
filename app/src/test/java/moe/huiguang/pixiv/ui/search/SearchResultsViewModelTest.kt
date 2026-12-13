package moe.huiguang.pixiv.ui.search

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.model.SearchAiFilter
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchDateRange
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.SearchRatingFilter
import moe.huiguang.pixiv.data.model.SearchSortOrder
import moe.huiguang.pixiv.data.model.SearchStreamPage
import moe.huiguang.pixiv.data.model.TagMetadata
import moe.huiguang.pixiv.data.model.UserSearchItem
import moe.huiguang.pixiv.data.model.UserSearchResult
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.ContentFilterPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchResultsViewModelTest {

    private inner class FakeSearchDataSource : SearchDataSource {
        val streamCalls = mutableListOf<Triple<SearchStreamSlot, Int, SearchSortOrder>>()
        val userCalls = mutableListOf<Int>()
        var metadataCalls = 0

        var streamHandler: suspend (
            word: String,
            mode: SearchMode,
            slot: SearchStreamSlot,
            page: Int,
            order: SearchSortOrder,
            rating: SearchRatingFilter,
            dateRange: SearchDateRange,
            aiFilter: SearchAiFilter,
            minBookmarks: Int,
        ) -> SearchStreamPage = { word, _, slot, page, _, _, _, _, _ ->
            val category = when (slot) {
                SearchStreamSlot.NOVEL -> SearchCategory.NOVEL
                SearchStreamSlot.MANGA -> SearchCategory.MANGA
                SearchStreamSlot.ILLUST -> SearchCategory.ILLUST
            }
            SearchStreamPage(
                items = listOf(sampleWork("$word-${slot.name}-$page", category)),
                hasMore = page < 2,
                nextPage = page + 1,
            )
        }

        var userHandler: suspend (String, Int) -> UserSearchResult = { _, page ->
            UserSearchResult(
                users = listOf(UserSearchItem(userId = "u$page", userName = "User $page", avatarUrl = "")),
                requiresLogin = false,
            )
        }

        var metadataHandler: suspend (String, SearchRatingFilter) -> TagMetadata? = { word, _ ->
            TagMetadata(tag = word, englishName = "scenery", illustTotal = 100, novelTotal = 20)
        }

        override suspend fun fetchStreamPage(
            word: String,
            mode: SearchMode,
            slot: SearchStreamSlot,
            page: Int,
            order: SearchSortOrder,
            rating: SearchRatingFilter,
            dateRange: SearchDateRange,
            aiFilter: SearchAiFilter,
            minBookmarks: Int,
        ): SearchStreamPage {
            streamCalls += Triple(slot, page, order)
            return streamHandler(word, mode, slot, page, order, rating, dateRange, aiFilter, minBookmarks)
        }

        override suspend fun fetchTagMetadata(
            word: String,
            rating: SearchRatingFilter,
        ): TagMetadata? {
            metadataCalls++
            return metadataHandler(word, rating)
        }

        override suspend fun fetchUsers(nick: String, page: Int): UserSearchResult {
            userCalls += page
            return userHandler(nick, page)
        }
    }

    @Test
    fun `keyword mode loads each of the four tabs lazily`() = runBlocking {
        val ds = FakeSearchDataSource()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "miku",
                initialMode = SearchMode.KEYWORD,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope,
            )

            vm.ensureTabLoaded(0)
            assertEquals(listOf(Triple(SearchStreamSlot.ILLUST, 1, SearchSortOrder.NEWEST)), ds.streamCalls)
            assertTrue(ds.userCalls.isEmpty())

            vm.ensureTabLoaded(1)
            assertEquals(SearchStreamSlot.MANGA, ds.streamCalls[1].first)

            vm.ensureTabLoaded(2)
            assertEquals(SearchStreamSlot.NOVEL, ds.streamCalls[2].first)

            vm.ensureTabLoaded(3)
            assertEquals(listOf(1), ds.userCalls)
            assertEquals(listOf("u1"), vm.uiState.value.users.users.map { it.userId })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `bounded auto-fill continues across filtered pages while hasMore is true`() = runBlocking {
        val ds = FakeSearchDataSource().apply {
            streamHandler = { _, _, _, page, _, _, _, _, _ ->
                when (page) {
                    1, 2 -> SearchStreamPage(
                        items = listOf(sampleWork("r18-$page", SearchCategory.ILLUST, xRestrict = 1)),
                        hasMore = true,
                        nextPage = page + 1,
                    )
                    else -> SearchStreamPage(
                        items = List(4) { idx -> sampleWork("safe-$idx", SearchCategory.ILLUST, xRestrict = 0) },
                        hasMore = false,
                        nextPage = page + 1,
                    )
                }
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "風景",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(r18 = ContentFilterPolicy.FILTER),
                coroutineScopeOverride = scope,
            )

            vm.ensureTabLoaded(0)
            val stream = vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST)
            assertEquals(listOf(1, 2, 3), ds.streamCalls.map { it.second })
            assertEquals(6, stream.items.size)
            assertTrue(stream.endReached)
            assertFalse(stream.loading)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `filter update cancels in-flight work request and preserves loaded authors`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var cancelledOldJob = false
        val ds = FakeSearchDataSource().apply {
            streamHandler = { _, _, _, page, order, _, _, _, _ ->
                if (order == SearchSortOrder.NEWEST) {
                    try {
                        gate.await()
                    } catch (e: Throwable) {
                        cancelledOldJob = true
                        throw e
                    }
                }
                SearchStreamPage(
                    items = listOf(sampleWork("${order.name}-$page", SearchCategory.ILLUST)),
                    hasMore = false,
                    nextPage = page + 1,
                )
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "miku",
                initialMode = SearchMode.KEYWORD,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope,
            )

            vm.ensureTabLoaded(3)
            assertEquals(listOf("u1"), vm.uiState.value.users.users.map { it.userId })

            vm.ensureTabLoaded(0)
            assertTrue(vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).loading)

            vm.updateFilters(
                sortOrder = SearchSortOrder.OLDEST,
                dateRange = SearchDateRange.LAST_WEEK,
                activeTab = 0,
            )
            assertTrue(cancelledOldJob)
            val updated = vm.uiState.value
            assertEquals(SearchSortOrder.OLDEST, updated.sortOrder)
            assertEquals(SearchDateRange.LAST_WEEK, updated.dateRange)
            assertEquals(listOf("OLDEST-1"), updated.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id })
            assertEquals(listOf("u1"), updated.users.users.map { it.userId })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `switchQuery updates query in place and cancels prior in-flight calls`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        var cancelledFirst = false
        val ds = FakeSearchDataSource().apply {
            streamHandler = { word, _, slot, page, _, _, _, _, _ ->
                if (word == "typo") {
                    try {
                        gate.await()
                    } catch (e: Throwable) {
                        cancelledFirst = true
                        throw e
                    }
                }
                SearchStreamPage(
                    items = listOf(sampleWork("$word-${slot.name}-$page", SearchCategory.ILLUST)),
                    hasMore = false,
                    nextPage = page + 1,
                )
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "typo",
                initialMode = SearchMode.KEYWORD,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope,
            )
            vm.ensureTabLoaded(0)
            assertTrue(vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).loading)

            vm.switchQuery("東方", SearchMode.TAG, activeTab = 0)
            assertTrue(cancelledFirst)
            assertEquals("東方", vm.uiState.value.query)
            assertEquals(SearchMode.TAG, vm.uiState.value.mode)
            assertEquals(
                listOf("東方-ILLUST-1"),
                vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id },
            )
            assertNotNull(vm.uiState.value.tagMetadata)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `cache restores tag streams, metadata, and authors on ViewModel recreation`() = runBlocking {
        val ds = FakeSearchDataSource()
        val cache = SearchResultsCache()
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val firstVm = SearchResultsViewModel(
                initialQuery = "風景",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = cache,
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope1,
            )
            firstVm.ensureTabLoaded(0)
            firstVm.ensureTabLoaded(3)
            assertNotNull(firstVm.uiState.value.tagMetadata)
        } finally {
            scope1.cancel()
        }

        val streamCallsAfterFirst = ds.streamCalls.size
        val userCallsAfterFirst = ds.userCalls.size
        val metaCallsAfterFirst = ds.metadataCalls

        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val secondVm = SearchResultsViewModel(
                initialQuery = "風景",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = cache,
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope2,
            )
            secondVm.ensureTabLoaded(0)
            secondVm.ensureTabLoaded(3)
            assertEquals(streamCallsAfterFirst, ds.streamCalls.size)
            assertEquals(userCallsAfterFirst, ds.userCalls.size)
            assertEquals(metaCallsAfterFirst, ds.metadataCalls)
            assertEquals(listOf("風景-ILLUST-1"), secondVm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id })
            assertEquals(listOf("u1"), secondVm.uiState.value.users.users.map { it.userId })
            assertEquals("scenery", secondVm.uiState.value.tagMetadata?.englishName)
        } finally {
            scope2.cancel()
        }
    }

    @Test
    fun `compound multi-tag query skips single-tag metadata fetch while loading tag streams`() = runBlocking {
        val ds = FakeSearchDataSource()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "東方Project 博麗霊夢 -AI",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope,
            )

            vm.ensureTabLoaded(0)
            assertEquals(0, ds.metadataCalls)
            assertFalse(vm.uiState.value.metadataLoading)
            assertEquals(null, vm.uiState.value.tagMetadata)
            assertEquals(1, ds.streamCalls.size)

            vm.switchQuery("風景", SearchMode.TAG, activeTab = 0)
            assertEquals(1, ds.metadataCalls)
            assertEquals("scenery", vm.uiState.value.tagMetadata?.englishName)

            vm.switchQuery("風景 青空", SearchMode.TAG, activeTab = 0)
            assertEquals(1, ds.metadataCalls)
            assertEquals(null, vm.uiState.value.tagMetadata)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `popular sort, aiFilter, and minBookmarks use isolated cache keys and forward filters`() = runBlocking {
        val observed = mutableListOf<Triple<SearchSortOrder, SearchAiFilter, Int>>()
        val ds = FakeSearchDataSource().apply {
            streamHandler = { word, _, slot, page, order, _, _, aiFilter, minBookmarks ->
                observed += Triple(order, aiFilter, minBookmarks)
                SearchStreamPage(
                    items = listOf(sampleWork("$word-${order.name}-${aiFilter.name}-$minBookmarks-$page", SearchCategory.ILLUST)),
                    hasMore = false,
                    nextPage = page + 1,
                )
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "風景",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                coroutineScopeOverride = scope,
            )
            vm.ensureTabLoaded(0)
            assertEquals(
                listOf("風景-NEWEST-ALL-0-1"),
                vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id },
            )

            vm.updateFilters(
                sortOrder = SearchSortOrder.POPULAR,
                aiFilter = SearchAiFilter.HIDE_AI,
                minBookmarks = 1000,
                activeTab = 0,
            )
            assertEquals(SearchSortOrder.POPULAR, vm.uiState.value.sortOrder)
            assertEquals(SearchAiFilter.HIDE_AI, vm.uiState.value.aiFilter)
            assertEquals(1000, vm.uiState.value.minBookmarks)
            assertEquals(
                listOf("風景-POPULAR-HIDE_AI-1000-1"),
                vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id },
            )
            assertEquals(
                listOf(
                    Triple(SearchSortOrder.NEWEST, SearchAiFilter.ALL, 0),
                    Triple(SearchSortOrder.POPULAR, SearchAiFilter.HIDE_AI, 1000),
                ),
                observed,
            )

            // Returning to original filter combination restores cached stream without refetch.
            vm.updateFilters(
                sortOrder = SearchSortOrder.NEWEST,
                aiFilter = SearchAiFilter.ALL,
                minBookmarks = 0,
                activeTab = 0,
            )
            assertEquals(2, observed.size)
            assertEquals(
                listOf("風景-NEWEST-ALL-0-1"),
                vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST).items.map { it.id },
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `sparse filtered pages auto-fill beyond single batch until enough visible works arrive`() = runBlocking {
        val ds = FakeSearchDataSource().apply {
            streamHandler = { _, _, _, page, _, _, _, _, _ ->
                // Each upstream page had 30 raw items, but only 4 survived filtering -> auto-fill accumulates >= 12.
                val start = (page - 1) * 4
                SearchStreamPage(
                    items = List(4) { idx -> sampleWork("item-${start + idx}", SearchCategory.ILLUST) },
                    hasMore = page < 10,
                    nextPage = page + 1,
                    rawCount = 30,
                )
            }
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val vm = SearchResultsViewModel(
                initialQuery = "風景",
                initialMode = SearchMode.TAG,
                dataSource = ds,
                cache = SearchResultsCache(),
                initialSortOrder = SearchSortOrder.NEWEST,
                initialRatingFilter = SearchRatingFilter.ALL,
                initialDateRange = SearchDateRange.ALL,
                initialWorkFilter = ContentFilter(),
                initialMinBookmarks = 1000,
                coroutineScopeOverride = scope,
            )
            vm.ensureTabLoaded(0)
            val stream = vm.uiState.value.streams.getValue(SearchStreamSlot.ILLUST)
            assertEquals(listOf(1, 2, 3), ds.streamCalls.map { it.second })
            assertEquals(12, stream.items.size)
            assertFalse(stream.endReached)
        } finally {
            scope.cancel()
        }
    }

    private fun sampleWork(
        id: String,
        category: SearchCategory,
        xRestrict: Int = 0,
    ) = SearchItem(
        id = id,
        category = category,
        title = "Title $id",
        thumbUrl = "https://i.pximg.net/$id.jpg",
        fullUrl = "https://i.pximg.net/$id.jpg",
        userId = "1",
        userName = "Author",
        xRestrict = xRestrict,
        width = 800,
        height = 1000,
        pageCount = 1,
        textCount = 0,
        tags = listOf("風景"),
        seriesTitle = null,
    )
}
