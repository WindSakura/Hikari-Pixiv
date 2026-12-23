/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.bookmarks

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiColor
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.design.components.touchSelection
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.data.model.BookmarkItem
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.FavoriteStore
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.ArtworkCard
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.FloatingSegmentedControl
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.SwipeRevealActionRow
import moe.huiguang.pixiv.design.components.SwipeRevealState
import moe.huiguang.pixiv.design.components.TabActionBar
import moe.huiguang.pixiv.design.components.WaterfallSkeleton
import moe.huiguang.pixiv.design.components.WorkRow
import moe.huiguang.pixiv.design.components.WorkRowBody
import moe.huiguang.pixiv.design.components.WorkRowListSkeleton
import moe.huiguang.pixiv.design.components.dismissSwipeOnOutsideTap
import moe.huiguang.pixiv.design.components.formatThrowableMarker
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.design.components.resolveCardLiked
import moe.huiguang.pixiv.design.components.toFavoriteEntry
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.design.rememberAdaptiveGridColumns
import moe.huiguang.pixiv.design.rememberIsLandscapeSplit
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop
import moe.huiguang.pixiv.ui.common.smoothScrollStaggeredGridToTop
import moe.huiguang.pixiv.ui.common.workMeta

private val PurplePrivateDay = Color(0xFF8E44EC)
private val PurplePrivateNight = Color(0xFF9E66FF)

private val BOOKMARK_CATEGORIES = listOf(
    SearchCategory.ILLUST,
    SearchCategory.MANGA,
    SearchCategory.NOVEL,
)

private const val MENU_VISIBILITY_PUBLIC = 10
private const val MENU_VISIBILITY_PRIVATE = 11
private const val MENU_LAYOUT_LIST = 20
private const val MENU_LAYOUT_WATERFALL = 21

private data class BookmarkBucketKey(
    val privateOnly: Boolean,
    val category: SearchCategory,
)

private data class BookmarkFeedState(
    val items: List<BookmarkItem>? = null,
    val error: String? = null,
    val offset: Int = 0,
    val ended: Boolean = false,
    val loadingMore: Boolean = false,
    val syncedAddRevision: Long = 0L,
)

/**
 * Bookmarks: displays Pixiv cloud bookmarks separated into three dedicated category pages
 * (Illustrations / Manga / Novels) via a floating bottom [TabActionBar] (or top
 * [FloatingSegmentedControl] in landscape split). Public/private visibility and list/waterfall
 * layout switches live together in the top-right overflow menu.
 */
