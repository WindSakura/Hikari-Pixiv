package moe.huiguang.pixiv.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import moe.huiguang.pixiv.data.model.FollowingRestrict
import moe.huiguang.pixiv.data.model.HomeFeed
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.RankingMode
import moe.huiguang.pixiv.data.model.RecommendFilterConfig
import moe.huiguang.pixiv.data.model.RecommendQualityEngine
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.HomeFeedCache
import moe.huiguang.pixiv.design.components.formatThrowableMarker

sealed interface HomeUiState {
    data object Loading : HomeUiState
    data class Content(val feed: HomeFeed) : HomeUiState
    data class Error(val message: String) : HomeUiState
}

/**
 * Identifies one strictly single-category stream inside Home:
 *  - [Recommend]: category-specific recommendations (插画 / 漫画 / 小说)
 *  - [Ranking]: category-specific ranking with detailed PixEz-style modes
 *  - [Following]: category-specific dynamics ("动态") with all/public/private filter
 *  - [Bookmarks]: category-specific user bookmarks ("收藏") with public/private filter
 */
sealed interface HomeBucketKey {
    val category: SearchCategory

    data class Recommend(override val category: SearchCategory) : HomeBucketKey
    data class Ranking(override val category: SearchCategory, val mode: RankingMode) : HomeBucketKey
    data class Following(override val category: SearchCategory, val restrict: FollowingRestrict) : HomeBucketKey
    data class Bookmarks(override val category: SearchCategory, val privateOnly: Boolean) : HomeBucketKey
}

/**
 * Pure resolver returning the strictly single-category items for [bucket] from
 * the base [feed] snapshot plus any on-demand [buckets] overrides.
 */
internal fun resolveHomeBucketItems(
    bucket: HomeBucketKey,
    feed: HomeFeed,
    buckets: Map<HomeBucketKey, List<SearchItem>>,
): List<SearchItem> {
    buckets[bucket]?.let { return it }
    val base = when (bucket) {
        is HomeBucketKey.Recommend -> when (bucket.category) {
            SearchCategory.ILLUST -> feed.recommended.filter { it.category == SearchCategory.ILLUST }
            SearchCategory.MANGA -> feed.mangaRecommended.ifEmpty {
                feed.recommended.filter { it.category == SearchCategory.MANGA }
            }
            SearchCategory.NOVEL -> feed.novelRecommended
        }

        is HomeBucketKey.Ranking -> if (bucket.mode == RankingMode.DAILY) {
            when (bucket.category) {
                SearchCategory.ILLUST -> feed.ranking.filter { it.category == SearchCategory.ILLUST }
                SearchCategory.MANGA -> feed.mangaRanking
                SearchCategory.NOVEL -> feed.novelRanking
            }
        } else {
            emptyList()
        }

        is HomeBucketKey.Following -> if (bucket.restrict == FollowingRestrict.ALL) {
            when (bucket.category) {
                SearchCategory.ILLUST -> feed.following.filter { it.category == SearchCategory.ILLUST }
                SearchCategory.MANGA -> feed.following.filter { it.category == SearchCategory.MANGA }
                SearchCategory.NOVEL -> feed.novelFollowing
            }
        } else {
            emptyList()
        }

        is HomeBucketKey.Bookmarks -> emptyList()
    }
    return base.filter { it.category == bucket.category }
}

/**
 * Holds the home feed for the Activity lifetime, mirrors it to disk via
 * [HomeFeedCache], and manages independent single-category streams for
 * 推荐 / 排行 / 动态 / 收藏 across 插画 / 漫画 / 小说.
 */