@Composable
fun BookmarksScreen(
    api: PixivApi,
    settings: SettingsStore,
    favorites: FavoriteStore,
    onBack: () -> Unit,
    onOpen: (String, String) -> Unit,
    targetUserId: String? = null,
    bookmarksCache: BookmarksCache? = null,
    engagement: EngagementRepository? = null,
    onLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val staticBackdrop = rememberCouiBackdrop()
    val state by settings.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val isOtherUser = targetUserId != null
    var privateOnly by rememberSaveable(targetUserId) { mutableStateOf(false) }
    val effectivePrivateOnly = !isOtherUser && privateOnly

    var savedCategoryIndex by rememberSaveable(targetUserId) { mutableIntStateOf(0) }
    val categoryPager = rememberPagerState(
        initialPage = savedCategoryIndex.coerceIn(0, BOOKMARK_CATEGORIES.lastIndex),
        pageCount = { BOOKMARK_CATEGORIES.size },
    )
    val activeCategoryIndex by remember { derivedStateOf { categoryPager.currentPage } }
    val activeCategory = BOOKMARK_CATEGORIES[activeCategoryIndex.coerceIn(0, BOOKMARK_CATEGORIES.lastIndex)]
    LaunchedEffect(categoryPager) {
        snapshotFlow { categoryPager.settledPage }
            .distinctUntilChanged()
            .collect { savedCategoryIndex = it }
    }

    val session = state.session
    val sessionUid = session?.userId.orEmpty()
    val effectiveUid = targetUserId ?: session?.userId
    val addRevision by engagement?.bookmarkAddRevision?.collectAsState() ?: remember { mutableStateOf(0L) }
    val bookmarkedIllusts by engagement?.bookmarkedIllusts?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val bookmarkedNovels by engagement?.bookmarkedNovels?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }

    fun cachedOrEmpty(priv: Boolean, cat: SearchCategory): BookmarkFeedState {
        val uid = effectiveUid ?: return BookmarkFeedState()
        if (session == null) return BookmarkFeedState()
        val cached = bookmarksCache?.get(sessionUid, uid, priv, cat) ?: return BookmarkFeedState()
        return BookmarkFeedState(
            items = cached.items,
            offset = cached.offset,
            ended = cached.ended,
            syncedAddRevision = cached.syncedAddRevision,
        )
    }

    var isWaterfall by rememberSaveable { mutableStateOf(state.bookmarksWaterfall) }
    var menuExpanded by remember { mutableStateOf(false) }
    val feeds = remember(effectiveUid, sessionUid) {
        mutableStateMapOf<BookmarkBucketKey, BookmarkFeedState>().apply {
            for (priv in listOf(false, true)) {
                for (cat in BOOKMARK_CATEGORIES) {
                    put(BookmarkBucketKey(priv, cat), cachedOrEmpty(priv, cat))
                }
            }
        }
    }

    fun feedOf(priv: Boolean, cat: SearchCategory): BookmarkFeedState =
        feeds[BookmarkBucketKey(priv, cat)] ?: BookmarkFeedState()

    var resumeTick by remember { mutableIntStateOf(0) }
    val swipeController = remember { SwipeRevealState() }
    // 6 independent scroll slots: [0..2] public (illust/manga/novel), [3..5] private.
    val listStates = List(6) { slot ->
        rememberSaveable(targetUserId, slot, saver = LazyListState.Saver) { LazyListState() }
    }
    val gridStates = List(6) { slot ->
        rememberSaveable(targetUserId, slot, saver = LazyStaggeredGridState.Saver) { LazyStaggeredGridState() }
    }
    fun scrollSlot(priv: Boolean, categoryIndex: Int): Int =
        (if (priv) 3 else 0) + categoryIndex.coerceIn(0, 2)

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    DisposableEffect(lifecycleOwner) {
        var leftForeground = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> leftForeground = true
                Lifecycle.Event.ON_RESUME -> if (leftForeground) {
                    leftForeground = false
                    resumeTick++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(effectivePrivateOnly, activeCategoryIndex, isWaterfall) {
        swipeController.close()
    }

    fun persistFeed(priv: Boolean, cat: SearchCategory, feed: BookmarkFeedState) {
        val uid = effectiveUid ?: return
        val items = feed.items ?: return
        if (session == null) return
        bookmarksCache?.put(
            sessionUserId = sessionUid,
            targetUserId = uid,
            privateOnly = priv,
            category = cat,
            entry = BookmarksCache.Entry(
                items = items,
                offset = feed.offset,
                ended = feed.ended,
                syncedAddRevision = feed.syncedAddRevision,
            ),
        )
    }

    fun updateFeed(priv: Boolean, cat: SearchCategory, feed: BookmarkFeedState) {
        feeds[BookmarkBucketKey(priv, cat)] = feed
        persistFeed(priv, cat, feed)
    }

    suspend fun fetchInitial(priv: Boolean, cat: SearchCategory, force: Boolean) {
        if (session == null) return
        val uid = effectiveUid ?: return
        val key = BookmarkBucketKey(priv, cat)
        val current = feeds[key] ?: BookmarkFeedState()
        if (!force && (current.items != null || current.error != null)) return
        feeds[key] = current.copy(error = null)
        val revisionAtFetch = addRevision
        runCatching {
            api.bookmarksForCategory(
                userId = uid,
                category = cat,
                limit = 48,
                offset = 0,
                privateOnly = priv,
            )
        }
            .onSuccess { firstPage ->
                val unique = firstPage.distinctBy { "${it.kind}-${it.id}" }
                val updated = BookmarkFeedState(
                    items = unique,
                    error = null,
                    offset = 48,
                    ended = unique.isEmpty(),
                    loadingMore = false,
                    syncedAddRevision = revisionAtFetch,
                )
                updateFeed(priv, cat, updated)
            }
            .onFailure { err ->
                if (err is CancellationException) throw err
                val latest = feeds[key] ?: BookmarkFeedState()
                if (latest.items == null) {
                    feeds[key] = latest.copy(error = formatThrowableMarker(err))
                }
            }
    }

    suspend fun mergeNewHeadBookmarks(cat: SearchCategory, targetRevision: Long) {
        if (session == null || isOtherUser) return
        val uid = effectiveUid ?: return
        val key = BookmarkBucketKey(privateOnly = false, category = cat)
        val existing = feeds[key]?.items ?: return
        runCatching {
            api.bookmarksForCategory(
                userId = uid,
                category = cat,
                limit = 48,
                offset = 0,
                privateOnly = false,
            )
        }
            .onSuccess { freshPage ->
                val latest = feeds[key] ?: BookmarkFeedState(items = existing)
                val currentItems = latest.items ?: existing
                val (merged, addedCount) = BookmarksCache.mergeHead(currentItems, freshPage)
                updateFeed(
                    priv = false,
                    cat = cat,
                    feed = latest.copy(
                        items = merged,
                        offset = latest.offset + addedCount,
                        syncedAddRevision = targetRevision,
                    ),
                )
            }
            .onFailure { err ->
                if (err is CancellationException) throw err
            }
    }

    // Keep unbookmarked items visible while inside Bookmarks so mistaken taps can be undone
    // immediately; prune unbookmarked items from cache once leaving the screen.
    val latestCache by rememberUpdatedState(bookmarksCache)
    val latestSessionUid by rememberUpdatedState(sessionUid)
    val latestIsOtherUser by rememberUpdatedState(isOtherUser)
    val latestIllusts by rememberUpdatedState(bookmarkedIllusts)
    val latestNovels by rememberUpdatedState(bookmarkedNovels)
    DisposableEffect(Unit) {
        onDispose {
            if (!latestIsOtherUser) {
                latestCache?.pruneUnbookmarked(latestSessionUid, latestIllusts, latestNovels)
            }
        }
    }

    // Load initial page only when needed; returning with cached pages avoids full reload.
    LaunchedEffect(effectiveUid, session?.userId, effectivePrivateOnly, activeCategory) {
        fetchInitial(priv = effectivePrivateOnly, cat = activeCategory, force = false)
        val pubFeed = feedOf(priv = false, cat = activeCategory)
        if (!isOtherUser && !effectivePrivateOnly && pubFeed.items != null && addRevision > pubFeed.syncedAddRevision) {
            mergeNewHeadBookmarks(activeCategory, addRevision)
        }
    }

    LaunchedEffect(resumeTick, activeCategory) {
        val pubFeed = feedOf(priv = false, cat = activeCategory)
        if (resumeTick > 0 && !isOtherUser && addRevision > pubFeed.syncedAddRevision && pubFeed.items != null) {
            mergeNewHeadBookmarks(activeCategory, addRevision)
        }
    }

    fun loadMore(priv: Boolean, cat: SearchCategory) {
        if (session == null) return
        val uid = effectiveUid ?: return
        val key = BookmarkBucketKey(priv, cat)
        val current = feeds[key] ?: BookmarkFeedState()
        if (current.loadingMore || current.ended) return
        feeds[key] = current.copy(loadingMore = true)
        scope.launch {
            runCatching {
                api.bookmarksForCategory(
                    userId = uid,
                    category = cat,
                    limit = 48,
                    offset = current.offset,
                    privateOnly = priv,
                )
            }
                .onSuccess { nextPage ->
                    val latest = feeds[key] ?: BookmarkFeedState()
                    val existing = latest.items.orEmpty()
                    val known = existing.mapTo(HashSet()) { "${it.kind}-${it.id}" }
                    val fresh = nextPage.filter { known.add("${it.kind}-${it.id}") }
                    val updated = latest.copy(
                        items = existing + fresh,
                        offset = latest.offset + 48,
                        ended = nextPage.isEmpty() || fresh.isEmpty(),
                        loadingMore = false,
                    )
                    updateFeed(priv, cat, updated)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    val latest = feeds[key] ?: BookmarkFeedState()
                    val updated = latest.copy(loadingMore = false, ended = true)
                    updateFeed(priv, cat, updated)
                }
        }
    }

    fun toggleVisibility(item: BookmarkItem, fromPrivate: Boolean, cat: SearchCategory) {
        val uid = session?.userId ?: return
        val makePrivate = !fromPrivate
        val sourceState = feedOf(fromPrivate, cat)
        val sourceList = sourceState.items ?: return
        val sourceIndex = sourceList.indexOfFirst { it.kind == item.kind && it.id == item.id }
        if (sourceIndex < 0) return

        val remainingSource = sourceList.filterNot { it.kind == item.kind && it.id == item.id }
        updateFeed(fromPrivate, cat, sourceState.copy(items = remainingSource))

        val targetState = feedOf(makePrivate, cat)
        val targetItems = targetState.items
        val prependedToTarget = targetItems != null &&
            targetItems.none { it.kind == item.kind && it.id == item.id }
        if (prependedToTarget) {
            val nextTarget = listOf(item) + targetItems.orEmpty()
            updateFeed(makePrivate, cat, targetState.copy(items = nextTarget))
        }

        scope.launch {
            val ok = runCatching {
                api.setBookmarkVisibility(
                    id = item.id,
                    novel = item.kind == HistoryEntry.KIND_NOVEL,
                    bookmarkId = item.bookmarkId,
                    makePrivate = makePrivate,
                    userId = uid,
                )
            }.getOrDefault(false)
            if (ok) {
                engagement?.syncBookmark(
                    id = item.id,
                    novel = item.kind == HistoryEntry.KIND_NOVEL,
                    bookmarkId = item.bookmarkId.ifEmpty { item.id },
                    isPrivate = makePrivate,
                )
                val msgRes = if (makePrivate) {
                    R.string.bookmarks_moved_private
                } else {
                    R.string.bookmarks_moved_public
                }
                Toast.makeText(context, resources.getString(msgRes), Toast.LENGTH_SHORT).show()
            } else {
                val latestSource = feedOf(fromPrivate, cat)
                val currentItems = latestSource.items.orEmpty()
                if (currentItems.none { it.kind == item.kind && it.id == item.id }) {
                    val restored = currentItems.toMutableList().apply {
                        add(sourceIndex.coerceIn(0, size), item)
                    }
                    updateFeed(fromPrivate, cat, latestSource.copy(items = restored))
                }
                if (prependedToTarget) {
                    val latestTarget = feedOf(makePrivate, cat)
                    val revertedTarget = latestTarget.items?.filterNot { it.kind == item.kind && it.id == item.id }
                    updateFeed(makePrivate, cat, latestTarget.copy(items = revertedTarget))
                }
                Toast.makeText(context, resources.getString(R.string.action_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val categoryLabels = listOf(
        stringResource(R.string.filter_illust),
        stringResource(R.string.filter_manga),
        stringResource(R.string.filter_novel),
    )
    val isLandscapeSplit = rememberIsLandscapeSplit()
    val showCategorySwitcher = session != null
    val effectDark = isDarkBackdrop(colors.background)
    val waterfallColumns = rememberAdaptiveGridColumns().coerceAtLeast(1)
    var scrollTopActive by remember(targetUserId) { mutableStateOf(false) }
    var autoScrollingToTop by remember(targetUserId) { mutableStateOf(false) }
    val activeSlot = scrollSlot(effectivePrivateOnly, activeCategoryIndex)
    val activeFirstItem by remember(activeSlot, isWaterfall, listStates, gridStates) {
        derivedStateOf {
            if (isWaterfall) gridStates[activeSlot].firstVisibleItemIndex
            else listStates[activeSlot].firstVisibleItemIndex
        }
    }
    val showThreshold = if (isWaterfall) 4 * waterfallColumns + 1 else 6
    val hideThreshold = if (isWaterfall) 2 * waterfallColumns else 2
    LaunchedEffect(activeSlot, isWaterfall, activeFirstItem, showThreshold, hideThreshold, autoScrollingToTop) {
        if (autoScrollingToTop) {
            scrollTopActive = false
            if (activeFirstItem <= 1) {
                autoScrollingToTop = false
            }
        } else if (!scrollTopActive && activeFirstItem >= showThreshold) {
            scrollTopActive = true
        } else if (scrollTopActive && activeFirstItem <= hideThreshold) {
            scrollTopActive = false
        }
    }

    val density = LocalDensity.current
    fun scrollBookmarksToTop(targetCategoryIndex: Int = activeCategoryIndex) {
        val targetSlot = scrollSlot(effectivePrivateOnly, targetCategoryIndex)
        autoScrollingToTop = true
        scrollTopActive = false
        scope.launch {
            try {
                if (isWaterfall) {
                    smoothScrollStaggeredGridToTop(
                        gridState = gridStates[targetSlot],
                        densityPx = density.density,
                        columns = waterfallColumns,
                        firstGridItemIndex = 1,
                        headerItemKey = "top-anchor",
                    )
                } else {
                    smoothScrollListToTop(
                        listState = listStates[targetSlot],
                        densityPx = density.density,
                    )
                }
            } finally {
                autoScrollingToTop = false
            }
        }
    }

    val toggleCardBookmark: (SearchItem, Boolean) -> Unit = { searchItem, fallbackLiked ->
        if (session == null || engagement == null) {
            onLogin()
        } else {
            engagement.toggleBookmark(
                entry = searchItem.toFavoriteEntry(),
                fallbackBookmarked = fallbackLiked,
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .dismissSwipeOnOutsideTap(swipeController),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(staticBackdrop)
                .background(colors.background),
        )
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(backdrop)
                .background(colors.background),
        ) {
            HorizontalPager(
                state = categoryPager,
                beyondViewportPageCount = 1,
                userScrollEnabled = session != null,
                modifier = Modifier.fillMaxSize(),
            ) { categoryIndex ->
                val cat = BOOKMARK_CATEGORIES[categoryIndex]
                val feed = feedOf(effectivePrivateOnly, cat)
                val slot = scrollSlot(effectivePrivateOnly, categoryIndex)
                val visibleItems = remember(
                    feed.items,
                    state.contentFilter,
                ) {
                    feed.items?.filter { item ->
                        !state.contentFilter.shouldHide(item.xRestrict, item.aiType)
                    }
                }
                BookmarksContent(
                    session = session != null,
                    showVisibilitySwitch = !isOtherUser,
                    isOtherUser = isOtherUser,
                    isPrivate = effectivePrivateOnly,
                    isWaterfall = isWaterfall,
                    contentFilter = state.contentFilter,
                    waterfallQuality = state.waterfallQuality,
                    listQuality = state.listQuality,
                    items = visibleItems,
                    error = feed.error,
                    loadingMore = feed.loadingMore,
                    listState = listStates[slot],
                    gridState = gridStates[slot],
                    topPadding = statusTop + 56.dp + 8.dp,
                    bottomPadding = navBottom + if (!isLandscapeSplit && showCategorySwitcher) 88.dp else 24.dp,
                    staticBackdrop = staticBackdrop,
                    swipeController = swipeController,
                    bookmarkedIllusts = bookmarkedIllusts,
                    bookmarkedNovels = bookmarkedNovels,
                    onOpen = onOpen,
                    onToggleLike = toggleCardBookmark,
                    onToggleVisibility = { item -> toggleVisibility(item, fromPrivate = effectivePrivateOnly, cat = cat) },
                    onLoadMore = { loadMore(effectivePrivateOnly, cat) },
                    onRetry = {
                        scope.launch { fetchInitial(priv = effectivePrivateOnly, cat = cat, force = true) }
                    },
                )
            }
        }

        if (!isLandscapeSplit && showCategorySwitcher) {
            val navItems = listOf(
                CouiNavigationItem(
                    title = stringResource(R.string.filter_illust),
                    icon = CouiIcons.Outlined.Photo,
                    selectedIcon = CouiIcons.Filled.Photo,
                ),
                CouiNavigationItem(
                    title = stringResource(R.string.filter_manga),
                    icon = CouiIcons.Outlined.Album,
                    selectedIcon = CouiIcons.Filled.Album,
                ),
                CouiNavigationItem(
                    title = stringResource(R.string.filter_novel),
                    icon = CouiIcons.Filled.BookOpen,
                    selectedIcon = CouiIcons.Filled.BookOpen,
                ),
            )
            TabActionBar(
                backdrop = backdrop,
                items = navItems,
                selectedIndex = activeCategoryIndex,
                onSelection = { target ->
                    scope.launch { categoryPager.animateScrollToPage(target) }
                },
                onDoubleTap = { target -> scrollBookmarksToTop(target) },
                primaryVisible = state.bottomBarScrollToTop && scrollTopActive && !autoScrollingToTop,
                primaryDescription = stringResource(R.string.action_scroll_to_top),
                onPrimaryClick = { scrollBookmarksToTop(activeCategoryIndex) },
                primaryOnLeft = state.leftHanded,
                dark = effectDark,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        val landscapeSwitcher: (@Composable () -> Unit)? = if (isLandscapeSplit && showCategorySwitcher) {
            {
                FloatingSegmentedControl(
                    labels = categoryLabels,
                    selectedIndex = activeCategoryIndex,
                    onSelected = { target ->
                        scope.launch { categoryPager.animateScrollToPage(target) }
                    },
                    backdrop = backdrop,
                    dark = dark,
                )
            }
        } else {
            null
        }
        SecondaryTopBar(
            title = stringResource(
                if (effectivePrivateOnly) R.string.bookmarks_visibility_private else R.string.bookmarks_title,
            ),
            backdrop = backdrop,
            onBack = onBack,
            afterTitle = if (state.leftHanded && landscapeSwitcher != null) {
                { landscapeSwitcher() }
            } else {
                null
            },
            trailing = {
                if (!state.leftHanded && landscapeSwitcher != null) {
                    landscapeSwitcher()
                    Spacer(Modifier.width(8.dp))
                }
                Box {
                    CircleTopBarButton(
                        icon = CouiIcons.Filled.More,
                        contentDescription = stringResource(R.string.search_filter_menu),
                        onClick = { menuExpanded = true },
                        backdrop = backdrop,
                        dark = dark,
                        blurRadius = 20f,
                    )
                    val menuItems = buildList {
                        if (!isOtherUser) {
                            add(
                                CouiMenuItem(
                                    value = MENU_VISIBILITY_PUBLIC,
                                    text = stringResource(R.string.bookmarks_visibility_public),
                                    selected = !effectivePrivateOnly,
                                ),
                            )
                            add(
                                CouiMenuItem(
                                    value = MENU_VISIBILITY_PRIVATE,
                                    text = stringResource(R.string.bookmarks_visibility_private),
                                    selected = effectivePrivateOnly,
                                ),
                            )
                        }
                        add(
                            CouiMenuItem(
                                value = MENU_LAYOUT_LIST,
                                text = stringResource(R.string.bookmarks_layout_list),
                                selected = !isWaterfall,
                                dividerBefore = !isOtherUser,
                            ),
                        )
                        add(
                            CouiMenuItem(
                                value = MENU_LAYOUT_WATERFALL,
                                text = stringResource(R.string.bookmarks_layout_waterfall),
                                selected = isWaterfall,
                            ),
                        )
                    }
                    Menu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        showSelectionCheckmark = true,
                        headerText = stringResource(
                            if (isOtherUser) R.string.bookmarks_menu_view_header else R.string.bookmarks_menu_header,
                        ),
                        headerTextAlign = TextAlign.Start,
                        modifier = Modifier.widthIn(min = 168.dp),
                        offset = DpOffset(0.dp, 8.dp),
                        items = menuItems,
                        onItemClick = touchSelection { item ->
                            when (item.value) {
                                MENU_VISIBILITY_PUBLIC -> {
                                    menuExpanded = false
                                    privateOnly = false
                                }
                                MENU_VISIBILITY_PRIVATE -> {
                                    menuExpanded = false
                                    privateOnly = true
                                }
                                MENU_LAYOUT_LIST -> {
                                    menuExpanded = false
                                    isWaterfall = false
                                    settings.setBookmarksWaterfall(false)
                                }
                                MENU_LAYOUT_WATERFALL -> {
                                    menuExpanded = false
                                    isWaterfall = true
                                    settings.setBookmarksWaterfall(true)
                                }
                            }
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun BookmarksContent(
    session: Boolean,
    showVisibilitySwitch: Boolean,
    isOtherUser: Boolean,
    isPrivate: Boolean,
    isWaterfall: Boolean,
    contentFilter: ContentFilter,
    waterfallQuality: ImageQuality,
    listQuality: ImageQuality,
    items: List<BookmarkItem>?,
    error: String?,
    loadingMore: Boolean,
    listState: LazyListState,
    gridState: LazyStaggeredGridState,
    topPadding: Dp,
    bottomPadding: Dp,
    staticBackdrop: CouiBackdrop,
    swipeController: SwipeRevealState,
    bookmarkedIllusts: Map<String, Boolean>,
    bookmarkedNovels: Map<String, Boolean>,
    onOpen: (String, String) -> Unit,
    onToggleLike: (SearchItem, Boolean) -> Unit,
    onToggleVisibility: (BookmarkItem) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val overscroll = rememberCouiOverscrollEffect()
    val cardTextMeasurer = rememberTextMeasurer(cacheSize = 64)
    val latestItems by rememberUpdatedState(items)

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) swipeController.close()
    }

    LaunchedEffect(listState, gridState, isWaterfall) {
        snapshotFlow {
            if (latestItems.isNullOrEmpty()) {
                false
            } else if (isWaterfall) {
                val info = gridState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 1 && last >= info.totalItemsCount - 5
            } else {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 1 && last >= info.totalItemsCount - 5
            }
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    val emptyMessage = stringResource(
        when {
            isOtherUser -> R.string.bookmarks_author_empty
            isPrivate -> R.string.bookmarks_private_empty
            else -> R.string.bookmarks_cloud_empty
        },
    )

    when {
        !session -> EmptyHint(stringResource(R.string.bookmarks_need_login))
        isWaterfall -> {
            val columns = rememberAdaptiveGridColumns()
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = gridState,
                overscrollEffect = overscroll,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topPadding,
                    bottom = bottomPadding,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalItemSpacing = 12.dp,
            ) {
                item(span = StaggeredGridItemSpan.FullLine, key = "top-anchor") {
                    Spacer(Modifier.fillMaxWidth().height(1.dp))
                }
                when {
                    error != null -> item(span = StaggeredGridItemSpan.FullLine, key = "error") {
                        ErrorHint(error = error, backdrop = staticBackdrop, onRetry = onRetry)
                    }
                    items == null -> item(span = StaggeredGridItemSpan.FullLine, key = "skeleton") {
                        WaterfallSkeleton(topPadding = 8.dp, bottomPadding = bottomPadding)
                    }
                    items.isEmpty() -> item(span = StaggeredGridItemSpan.FullLine, key = "empty") {
                        InlineEmptyHint(emptyMessage)
                    }
                    else -> {
                        items(
                            items = items,
                            key = { "${if (isPrivate) "priv" else "pub"}-${it.kind}-${it.id}" },
                            contentType = { if (it.kind == HistoryEntry.KIND_NOVEL) "novel" else "artwork" },
                        ) { item ->
                            val searchItem = remember(item) { item.toSearchItem() }
                            val fallbackLiked = !isOtherUser || searchItem.isBookmarked
                            val liked = resolveCardLiked(
                                item = searchItem,
                                bookmarkedIllusts = bookmarkedIllusts,
                                bookmarkedNovels = bookmarkedNovels,
                                fallbackLiked = fallbackLiked,
                            )
                            ArtworkCard(
                                item = searchItem,
                                contentFilter = contentFilter,
                                maskBlockedTags = true,
                                imageQuality = waterfallQuality,
                                backdrop = staticBackdrop,
                                isLiked = liked,
                                textMeasurer = cardTextMeasurer,
                                onToggleLike = { onToggleLike(searchItem, fallbackLiked) },
                                onClick = {
                                    val routeKind = when {
                                        item.kind == HistoryEntry.KIND_NOVEL -> HistoryEntry.KIND_NOVEL
                                        item.illustType == 1 -> "manga"
                                        else -> HistoryEntry.KIND_ILLUST
                                    }
                                    onOpen(routeKind, item.id)
                                },
                            )
                        }
                        if (loadingMore) {
                            item(span = StaggeredGridItemSpan.FullLine, key = "loading-more") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_loading),
                                        kind = CouiTextKind.ItemSummary,
                                        color = colors.summary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        else -> {
            val actionColor = if (isPrivate) {
                if (dark) CouiColor.Night.GREEN else CouiColor.Day.GREEN
            } else {
                if (dark) PurplePrivateNight else PurplePrivateDay
            }
            val actionLabel = stringResource(
                if (isPrivate) R.string.bookmarks_action_make_public else R.string.bookmarks_action_make_private,
            )
            val confirmLabel = stringResource(
                if (isPrivate) {
                    R.string.bookmarks_action_confirm_public
                } else {
                    R.string.bookmarks_action_confirm_private
                },
            )
            val actionIcon = if (isPrivate) LucideThin.Eye else LucideThin.EyeOff

            LazyColumn(
                state = listState,
                overscrollEffect = overscroll,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topPadding,
                    bottom = bottomPadding,
                ),
            ) {
                item(key = "top-anchor") {
                    Spacer(Modifier.fillMaxWidth().height(1.dp))
                }
                when {
                    error != null -> item(key = "error") {
                        ErrorHint(error = error, backdrop = staticBackdrop, onRetry = onRetry)
                    }
                    items == null -> item(key = "skeleton") {
                        WorkRowListSkeleton(topPadding = 8.dp, bottomPadding = bottomPadding)
                    }
                    items.isEmpty() -> item(key = "empty") {
                        InlineEmptyHint(emptyMessage)
                    }
                    else -> {
                        items(
                            items = items,
                            key = { "${if (isPrivate) "priv" else "pub"}-${it.kind}-${it.id}" },
                            contentType = { "bookmarkRow" },
                        ) { item ->
                            val searchItem = remember(item) { item.toSearchItem() }
                            val fallbackLiked = !isOtherUser || searchItem.isBookmarked
                            val liked = resolveCardLiked(
                                item = searchItem,
                                bookmarkedIllusts = bookmarkedIllusts,
                                bookmarkedNovels = bookmarkedNovels,
                                fallbackLiked = fallbackLiked,
                            )
                            val likeCount = if (item.bookmarkCount < 0) {
                                -1
                            } else when {
                                liked && !fallbackLiked -> item.bookmarkCount + 1
                                !liked && fallbackLiked -> (item.bookmarkCount - 1).coerceAtLeast(0)
                                else -> item.bookmarkCount
                            }
                            val rowToggleLike: () -> Unit = { onToggleLike(searchItem, fallbackLiked) }
                            CenteredReadableBox {
                                if (showVisibilitySwitch) {
                                    val rowKey = "${if (isPrivate) "priv" else "pub"}-${item.kind}-${item.id}"
                                    SwipeRevealActionRow(
                                        rowKey = rowKey,
                                        controller = swipeController,
                                        backdrop = staticBackdrop,
                                        actionColor = actionColor,
                                        actionLabel = actionLabel,
                                        confirmActionLabel = confirmLabel,
                                        onClick = {
                                    val routeKind = when {
                                        item.kind == HistoryEntry.KIND_NOVEL -> HistoryEntry.KIND_NOVEL
                                        item.illustType == 1 -> "manga"
                                        else -> HistoryEntry.KIND_ILLUST
                                    }
                                    onOpen(routeKind, item.id)
                                },
                                        onCommit = { onToggleVisibility(item) },
                                        actionIcon = { _, _ ->
                                            Image(
                                                imageVector = actionIcon,
                                                contentDescription = null,
                                                colorFilter = ColorFilter.tint(Color.White),
                                                modifier = Modifier.size(24.dp),
                                            )
                                        },
                                    ) {
                                        WorkRowBody(
                                            thumbUrl = item.thumbUrl,
                                            title = item.title,
                                            author = item.userName,
                                            meta = workMeta(item.kind, item.illustType, item.id),
                                            listQuality = listQuality,
                                            xRestrict = item.xRestrict,
                                            aiType = item.aiType,
                                            tags = item.tags,
                                            maskBlockedTags = true,
                                            contentFilter = contentFilter,
                                            isLiked = liked,
                                            likeCount = likeCount,
                                            onToggleLike = rowToggleLike,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                        )
                                    }
                                } else {
                                    WorkRow(
                                        thumbUrl = item.thumbUrl,
                                        title = item.title,
                                        author = item.userName,
                                        meta = workMeta(item.kind, item.illustType, item.id),
                                        listQuality = listQuality,
                                        xRestrict = item.xRestrict,
                                        aiType = item.aiType,
                                        tags = item.tags,
                                        maskBlockedTags = true,
                                        contentFilter = contentFilter,
                                        isLiked = liked,
                                        likeCount = likeCount,
                                        onToggleLike = rowToggleLike,
                                        onClick = {
                                    val routeKind = when {
                                        item.kind == HistoryEntry.KIND_NOVEL -> HistoryEntry.KIND_NOVEL
                                        item.illustType == 1 -> "manga"
                                        else -> HistoryEntry.KIND_ILLUST
                                    }
                                    onOpen(routeKind, item.id)
                                },
                                    )
                                }
                            }
                        }
                        if (loadingMore) {
                            item(key = "loading-more") {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.search_loading),
                                        kind = CouiTextKind.ItemSummary,
                                        color = colors.summary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorHint(error: String, backdrop: CouiBackdrop, onRetry: () -> Unit) {
    RetryErrorState(
        error = error,
        onRetry = onRetry,
        backdrop = backdrop,
        fillScreen = false,
        modifier = Modifier.padding(vertical = 40.dp),
    )
}

@Composable
private fun InlineEmptyHint(text: String) {
    val colors = CouiPageDefaults.themeColors()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 72.dp, horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, kind = CouiTextKind.ItemSummary, color = colors.summary)
    }
}

@Composable
private fun EmptyHint(text: String) {
    val colors = CouiPageDefaults.themeColors()
    Box(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, kind = CouiTextKind.ItemSummary, color = colors.summary)
    }
}