class HomeViewModel(
    private val api: PixivApi,
    private val cache: HomeFeedCache,
    initialOwner: String?,
    initialRecommendFilter: RecommendFilterConfig = RecommendFilterConfig(),
) : ViewModel() {

    private val _state = MutableStateFlow<HomeUiState>(
        cache.load(initialOwner)
            ?.let { HomeUiState.Content(curateFeed(it.deduplicated(), initialRecommendFilter)) }
            ?: HomeUiState.Loading,
    )
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    /** Loaded or paginated stream overrides keyed by [HomeBucketKey]. */
    private val _buckets = MutableStateFlow<Map<HomeBucketKey, List<SearchItem>>>(emptyMap())
    val buckets: StateFlow<Map<HomeBucketKey, List<SearchItem>>> = _buckets.asStateFlow()

    /** Initial-load errors for on-demand buckets (ranking tabs, filtered dynamics, bookmarks). */
    private val _bucketErrors = MutableStateFlow<Map<HomeBucketKey, String>>(emptyMap())
    val bucketErrors: StateFlow<Map<HomeBucketKey, String>> = _bucketErrors.asStateFlow()

    private val _loadingMore = MutableStateFlow<Set<HomeBucketKey>>(emptySet())
    val loadingMore: StateFlow<Set<HomeBucketKey>> = _loadingMore.asStateFlow()

    private val _loadMoreErrors = MutableStateFlow<Set<HomeBucketKey>>(emptySet())
    val loadMoreErrors: StateFlow<Set<HomeBucketKey>> = _loadMoreErrors.asStateFlow()

    private val _loadMoreErrorMessages = MutableStateFlow<Map<HomeBucketKey, String>>(emptyMap())
    val loadMoreErrorMessages: StateFlow<Map<HomeBucketKey, String>> = _loadMoreErrorMessages.asStateFlow()

    private val _endReached = MutableStateFlow<Set<HomeBucketKey>>(emptySet())
    val endReached: StateFlow<Set<HomeBucketKey>> = _endReached.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _pendingRefreshFeed = MutableStateFlow<HomeFeed?>(null)
    val pendingRefreshFeed: StateFlow<HomeFeed?> = _pendingRefreshFeed.asStateFlow()

    private val pageByBucket = HashMap<HomeBucketKey, Int>()
    private val bookmarkOffsetByBucket = HashMap<HomeBucketKey.Bookmarks, Int>()
    private val dryBatches = HashMap<HomeBucketKey, Int>()
    private var discoveryFallbackCursor = 0

    private var loadedKey: String? = null
    private var owner: String? = initialOwner
    private var recommendFilter: RecommendFilterConfig = initialRecommendFilter
    private var inFlight = false
    private var loadJob: Job? = null
    private var pixivisionJob: Job? = null
    private var pixivisionFetched = false
    private val bucketJobs = HashMap<HomeBucketKey, Job>()
    /** Tracks whether the user has scrolled down the Recommend waterfall, so background refresh waits safely. */
    private var recommendScrolledAway = false
    /** A cached feed paints instantly, then refreshes once per process. */
    private var refreshPending = _state.value is HomeUiState.Content

    fun updateRecommendFilter(config: RecommendFilterConfig) {
        if (config == recommendFilter) return
        val relaxed = config.level.ordinal < recommendFilter.level.ordinal ||
            (!config.hideBookmarked && recommendFilter.hideBookmarked)
        recommendFilter = config
        (_state.value as? HomeUiState.Content)?.feed?.let { current ->
            val filtered = current.copy(
                recommended = current.recommended.filter { RecommendQualityEngine.isEligible(it, config) },
                mangaRecommended = current.mangaRecommended.filter { RecommendQualityEngine.isEligible(it, config) },
                novelRecommended = current.novelRecommended.filter { RecommendQualityEngine.isEligible(it, config) },
            )
            if (filtered != current) {
                _state.value = HomeUiState.Content(filtered)
            }
        }
        val currentBuckets = _buckets.value
        if (currentBuckets.isNotEmpty()) {
            var bucketsChanged = false
            val updatedBuckets = HashMap(currentBuckets)
            currentBuckets.forEach { (key, list) ->
                if (key is HomeBucketKey.Recommend) {
                    val filtered = list.filter { RecommendQualityEngine.isEligible(it, config) }
                    if (filtered.size != list.size) {
                        updatedBuckets[key] = filtered
                        bucketsChanged = true
                    }
                }
            }
            if (bucketsChanged) _buckets.value = updatedBuckets
        }
        _pendingRefreshFeed.value?.let { pending ->
            _pendingRefreshFeed.value = curateFeed(pending, config)
        }
        if (relaxed && !recommendScrolledAway && !inFlight) {
            load(manual = false)
        }
    }

    fun setRecommendScrolledAway(away: Boolean) {
        recommendScrolledAway = away
        if (!away && _pendingRefreshFeed.value != null) {
            applyPendingRefresh()
        }
    }

    fun applyPendingRefresh() {
        val pending = _pendingRefreshFeed.value ?: return
        _pendingRefreshFeed.value = null
        resetPaginationState()
        _state.value = HomeUiState.Content(pending)
    }

    /** Loads once per account; resets account-scoped state immediately when [sessionId] changes. */
    fun ensureLoaded(sessionId: String?) {
        val key = sessionId ?: GUEST
        val accountChanged = loadedKey != null && loadedKey != key
        owner = sessionId
        if (accountChanged) {
            loadJob?.cancel()
            loadJob = null
            inFlight = false
            pixivisionJob?.cancel()
            pixivisionJob = null
            pixivisionFetched = false
            _pendingRefreshFeed.value = null
            resetPaginationState()
            val cached = cache.load(sessionId)?.let { curateFeed(it.deduplicated(), recommendFilter) }
            _state.value = cached?.let { HomeUiState.Content(it) } ?: HomeUiState.Loading
            load()
            return
        }
        if (loadedKey == key && _state.value is HomeUiState.Content) {
            if (refreshPending) {
                refreshPending = false
                load()
            }
            return
        }
        if (inFlight) return
        load()
    }

    /** Refreshes the full feed or, for non-recommend buckets, reloads that specific stream. */
    fun refresh(sessionId: String?, activeBucket: HomeBucketKey? = null) {
        owner = sessionId
        if (activeBucket != null && activeBucket !is HomeBucketKey.Recommend && _state.value is HomeUiState.Content) {
            refreshSingleBucket(activeBucket, sessionId)
            return
        }
        refreshPending = false
        pixivisionFetched = false
        pixivisionJob?.cancel()
        pixivisionJob = null
        _pendingRefreshFeed.value = null
        loadJob?.cancel()
        resetPaginationState()
        load(manual = true)
    }

    private fun refreshSingleBucket(bucket: HomeBucketKey, sessionId: String?) {
        if (bucket is HomeBucketKey.Bookmarks && sessionId.isNullOrBlank()) return
        if (bucket is HomeBucketKey.Following && sessionId.isNullOrBlank()) return
        bucketJobs[bucket]?.cancel()
        pageByBucket.remove(bucket)
        dryBatches.remove(bucket)
        if (bucket is HomeBucketKey.Bookmarks) bookmarkOffsetByBucket.remove(bucket)
        _bucketErrors.value = _bucketErrors.value - bucket
        _loadMoreErrors.value = _loadMoreErrors.value - bucket
        _loadMoreErrorMessages.value = _loadMoreErrorMessages.value - bucket
        _endReached.value = _endReached.value - bucket
        _refreshing.value = true
        _loadingMore.value = _loadingMore.value + bucket
        bucketJobs[bucket] = viewModelScope.launch {
            runCatching { fetchFirstPage(bucket, sessionId) }
                .onSuccess { fetched ->
                    val unique = fetched.filter { it.category == bucket.category }
                        .distinctBy { it.category to it.id }
                    _buckets.value = _buckets.value + (bucket to unique)
                    pageByBucket[bucket] = 1
                    if (bucket is HomeBucketKey.Bookmarks) {
                        bookmarkOffsetByBucket[bucket] = BOOKMARK_PAGE_LIMIT
                    }
                    if (unique.isEmpty()) _endReached.value = _endReached.value + bucket
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _bucketErrors.value = _bucketErrors.value + (bucket to formatThrowableMarker(err))
                }
            _loadingMore.value = _loadingMore.value - bucket
            _refreshing.value = false
        }
    }

    /** Lazily fetches Pixivision features for illustration/manga discovery banners. */
    fun ensurePixivisionLoaded() {
        if (pixivisionFetched || pixivisionJob?.isActive == true) return
        val current = (_state.value as? HomeUiState.Content)?.feed ?: return
        if (current.pixivision.isNotEmpty()) {
            pixivisionFetched = true
            return
        }
        pixivisionJob = viewModelScope.launch {
            val features = runCatching { api.pixivisionList().distinctBy { it.id } }.getOrDefault(emptyList())
            if (features.isNotEmpty()) {
                pixivisionFetched = true
                val latest = (_state.value as? HomeUiState.Content)?.feed ?: current
                val updated = latest.copy(pixivision = features)
                withContext(Dispatchers.IO) {
                    cache.save(owner, updated)
                }
                _state.value = HomeUiState.Content(updated)
                _pendingRefreshFeed.value?.let { pending ->
                    if (pending.pixivision.isEmpty()) {
                        _pendingRefreshFeed.value = pending.copy(pixivision = features)
                    }
                }
            }
        }
    }

    /** Ensures page 1 of [bucket] is loaded when it isn't already seeded from [HomeFeed]. */
    fun ensureBucketLoaded(
        bucket: HomeBucketKey,
        sessionId: String?,
        forceRetry: Boolean = false,
    ) {
        val current = (_state.value as? HomeUiState.Content)?.feed ?: return
        if (bucket is HomeBucketKey.Bookmarks && sessionId.isNullOrBlank()) return
        if (bucket is HomeBucketKey.Following && sessionId.isNullOrBlank()) return

        val seeded = resolveHomeBucketItems(bucket, current, _buckets.value)
        if (!forceRetry && (seeded.isNotEmpty() || bucket in _buckets.value)) return
        if (bucket in _loadingMore.value) return
        if (!forceRetry && (bucket in _endReached.value || bucket in _bucketErrors.value)) return

        _bucketErrors.value = _bucketErrors.value - bucket
        if (forceRetry) _endReached.value = _endReached.value - bucket
        _loadingMore.value = _loadingMore.value + bucket
        bucketJobs[bucket] = viewModelScope.launch {
            runCatching { fetchFirstPage(bucket, sessionId) }
                .onSuccess { fetched ->
                    val unique = fetched.filter { it.category == bucket.category }
                        .distinctBy { it.category to it.id }
                    _buckets.value = _buckets.value + (bucket to unique)
                    pageByBucket[bucket] = 1
                    if (bucket is HomeBucketKey.Bookmarks) {
                        bookmarkOffsetByBucket[bucket] = BOOKMARK_PAGE_LIMIT
                    }
                    if (unique.isEmpty()) _endReached.value = _endReached.value + bucket
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _bucketErrors.value = _bucketErrors.value + (bucket to formatThrowableMarker(err))
                }
            _loadingMore.value = _loadingMore.value - bucket
        }
    }

    /** Immediately removes an unbookmarked item from cached Home bookmark buckets. */
    fun removeBookmarkedWork(category: SearchCategory, workId: String) {
        val current = _buckets.value
        var changed = false
        val next = HashMap(current)
        for (privateOnly in listOf(false, true)) {
            val key = HomeBucketKey.Bookmarks(category, privateOnly)
            val list = current[key] ?: continue
            val filtered = list.filterNot { it.id == workId }
            if (filtered.size != list.size) {
                next[key] = filtered
                changed = true
            }
        }
        if (changed) _buckets.value = next
    }

    /** Prepends newly added bookmarks onto the cached head without resetting pagination. */
    fun mergeNewHeadBookmarks(category: SearchCategory, sessionId: String?) {
        if (sessionId.isNullOrBlank()) return
        val key = HomeBucketKey.Bookmarks(category, privateOnly = false)
        val existing = _buckets.value[key] ?: return
        viewModelScope.launch {
            runCatching {
                api.bookmarksByCategory(
                    userId = sessionId,
                    category = category,
                    limit = BOOKMARK_PAGE_LIMIT,
                    offset = 0,
                    privateOnly = false,
                )
            }.onSuccess { fresh ->
                val latest = _buckets.value[key] ?: existing
                val known = latest.mapTo(HashSet()) { it.category to it.id }
                val prepended = fresh.filter { it.category == category && known.add(it.category to it.id) }
                if (prepended.isNotEmpty()) {
                    _buckets.value = _buckets.value + (key to (prepended + latest))
                    val curOffset = bookmarkOffsetByBucket[key] ?: BOOKMARK_PAGE_LIMIT
                    bookmarkOffsetByBucket[key] = curOffset + prepended.size
                }
            }
        }
    }

    /** Appends the next page for [bucket] when the staggered grid approaches bottom. */
    fun loadMore(bucket: HomeBucketKey, sessionId: String?, retryFromError: Boolean = false) {
        val current = (_state.value as? HomeUiState.Content)?.feed ?: return
        if (bucket is HomeBucketKey.Bookmarks && sessionId.isNullOrBlank()) return
        if (bucket is HomeBucketKey.Following && sessionId.isNullOrBlank()) return
        if (bucket in _loadingMore.value || bucket in _endReached.value) return
        if (!retryFromError && bucket in _loadMoreErrors.value) return

        val currentItems = resolveHomeBucketItems(bucket, current, _buckets.value)
        if (currentItems.isEmpty() && bucket !in _buckets.value) {
            ensureBucketLoaded(bucket, sessionId, forceRetry = retryFromError)
            return
        }

        _loadMoreErrors.value = _loadMoreErrors.value - bucket
        _loadMoreErrorMessages.value = _loadMoreErrorMessages.value - bucket
        val nextPage = (pageByBucket[bucket] ?: 1) + 1
        _loadingMore.value = _loadingMore.value + bucket

        bucketJobs[bucket] = viewModelScope.launch {
            val activeFilter = recommendFilter
            val result = runCatching { fetchNextPage(bucket, nextPage, current, sessionId) }
            result.onSuccess { fetched ->
                val latestFeed = (_state.value as? HomeUiState.Content)?.feed ?: current
                val existing = resolveHomeBucketItems(bucket, latestFeed, _buckets.value)
                var pageAdvance = 1
                val deduped = filterFresh(existing, fetched.filter { it.category == bucket.category })
                var fresh = if (bucket is HomeBucketKey.Recommend) {
                    RecommendQualityEngine.curateBatch(deduped, activeFilter)
                } else {
                    deduped
                }
                if (bucket is HomeBucketKey.Recommend && bucket.category != SearchCategory.NOVEL &&
                    fresh.size < MIN_RECOMMENDED_ARTWORK_BATCH
                ) {
                    if (fetched.isNotEmpty()) {
                        pageAdvance = 2
                        val extraRaw = runCatching {
                            fetchNextPage(bucket, nextPage + 1, latestFeed, sessionId)
                        }.getOrDefault(emptyList())
                        val curatedExtra = RecommendQualityEngine.curateBatch(
                            filterFresh(existing + fresh, extraRaw.filter { it.category == bucket.category }),
                            activeFilter,
                        )
                        if (curatedExtra.isNotEmpty()) {
                            fresh = fresh + curatedExtra
                        }
                    }
                    if (fresh.size < MIN_RECOMMENDED_ARTWORK_BATCH) {
                        val supplement = runCatching { fetchDiscoverySupplement(latestFeed, bucket.category) }
                            .getOrDefault(emptyList())
                        val curatedSup = RecommendQualityEngine.curateBatch(
                            filterFresh(existing + fresh, supplement.filter { it.category == bucket.category }),
                            activeFilter,
                        )
                        if (curatedSup.isNotEmpty()) {
                            fresh = fresh + curatedSup
                        }
                    }
                }
                if (fresh.isNotEmpty()) {
                    dryBatches[bucket] = 0
                    pageByBucket[bucket] = (nextPage - 1) + pageAdvance
                    if (bucket is HomeBucketKey.Bookmarks) {
                        val curOffset = bookmarkOffsetByBucket[bucket] ?: BOOKMARK_PAGE_LIMIT
                        bookmarkOffsetByBucket[bucket] = curOffset + BOOKMARK_PAGE_LIMIT
                    }
                    _buckets.value = _buckets.value + (bucket to (existing + fresh))
                } else {
                    val misses = (dryBatches[bucket] ?: 0) + 1
                    dryBatches[bucket] = misses
                    if (fetched.isEmpty() || misses >= 3 || bucket is HomeBucketKey.Bookmarks || bucket is HomeBucketKey.Following) {
                        _endReached.value = _endReached.value + bucket
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _loadMoreErrors.value = _loadMoreErrors.value + bucket
                _loadMoreErrorMessages.value = _loadMoreErrorMessages.value + (bucket to formatThrowableMarker(err))
            }
            _loadingMore.value = _loadingMore.value - bucket
        }
    }

    private suspend fun fetchFirstPage(bucket: HomeBucketKey, sessionId: String?): List<SearchItem> = when (bucket) {
        is HomeBucketKey.Recommend -> api.recommendedPage(bucket.category, page = 1)
        is HomeBucketKey.Ranking -> api.rankingPage(page = 1, category = bucket.category, mode = bucket.mode)
        is HomeBucketKey.Following -> api.followingPage(bucket.category, bucket.restrict, page = 1)
        is HomeBucketKey.Bookmarks -> {
            val uid = sessionId ?: return emptyList()
            api.bookmarksByCategory(
                userId = uid,
                category = bucket.category,
                limit = BOOKMARK_PAGE_LIMIT,
                offset = 0,
                privateOnly = bucket.privateOnly,
            )
        }
    }

    private suspend fun fetchNextPage(
        bucket: HomeBucketKey,
        nextPage: Int,
        feed: HomeFeed,
        sessionId: String?,
    ): List<SearchItem> = when (bucket) {
        is HomeBucketKey.Recommend -> {
            val raw = api.recommendedPage(bucket.category, page = nextPage)
            if (raw.isNotEmpty() || bucket.category != SearchCategory.MANGA) {
                raw
            } else {
                val tag = feed.tags.getOrNull(nextPage % feed.tags.size.coerceAtLeast(1)) ?: "漫画"
                api.search(tag, SearchMode.TAG, page = nextPage, limit = 30)
                    .filter { it.category == SearchCategory.MANGA }
            }
        }
        is HomeBucketKey.Ranking -> api.rankingPage(page = nextPage, category = bucket.category, mode = bucket.mode)
        is HomeBucketKey.Following -> api.followingPage(bucket.category, bucket.restrict, page = nextPage)
        is HomeBucketKey.Bookmarks -> {
            val uid = sessionId ?: return emptyList()
            val offset = bookmarkOffsetByBucket[bucket] ?: BOOKMARK_PAGE_LIMIT
            api.bookmarksByCategory(
                userId = uid,
                category = bucket.category,
                limit = BOOKMARK_PAGE_LIMIT,
                offset = offset,
                privateOnly = bucket.privateOnly,
            )
        }
    }

    private suspend fun fetchDiscoverySupplement(feed: HomeFeed, category: SearchCategory): List<SearchItem> {
        val cursor = discoveryFallbackCursor++
        val batch = if (category == SearchCategory.ILLUST && cursor % 4 == 3) {
            val milestoneTag = CURATED_MILESTONE_TAGS[(cursor / 4) % CURATED_MILESTONE_TAGS.size]
            val page = (cursor / (4 * CURATED_MILESTONE_TAGS.size)) + 1
            api.search(milestoneTag, SearchMode.TAG, page = page, limit = 30)
        } else {
            val modes = listOf(RankingMode.WEEKLY, RankingMode.MONTHLY, RankingMode.DAILY, RankingMode.ROOKIE)
            val mode = modes[cursor % modes.size]
            val page = (cursor / modes.size) + 1
            api.rankingPage(page = page, category = category, mode = mode)
        }
        return batch.filter { it.category == category }
    }

    private fun resetPaginationState() {
        bucketJobs.values.forEach { it.cancel() }
        bucketJobs.clear()
        pageByBucket.clear()
        bookmarkOffsetByBucket.clear()
        dryBatches.clear()
        discoveryFallbackCursor = 0
        _loadingMore.value = emptySet()
        _buckets.value = emptyMap()
        _bucketErrors.value = emptyMap()
        _loadMoreErrors.value = emptySet()
        _loadMoreErrorMessages.value = emptyMap()
        _endReached.value = emptySet()
    }

    private fun load(manual: Boolean = false) {
        loadedKey = owner ?: GUEST
        refreshPending = false
        inFlight = true
        if (manual) _refreshing.value = true
        val key = loadedKey
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            if (_state.value !is HomeUiState.Content) _state.value = HomeUiState.Loading
            val activeFilter = recommendFilter
            val result = runCatching {
                curateFeed((api.homeFeed(includePixivision = true) ?: api.fallbackFeed()).deduplicated(), activeFilter)
            }
            result.onSuccess { rawFeed ->
                val existingPixivision = (_state.value as? HomeUiState.Content)?.feed?.pixivision.orEmpty()
                    .ifEmpty { _pendingRefreshFeed.value?.pixivision.orEmpty() }
                val feed = preservePixivisionIfEmpty(rawFeed, existingPixivision)
                pixivisionFetched = feed.pixivision.isNotEmpty()
                withContext(Dispatchers.IO) {
                    cache.save(owner, feed)
                }
                if (!manual && _state.value is HomeUiState.Content && recommendScrolledAway) {
                    _pendingRefreshFeed.value = feed
                } else {
                    _pendingRefreshFeed.value = null
                    resetPaginationState()
                    _state.value = HomeUiState.Content(feed)
                }
                if (feed.pixivision.isEmpty()) {
                    ensurePixivisionLoaded()
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                if (_state.value !is HomeUiState.Content) {
                    _state.value = HomeUiState.Error(formatThrowableMarker(error))
                }
            }
            inFlight = false
            _refreshing.value = false
            if (key == loadedKey) loadedKey = key
        }
    }

    private companion object {
        const val GUEST = "guest"
        const val BOOKMARK_PAGE_LIMIT = 30
        const val MIN_RECOMMENDED_ARTWORK_BATCH = 6
        val CURATED_MILESTONE_TAGS = listOf("1000users入り", "500users入り", "5000users入り")

        fun curateFeed(feed: HomeFeed, config: RecommendFilterConfig): HomeFeed {
            var recommended = RecommendQualityEngine.curateBatch(feed.recommended, config)
            if (feed.recommended.isNotEmpty() && recommended.size < 8 && feed.ranking.isNotEmpty()) {
                val extra = filterFresh(recommended, feed.ranking)
                    .filter { RecommendQualityEngine.isEligible(it, config) }
                if (extra.isNotEmpty()) {
                    recommended = recommended + extra.take(12 - recommended.size)
                }
            }
            var mangaRecommended = RecommendQualityEngine.curateBatch(feed.mangaRecommended, config)
            if (feed.mangaRecommended.isNotEmpty() && mangaRecommended.size < 8 && feed.mangaRanking.isNotEmpty()) {
                val extra = filterFresh(mangaRecommended, feed.mangaRanking)
                    .filter { RecommendQualityEngine.isEligible(it, config) }
                if (extra.isNotEmpty()) {
                    mangaRecommended = mangaRecommended + extra.take(12 - mangaRecommended.size)
                }
            }
            val novels = RecommendQualityEngine.curateBatch(feed.novelRecommended, config)
            return feed.copy(
                recommended = recommended,
                mangaRecommended = mangaRecommended,
                novelRecommended = novels,
            )
        }

        fun filterFresh(existing: List<SearchItem>, fetched: List<SearchItem>): List<SearchItem> {
            val known = existing.mapTo(HashSet()) { it.category to it.id }
            return fetched.filter { known.add(it.category to it.id) }
        }

        fun HomeFeed.deduplicated(): HomeFeed = copy(
            recommended = recommended.distinctBy { it.category to it.id },
            mangaRecommended = mangaRecommended.distinctBy { it.category to it.id },
            ranking = ranking.distinctBy { it.category to it.id },
            mangaRanking = mangaRanking.distinctBy { it.category to it.id },
            following = following.distinctBy { it.category to it.id },
            novelRecommended = novelRecommended.distinctBy { it.category to it.id },
            novelRanking = novelRanking.distinctBy { it.category to it.id },
            novelFollowing = novelFollowing.distinctBy { it.category to it.id },
            pixivision = pixivision.distinctBy { it.id },
        )
    }
}

/** Keeps existing Pixivision editorial cards if a background refresh returns empty features. */
internal fun preservePixivisionIfEmpty(
    rawFeed: HomeFeed,
    fallbackPixivision: List<PixivisionSummary>,
): HomeFeed = if (rawFeed.pixivision.isEmpty() && fallbackPixivision.isNotEmpty()) {
    rawFeed.copy(pixivision = fallbackPixivision)
} else {
    rawFeed
}
