@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package moe.huiguang.pixiv.ui.search

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.imageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.size.Precision
import coil3.size.Size
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.scroll.CouiOverscrollEffect
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarSurface
import java.text.NumberFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.SearchRatingFilter
import moe.huiguang.pixiv.data.model.SearchSortOrder
import moe.huiguang.pixiv.data.model.TagMetadata
import moe.huiguang.pixiv.data.model.UserSearchItem
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.WindowWidthTier
import moe.huiguang.pixiv.design.rememberAdaptiveGridColumns
import moe.huiguang.pixiv.design.rememberIsLandscapeSplit
import moe.huiguang.pixiv.design.components.resolveCardLiked
import moe.huiguang.pixiv.design.components.toFavoriteEntry
import moe.huiguang.pixiv.design.rememberWindowWidthTier
import moe.huiguang.pixiv.design.components.ArtworkCard
import moe.huiguang.pixiv.design.components.ArtworkCardOuterShape
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.FloatingSegmentedControl
import moe.huiguang.pixiv.design.components.GlowChip
import moe.huiguang.pixiv.design.components.PrimaryButton
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.formatUiError
import moe.huiguang.pixiv.design.components.RetryableImage
import moe.huiguang.pixiv.design.components.TabActionBar
import moe.huiguang.pixiv.design.components.UserCard
import moe.huiguang.pixiv.design.components.WaterfallSkeleton
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.design.components.isRateLimitError
import moe.huiguang.pixiv.design.components.rememberAdaptiveSegmentedControlWidth
import moe.huiguang.pixiv.design.components.rememberCardPressIndication
import moe.huiguang.pixiv.design.components.resolveWaterfallThumbUrl
import moe.huiguang.pixiv.design.components.waterfallMaxDecodeSizePx
import moe.huiguang.pixiv.design.shape.CachedCouiShape
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop
import moe.huiguang.pixiv.ui.common.smoothScrollStaggeredGridToTop
import moe.huiguang.pixiv.ui.common.toggleBlockedTagWithToast

private val TagCardOuterRadius = 28.dp
private val TagCardPadding = 12.dp
private val TagCoverInnerRadius = 16.dp // Concentric with outer card AND 32dp pill button (28 - 12 == 16)
private val TagCardShape = CachedCouiShape(TagCardOuterRadius, 3f)
private val TagCoverShape = CachedCouiShape(TagCoverInnerRadius, 3f)

/**
 * Search results: 全部 / 插画 / 漫画 / 小说 / 作者.
 *
 * Work categories render as a paged two-column staggered grid; 作者 renders as
 * a paged list of [UserCard]s. Every filter tab preserves its own scroll state.
 */
@Composable
fun SearchResultsScreen(
    query: String,
    mode: SearchMode,
    api: PixivApi,
    cache: SearchResultsCache,
    settings: SettingsStore,
    engagement: EngagementRepository? = null,
    onBack: () -> Unit,
    onOpenWork: (SearchItem) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onLogin: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val settingsState by settings.state.collectAsState()
    val sessionId = settingsState.session?.userId
    val bookmarkedIllusts by engagement?.bookmarkedIllusts?.collectAsState()
        ?: remember { mutableStateOf(emptyMap()) }
    val bookmarkedNovels by engagement?.bookmarkedNovels?.collectAsState()
        ?: remember { mutableStateOf(emptyMap()) }
    val overscroll = rememberCouiOverscrollEffect()
    val scope = rememberCoroutineScope()
    var sortOrder by rememberSaveable { mutableStateOf(settingsState.searchSortOrder) }
    var ratingFilter by rememberSaveable { mutableStateOf(settingsState.searchRatingFilter) }
    var optionsMenuOpen by remember { mutableStateOf(false) }

    fun applySortOrRatingMenuOption(value: Int) {
        when (value) {
            10 -> {
                sortOrder = SearchSortOrder.NEWEST
                settings.setSearchSortOrder(SearchSortOrder.NEWEST)
            }
            11 -> {
                sortOrder = SearchSortOrder.OLDEST
                settings.setSearchSortOrder(SearchSortOrder.OLDEST)
            }
            20 -> {
                ratingFilter = SearchRatingFilter.ALL
                settings.setSearchRatingFilter(SearchRatingFilter.ALL)
            }
            21 -> {
                ratingFilter = SearchRatingFilter.SAFE
                settings.setSearchRatingFilter(SearchRatingFilter.SAFE)
            }
            22 -> {
                ratingFilter = SearchRatingFilter.R18
                settings.setSearchRatingFilter(SearchRatingFilter.R18)
            }
        }
    }

    val cacheKey = "${mode.name}|${sortOrder.name}|${ratingFilter.name}|$query"
    val cached = remember(cacheKey) { cache.get(cacheKey) }

    var items by remember(cacheKey) { mutableStateOf(cached?.items ?: emptyList()) }
    var tagMetadata by remember(cacheKey) { mutableStateOf(cached?.tagMetadata) }
    var metadataLoading by remember(cacheKey) {
        mutableStateOf(mode == SearchMode.TAG && cached?.tagMetadata == null)
    }
    var nextPage by remember(cacheKey) { mutableIntStateOf(cached?.nextPage ?: 1) }
    var endReached by remember(cacheKey) { mutableStateOf(cached?.endReached ?: false) }
    var loading by remember(cacheKey) { mutableStateOf(cached == null) }
    var inFlight by remember(cacheKey) { mutableStateOf(false) }
    var error by remember(cacheKey) { mutableStateOf<String?>(null) }

    var users by remember(cacheKey) { mutableStateOf<List<UserSearchItem>>(emptyList()) }
    var userPage by remember(cacheKey) { mutableIntStateOf(1) }
    var userEnded by remember(cacheKey) { mutableStateOf(false) }
    var userLoading by remember(cacheKey) { mutableStateOf(false) }
    var userRequiresLogin by remember(cacheKey) { mutableStateOf(false) }
    var userError by remember(cacheKey) { mutableStateOf<String?>(null) }

    var filter by rememberSaveable { mutableIntStateOf(0) }
    val isKeywordMode = mode == SearchMode.KEYWORD
    val isLandscapeSplit = rememberIsLandscapeSplit()
    val adaptiveColumns = rememberAdaptiveGridColumns().coerceAtLeast(1)
    val contentFilter = settingsState.contentFilter
    val waterfallQuality = settingsState.waterfallQuality
    val keywordPagerState = rememberPagerState(initialPage = filter.coerceIn(0, 2), pageCount = { 3 })
    val tagPagerState = rememberPagerState(initialPage = filter.coerceIn(0, 3), pageCount = { 4 })
    var selectedTagTab by rememberSaveable { mutableIntStateOf(filter.coerceIn(0, 3)) }
    val gridStates = List(3) { rememberLazyStaggeredGridState() }
    val userListState = rememberLazyListState()
    val cardIndication = rememberCardPressIndication(ArtworkCardOuterShape, dark)
    val baseTitleStyle = rememberCouiTextStyle(CouiTextKind.ItemTitle)
    val baseSummaryStyle = rememberCouiTextStyle(CouiTextKind.ItemSummary)
    val cardTitleStyle = remember(baseTitleStyle, colors.title) {
        baseTitleStyle.copy(color = colors.title, textAlign = TextAlign.Start)
    }
    val cardSummaryStyle = remember(baseSummaryStyle, colors.summary) {
        baseSummaryStyle.copy(color = colors.summary, textAlign = TextAlign.Start)
    }
    val cardAccentSummaryStyle = remember(cardSummaryStyle, colors.accent) {
        cardSummaryStyle.copy(color = colors.accent)
    }

    if (isKeywordMode) {
        LaunchedEffect(keywordPagerState) {
            snapshotFlow { keywordPagerState.settledPage }
                .distinctUntilChanged()
                .collect { page -> filter = page }
        }
    } else {
        LaunchedEffect(tagPagerState) {
            snapshotFlow { tagPagerState.isScrollInProgress to tagPagerState.settledPage }
                .distinctUntilChanged()
                .collect { (scrolling, settled) ->
                    filter = settled
                    if (!scrolling) {
                        selectedTagTab = settled
                    }
                }
        }
    }

    fun triggerLoadNextPage(resetError: Boolean = false) {
        if (inFlight || endReached) return
        if (!resetError && error != null) return
        val keyAtStart = cacheKey
        val pageToLoad = nextPage
        inFlight = true
        loading = true
        error = null
        scope.launch {
            try {
                val pageResult = api.searchPage(
                    word = query,
                    mode = mode,
                    page = pageToLoad,
                    limit = 30,
                    order = sortOrder,
                    rating = ratingFilter,
                )
                if (cacheKey != keyAtStart) return@launch
                val known = items.map { it.category to it.id }.toSet()
                val fresh = pageResult.items.filter { (it.category to it.id) !in known }
                items = items + fresh
                if (tagMetadata == null && pageResult.tagMetadata != null) {
                    tagMetadata = pageResult.tagMetadata
                }
                if (pageToLoad == 1) {
                    metadataLoading = false
                }
                endReached = fresh.isEmpty()
                nextPage = pageToLoad + 1
                cache.put(
                    keyAtStart,
                    SearchResultsCache.Entry(items, nextPage, endReached, tagMetadata),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (cacheKey == keyAtStart) {
                    error = formatUiError(e, resources, R.string.error_search_failed)
                    if (pageToLoad == 1) metadataLoading = false
                }
            } finally {
                if (cacheKey == keyAtStart) {
                    loading = false
                    inFlight = false
                }
            }
        }
    }

    fun triggerLoadNextUsers(resetError: Boolean = false) {
        if (userLoading || userEnded || userRequiresLogin) return
        if (!resetError && userError != null) return
        val keyAtStart = cacheKey
        val pageToLoad = userPage
        userLoading = true
        userError = null
        scope.launch {
            try {
                val result = api.searchUsers(query, page = pageToLoad)
                if (cacheKey != keyAtStart) return@launch
                if (result.requiresLogin) {
                    userRequiresLogin = true
                    userEnded = true
                } else {
                    val known = users.map { it.userId }.toSet()
                    val fresh = result.users.filter { it.userId !in known }
                    users = users + fresh
                    userEnded = fresh.isEmpty()
                    userPage = pageToLoad + 1
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (cacheKey == keyAtStart) {
                    userError = formatUiError(e, resources, R.string.error_search_failed)
                }
            } finally {
                if (cacheKey == keyAtStart) {
                    userLoading = false
                }
            }
        }
    }

    LaunchedEffect(cacheKey) {
        inFlight = false
        loading = cached == null
        error = null
        if (cached == null) {
            triggerLoadNextPage(resetError = true)
        } else if (!isKeywordMode && tagMetadata == null) {
            metadataLoading = true
            val recovered = runCatching { api.tagMetadata(query, ratingFilter) }.getOrNull()
            if (recovered != null) {
                tagMetadata = recovered
                cache.put(cacheKey, SearchResultsCache.Entry(items, nextPage, endReached, recovered))
            }
            metadataLoading = false
        }
        gridStates.forEach { state ->
            if (state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0) {
                scope.launch { state.scrollToItem(0) }
            }
        }
        if (userListState.firstVisibleItemIndex > 0 || userListState.firstVisibleItemScrollOffset > 0) {
            scope.launch { userListState.scrollToItem(0) }
        }
    }

    val activeFilter = if (isKeywordMode) keywordPagerState.currentPage else tagPagerState.currentPage
    val userTabSelected = if (isKeywordMode) activeFilter == 2 else activeFilter == 3
    LaunchedEffect(userTabSelected, settingsState.session?.userId) {
        if (userTabSelected && users.isEmpty() && !userLoading && !userEnded && userError == null) {
            triggerLoadNextUsers()
        } else if (userTabSelected && userRequiresLogin && settingsState.session != null) {
            userRequiresLogin = false
            userEnded = false
            triggerLoadNextUsers(resetError = true)
        }
    }

    val activeWorkFilter = if (isKeywordMode) contentFilter else contentFilter.withoutBlockedTag(query)
    val trimmedQuery = query.trim()
    val isTagFavorited = settingsState.favoriteTags.any { it.trim().equals(trimmedQuery, ignoreCase = true) }
    val isTagBlocked = settingsState.blockedTags.any { it.trim().equals(trimmedQuery, ignoreCase = true) }

    fun handleTagPreferenceMenuAction(value: Int) {
        when (value) {
            30 -> {
                val nowFavorited = settings.toggleFavoriteTag(query)
                Toast.makeText(
                    context,
                    resources.getString(if (nowFavorited) R.string.tag_favorite_added else R.string.tag_favorite_add),
                    Toast.LENGTH_SHORT,
                ).show()
            }
            31 -> toggleBlockedTagWithToast(context, resources, settings, query)
        }
    }

    var tagScrollTopActive by remember(cacheKey) { mutableStateOf(false) }
    var tagAutoScrollingToTop by remember(cacheKey) { mutableStateOf(false) }
    if (!isKeywordMode) {
        val activeProgressPos by remember(activeFilter, gridStates, userListState, adaptiveColumns) {
            derivedStateOf {
                if (activeFilter == 3) {
                    val first = userListState.firstVisibleItemIndex
                    first to (first >= 5)
                } else {
                    val first = gridStates[activeFilter.coerceIn(0, 2)].firstVisibleItemIndex
                    val row = if (first <= 0) -1 else (first - 1) / adaptiveColumns
                    row to (row >= 4)
                }
            }
        }
        val (pos, shouldShow) = activeProgressPos
        LaunchedEffect(activeFilter, pos, shouldShow, tagAutoScrollingToTop) {
            val hideThreshold = if (activeFilter == 3) 1 else 1
            if (tagAutoScrollingToTop) {
                tagScrollTopActive = false
                if (pos <= hideThreshold) {
                    tagAutoScrollingToTop = false
                }
            } else if (!tagScrollTopActive && shouldShow) {
                tagScrollTopActive = true
            } else if (tagScrollTopActive && pos <= hideThreshold) {
                tagScrollTopActive = false
            }
        }
    }

    val density = LocalDensity.current
    val defaultTagHeaderHeightPx = with(density) { 260.dp.toPx() }
    val knownTagHeaderHeights = remember(cacheKey) { FloatArray(3) { defaultTagHeaderHeightPx } }
    if (!isKeywordMode) {
        LaunchedEffect(gridStates, activeFilter) {
            val idx = activeFilter.coerceIn(0, 2)
            snapshotFlow {
                gridStates[idx].layoutInfo.visibleItemsInfo
                    .firstOrNull { it.key == "tag-header" }
                    ?.size?.height ?: 0
            }.collect { h ->
                if (h > 0) knownTagHeaderHeights[idx] = h.toFloat()
            }
        }
    }

    fun scrollTagPageToTop(targetPage: Int = activeFilter) {
        tagAutoScrollingToTop = true
        tagScrollTopActive = false
        scope.launch {
            try {
                if (targetPage == 3) {
                    smoothScrollListToTop(
                        listState = userListState,
                        densityPx = density.density,
                    )
                } else {
                    val idx = targetPage.coerceIn(0, 2)
                    smoothScrollStaggeredGridToTop(
                        gridState = gridStates[idx],
                        densityPx = density.density,
                        columns = adaptiveColumns,
                        firstGridItemIndex = 1,
                        headerItemKey = "tag-header",
                        knownHeaderHeightPx = knownTagHeaderHeights[idx],
                    )
                }
            } finally {
                tagAutoScrollingToTop = false
            }
        }
    }

    val backdrop = rememberCouiBackdrop()
    val surfaceBackdrop = rememberCouiBackdrop()
    val effectDark = isDarkBackdrop(colors.background)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listTopPadding = if (isKeywordMode) statusTop + 64.dp + 54.dp else statusTop + 56.dp + 8.dp
    val listBottomPadding = navBottom + if (!isKeywordMode && !isLandscapeSplit) 96.dp else 24.dp

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Flat opaque sibling source for GlowChip inside TagHeaderCard (avoids nesting inside backdrop).
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(surfaceBackdrop)
                .background(colors.background),
        )
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(backdrop)
                .background(colors.background),
        ) {
            if (isKeywordMode) {
                HorizontalPager(
                    state = keywordPagerState,
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize(),
                ) { selected ->
                    if (selected == 2) {
                        AuthorResultsList(
                            users = users,
                            loading = userLoading,
                            ended = userEnded,
                            requiresLogin = userRequiresLogin,
                            error = userError,
                            contentFilter = contentFilter,
                            listQuality = settingsState.listQuality,
                            listState = userListState,
                            overscroll = overscroll,
                            topPadding = listTopPadding,
                            bottomPadding = listBottomPadding,
                            surfaceBackdrop = surfaceBackdrop,
                            onOpenAuthor = onOpenAuthor,
                            onLogin = onLogin,
                            onLoadMore = { triggerLoadNextUsers() },
                            onRetry = { triggerLoadNextUsers(resetError = true) },
                        )
                    } else {
                        val visible = remember(items, selected, contentFilter) {
                            when (selected) {
                                1 -> items.filter { it.category == SearchCategory.NOVEL }
                                else -> items.filter {
                                    it.category == SearchCategory.ILLUST || it.category == SearchCategory.MANGA
                                }
                            }.filterNot { activeWorkFilter.shouldHide(it.xRestrict, it.aiType, it.tags) }
                        }
                        SearchWorkGridPage(
                            visible = visible,
                            allItemsCount = items.size,
                            loading = loading,
                            endReached = endReached,
                            error = error,
                            contentFilter = activeWorkFilter,
                            waterfallQuality = waterfallQuality,
                            gridState = gridStates[selected],
                            overscroll = overscroll,
                            topPadding = listTopPadding,
                            bottomPadding = listBottomPadding,
                            surfaceBackdrop = surfaceBackdrop,
                            colors = colors,
                            dark = dark,
                            cardIndication = cardIndication,
                            titleStyle = cardTitleStyle,
                            summaryStyle = cardSummaryStyle,
                            accentSummaryStyle = cardAccentSummaryStyle,
                            bookmarkedIllusts = bookmarkedIllusts,
                            bookmarkedNovels = bookmarkedNovels,
                            onToggleLike = { item ->
                                if (sessionId == null || engagement == null) {
                                    onLogin()
                                } else {
                                    engagement.toggleBookmark(
                                        entry = item.toFavoriteEntry(),
                                        fallbackBookmarked = item.isBookmarked,
                                    )
                                }
                            },
                            onLoadNextPage = { reset -> triggerLoadNextPage(resetError = reset) },
                            onOpenWork = onOpenWork,
                        )
                    }
                }
            } else {
                HorizontalPager(
                    state = tagPagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = true,
                    modifier = Modifier.fillMaxSize(),
                ) { selected ->
                    if (selected == 3) {
                        AuthorResultsList(
                            users = users,
                            loading = userLoading,
                            ended = userEnded,
                            requiresLogin = userRequiresLogin,
                            error = userError,
                            contentFilter = contentFilter,
                            listQuality = settingsState.listQuality,
                            listState = userListState,
                            overscroll = overscroll,
                            topPadding = listTopPadding,
                            bottomPadding = listBottomPadding,
                            surfaceBackdrop = surfaceBackdrop,
                            onOpenAuthor = onOpenAuthor,
                            onLogin = onLogin,
                            onLoadMore = { triggerLoadNextUsers() },
                            onRetry = { triggerLoadNextUsers(resetError = true) },
                        )
                    } else {
                        val visible = remember(items, selected, activeWorkFilter) {
                            when (selected) {
                                1 -> items.filter { it.category == SearchCategory.MANGA }
                                2 -> items.filter { it.category == SearchCategory.NOVEL }
                                else -> items.filter { it.category == SearchCategory.ILLUST }
                            }.filterNot { activeWorkFilter.shouldHide(it.xRestrict, it.aiType, it.tags) }
                        }
                        val tagCoverUrl = remember(tagMetadata, visible, items, activeWorkFilter) {
                            tagMetadata?.officialCoverUrl?.takeIf { it.isNotBlank() }
                                ?: (visible.firstOrNull { !activeWorkFilter.shouldBlur(it.xRestrict, it.aiType) && it.thumbUrl.isNotBlank() }
                                    ?: items.firstOrNull {
                                        !activeWorkFilter.shouldHide(it.xRestrict, it.aiType, it.tags) &&
                                            !activeWorkFilter.shouldBlur(it.xRestrict, it.aiType) &&
                                            it.thumbUrl.isNotBlank()
                                    }
                                    ?: visible.firstOrNull { it.thumbUrl.isNotBlank() }
                                    ?: items.firstOrNull { !activeWorkFilter.shouldHide(it.xRestrict, it.aiType, it.tags) && it.thumbUrl.isNotBlank() })
                                    ?.thumbUrl
                                ?: ""
                        }
                        SearchWorkGridPage(
                            visible = visible,
                            allItemsCount = items.size,
                            loading = loading,
                            endReached = endReached,
                            error = error,
                            contentFilter = activeWorkFilter,
                            waterfallQuality = waterfallQuality,
                            gridState = gridStates[selected],
                            overscroll = overscroll,
                            topPadding = listTopPadding,
                            bottomPadding = listBottomPadding,
                            surfaceBackdrop = surfaceBackdrop,
                            colors = colors,
                            dark = dark,
                            cardIndication = cardIndication,
                            titleStyle = cardTitleStyle,
                            summaryStyle = cardSummaryStyle,
                            accentSummaryStyle = cardAccentSummaryStyle,
                            bookmarkedIllusts = bookmarkedIllusts,
                            bookmarkedNovels = bookmarkedNovels,
                            onToggleLike = { item ->
                                if (sessionId == null || engagement == null) {
                                    onLogin()
                                } else {
                                    engagement.toggleBookmark(
                                        entry = item.toFavoriteEntry(),
                                        fallbackBookmarked = item.isBookmarked,
                                    )
                                }
                            },
                            onLoadNextPage = { reset -> triggerLoadNextPage(resetError = reset) },
                            onOpenWork = onOpenWork,
                            headerContent = {
                                TagHeaderCard(
                                    tag = query,
                                    coverUrl = tagCoverUrl,
                                    metadata = tagMetadata,
                                    metadataLoading = metadataLoading,
                                    favorited = isTagFavorited,
                                    blocked = isTagBlocked,
                                    backdrop = surfaceBackdrop,
                                    dark = dark,
                                    onToggleFavorite = { handleTagPreferenceMenuAction(30) },
                                    onUnblock = { handleTagPreferenceMenuAction(31) },
                                )
                            },
                        )
                    }
                }
            }
        }

        if (!isKeywordMode && !isLandscapeSplit) {
            val tagNavItems = listOf(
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
                CouiNavigationItem(
                    title = stringResource(R.string.search_filter_author),
                    icon = CouiIcons.Filled.UserCircle,
                    selectedIcon = CouiIcons.Filled.UserCircle,
                ),
            )
            TabActionBar(
                backdrop = backdrop,
                items = tagNavItems,
                selectedIndex = selectedTagTab,
                onSelection = { target ->
                    selectedTagTab = target
                    scope.launch { tagPagerState.animateScrollToPage(target) }
                },
                onDoubleTap = { target -> scrollTagPageToTop(target) },
                primaryVisible = settingsState.bottomBarScrollToTop && tagScrollTopActive && !tagAutoScrollingToTop,
                primaryDescription = stringResource(R.string.action_scroll_to_top),
                onPrimaryClick = { scrollTagPageToTop(activeFilter) },
                primaryOnLeft = settingsState.leftHanded,
                dark = effectDark,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        val menuItems = buildList {
            if (isKeywordMode) {
                add(CouiMenuItem(0, stringResource(R.string.filter_illust_manga), selected = activeFilter == 0))
                add(CouiMenuItem(1, stringResource(R.string.filter_novel), selected = activeFilter == 1))
                add(CouiMenuItem(2, stringResource(R.string.search_filter_author), selected = activeFilter == 2))
            } else {
                add(CouiMenuItem(0, stringResource(R.string.filter_illust), selected = selectedTagTab == 0))
                add(CouiMenuItem(1, stringResource(R.string.filter_manga), selected = selectedTagTab == 1))
                add(CouiMenuItem(2, stringResource(R.string.filter_novel), selected = selectedTagTab == 2))
                add(CouiMenuItem(3, stringResource(R.string.search_filter_author), selected = selectedTagTab == 3))
            }
            add(
                CouiMenuItem(
                    value = 10,
                    text = stringResource(R.string.search_sort_newest),
                    selected = sortOrder == SearchSortOrder.NEWEST,
                    dividerBefore = true,
                ),
            )
            add(
                CouiMenuItem(
                    value = 11,
                    text = stringResource(R.string.search_sort_oldest),
                    selected = sortOrder == SearchSortOrder.OLDEST,
                ),
            )
            add(
                CouiMenuItem(
                    value = 20,
                    text = stringResource(R.string.search_rating_all),
                    selected = ratingFilter == SearchRatingFilter.ALL,
                    dividerBefore = true,
                ),
            )
            add(
                CouiMenuItem(
                    value = 21,
                    text = stringResource(R.string.search_rating_safe),
                    selected = ratingFilter == SearchRatingFilter.SAFE,
                ),
            )
            if (contentFilter.allowR18Search) {
                add(
                    CouiMenuItem(
                        value = 22,
                        text = stringResource(R.string.search_rating_r18),
                        selected = ratingFilter == SearchRatingFilter.R18,
                    ),
                )
            }
            if (!isKeywordMode) {
                add(
                    CouiMenuItem(
                        value = 30,
                        text = stringResource(
                            if (isTagFavorited) R.string.tag_favorite_added else R.string.tag_favorite_add,
                        ),
                        selected = isTagFavorited,
                        dividerBefore = true,
                    ),
                )
                add(
                    CouiMenuItem(
                        value = 31,
                        text = stringResource(
                            if (isTagBlocked) R.string.tag_block_added else R.string.tag_block_add,
                        ),
                        selected = isTagBlocked,
                    ),
                )
            }
        }

        if (isKeywordMode) {
            val activeCollapsed by remember(activeFilter, gridStates, userListState) {
                derivedStateOf {
                    if (activeFilter == 2) {
                        userListState.firstVisibleItemIndex > 0 || userListState.firstVisibleItemScrollOffset > 24
                    } else {
                        val g = gridStates[activeFilter]
                        g.firstVisibleItemIndex > 0 || g.firstVisibleItemScrollOffset > 24
                    }
                }
            }
            KeywordSearchOverlayHeader(
                query = query,
                collapsed = activeCollapsed,
                statusTop = statusTop,
                selectedSection = activeFilter,
                onSectionSelected = { target ->
                    scope.launch { keywordPagerState.animateScrollToPage(target) }
                },
                backdrop = backdrop,
                dark = dark,
                leftHanded = settingsState.leftHanded,
                onBack = onBack,
                menuExpanded = optionsMenuOpen,
                onMenuOpenChange = { optionsMenuOpen = it },
                menuItems = menuItems,
                onMenuItemClick = { item ->
                    optionsMenuOpen = false
                    when (item.value) {
                        in 0..2 -> scope.launch { keywordPagerState.animateScrollToPage(item.value) }
                        else -> applySortOrRatingMenuOption(item.value)
                    }
                },
            )
        } else {
            val landscapeTagSwitcher: (@Composable () -> Unit)? = if (isLandscapeSplit) {
                {
                    FloatingSegmentedControl(
                        labels = listOf(
                            stringResource(R.string.filter_illust),
                            stringResource(R.string.filter_manga),
                            stringResource(R.string.filter_novel),
                            stringResource(R.string.search_filter_author),
                        ),
                        selectedIndex = selectedTagTab,
                        onSelected = { target ->
                            selectedTagTab = target
                            scope.launch { tagPagerState.animateScrollToPage(target) }
                        },
                        backdrop = backdrop,
                        dark = dark,
                    )
                }
            } else {
                null
            }
            SecondaryTopBar(
                title = query,
                backdrop = backdrop,
                onBack = onBack,
                afterTitle = if (settingsState.leftHanded && landscapeTagSwitcher != null) {
                    { landscapeTagSwitcher() }
                } else {
                    null
                },
                trailing = {
                    if (!settingsState.leftHanded && landscapeTagSwitcher != null) {
                        landscapeTagSwitcher()
                        Spacer(Modifier.width(8.dp))
                    }
                    Box {
                        CircleTopBarButton(
                            icon = CouiIcons.Filled.More,
                            contentDescription = stringResource(R.string.search_options_menu),
                            onClick = { optionsMenuOpen = true },
                            backdrop = backdrop,
                            dark = dark,
                            blurRadius = 20f,
                        )
                        Menu(
                            expanded = optionsMenuOpen,
                            onDismissRequest = { optionsMenuOpen = false },
                            showSelectionCheckmark = true,
                            headerText = stringResource(R.string.search_menu_category_header),
                            headerTextAlign = TextAlign.Start,
                            modifier = Modifier.widthIn(min = 172.dp),
                            offset = DpOffset(0.dp, 8.dp),
                            items = menuItems,
                            onItemClick = { item ->
                                optionsMenuOpen = false
                                when (item.value) {
                                    in 0..3 -> {
                                        selectedTagTab = item.value
                                        scope.launch { tagPagerState.animateScrollToPage(item.value) }
                                    }
                                    30, 31 -> handleTagPreferenceMenuAction(item.value)
                                    else -> applySortOrRatingMenuOption(item.value)
                                }
                            },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun KeywordSearchOverlayHeader(
    query: String,
    collapsed: Boolean,
    statusTop: Dp,
    selectedSection: Int,
    onSectionSelected: (Int) -> Unit,
    backdrop: CouiBackdrop,
    dark: Boolean,
    leftHanded: Boolean,
    onBack: () -> Unit,
    menuExpanded: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    menuItems: List<CouiMenuItem<Int>>,
    onMenuItemClick: (CouiMenuItem<Int>) -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val density = LocalDensity.current
    val isLandscapeSplit = rememberIsLandscapeSplit()
    val collapseProgressState = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
        label = "searchKeywordHeaderCollapse",
    )
    val switcherShiftYPx = with(density) { (12.dp - (64.dp + 6.dp)).toPx() }
    val switcherBaseTopPx = with(density) { (statusTop + 64.dp + 6.dp).roundToPx() }
    val defaultSidePadPx = with(density) { 16.dp.roundToPx() }
    val collapsedSidePadPx = with(density) { (16.dp + 40.dp + 10.dp).roundToPx() }
    val switcherMaxWidthPx = with(density) { AdaptiveTokens.SwitcherMaxWidth.roundToPx() }

    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {},
        ) {
            KeywordTopBarBackdrop(
                backdrop = backdrop,
                alphaProvider = { collapseProgressState.value.coerceIn(0f, 1f) },
                gradientColor = colors.background,
                modifier = Modifier.matchParentSize(),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = statusTop)
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleTopBarButton(
                    icon = CouiIcons.Filled.Back,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                    backdrop = backdrop,
                    dark = dark,
                    blurRadius = 20f,
                )
                BasicText(
                    text = query,
                    style = TextStyle(
                        color = colors.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            val p = collapseProgressState.value.coerceIn(0f, 1f)
                            alpha = (1f - p * 1.45f).coerceIn(0f, 1f)
                        },
                )
                Box {
                    CircleTopBarButton(
                        icon = CouiIcons.Filled.More,
                        contentDescription = stringResource(R.string.search_options_menu),
                        onClick = { onMenuOpenChange(true) },
                        backdrop = backdrop,
                        dark = dark,
                        blurRadius = 20f,
                    )
                    Menu(
                        expanded = menuExpanded,
                        onDismissRequest = { onMenuOpenChange(false) },
                        showSelectionCheckmark = true,
                        headerText = stringResource(R.string.search_menu_category_header),
                        headerTextAlign = TextAlign.Start,
                        modifier = Modifier.widthIn(min = 172.dp),
                        offset = DpOffset(0.dp, 8.dp),
                        items = menuItems,
                        onItemClick = onMenuItemClick,
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val p = collapseProgressState.value.coerceIn(0f, 1f)
                    val sidePx = (defaultSidePadPx + (collapsedSidePadPx - defaultSidePadPx) * p).toInt()
                    val availableW = (constraints.maxWidth - sidePx * 2).coerceAtLeast(0)
                    val placeable = if (isLandscapeSplit) {
                        measurable.measure(constraints.copy(minWidth = 0, maxWidth = availableW))
                    } else {
                        val childW = availableW.coerceAtMost(switcherMaxWidthPx)
                        measurable.measure(constraints.copy(minWidth = childW, maxWidth = childW))
                    }
                    val offsetX = when {
                        !isLandscapeSplit -> sidePx + (availableW - placeable.width) / 2
                        leftHanded -> sidePx
                        else -> sidePx + availableW - placeable.width
                    }
                    layout(constraints.maxWidth, switcherBaseTopPx + placeable.height) {
                        placeable.placeRelative(offsetX, switcherBaseTopPx)
                    }
                }
                .graphicsLayer {
                    translationY = switcherShiftYPx * collapseProgressState.value.coerceIn(0f, 1f)
                },
        ) {
            val searchLabels = listOf(
                stringResource(R.string.filter_illust_manga),
                stringResource(R.string.filter_novel),
                stringResource(R.string.search_filter_author),
            )
            val switcherModifier = if (isLandscapeSplit) {
                Modifier.width(rememberAdaptiveSegmentedControlWidth(searchLabels))
            } else {
                Modifier.fillMaxWidth()
            }
            SegmentedControl(
                modifier = switcherModifier,
                labels = searchLabels,
                selectedIndex = selectedSection,
                onSelected = onSectionSelected,
                backdrop = backdrop,
            )
        }
    }
}

@Composable
private fun KeywordTopBarBackdrop(
    backdrop: CouiBackdrop,
    alphaProvider: () -> Float,
    gradientColor: Color,
    modifier: Modifier = Modifier,
) {
    val alpha = alphaProvider()
    if (alpha <= 0.001f) return
    TopAppBarSurface(
        modifier = modifier,
        backdrop = backdrop,
        backgroundAlpha = alpha,
        gradientColor = gradientColor,
    ) {
        Spacer(Modifier.fillMaxSize())
    }
}

@Composable
private fun SearchWorkGridPage(
    visible: List<SearchItem>,
    allItemsCount: Int,
    loading: Boolean,
    endReached: Boolean,
    error: String?,
    contentFilter: ContentFilter,
    waterfallQuality: ImageQuality,
    gridState: LazyStaggeredGridState,
    overscroll: CouiOverscrollEffect,
    topPadding: Dp,
    bottomPadding: Dp,
    surfaceBackdrop: CouiBackdrop,
    colors: com.itos.coui.layout.CouiPageColors,
    dark: Boolean,
    cardIndication: androidx.compose.foundation.IndicationNodeFactory,
    titleStyle: TextStyle,
    summaryStyle: TextStyle,
    accentSummaryStyle: TextStyle,
    bookmarkedIllusts: Map<String, Boolean>,
    bookmarkedNovels: Map<String, Boolean>,
    onToggleLike: (SearchItem) -> Unit,
    onLoadNextPage: (resetError: Boolean) -> Unit,
    onOpenWork: (SearchItem) -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
) {
    val appContext = LocalContext.current
    val cardTextMeasurer = rememberTextMeasurer(cacheSize = 64)
    val phase = when {
        allItemsCount == 0 && loading -> 0
        allItemsCount == 0 && error != null -> 1
        else -> 2
    }
    Crossfade(
        targetState = phase,
        animationSpec = tween(200),
        label = "searchResultsState",
    ) { targetPhase ->
        when (targetPhase) {
            0 -> WaterfallSkeleton(
                topPadding = topPadding,
                bottomPadding = bottomPadding,
            )

            1 -> RetryErrorState(
                error = error,
                onRetry = { onLoadNextPage(true) },
                backdrop = surfaceBackdrop,
                fallbackMessage = stringResource(R.string.error_search_failed),
            )

            else -> {
                val latestVisible by rememberUpdatedState(visible)
                val latestCount by rememberUpdatedState(allItemsCount)
                val latestEndReached by rememberUpdatedState(endReached)
                val latestLoading by rememberUpdatedState(loading)
                val latestError by rememberUpdatedState(error)
                val latestOnLoadNextPage by rememberUpdatedState(onLoadNextPage)
                LaunchedEffect(gridState, waterfallQuality) {
                    val enqueuedUrls = HashSet<String>(96)
                    val activePreloads = ArrayDeque<Pair<Int, Disposable>>(24)
                    snapshotFlow {
                        val visibleInfo = gridState.layoutInfo.visibleItemsInfo
                        val first = visibleInfo.firstOrNull()?.index ?: 0
                        val last = visibleInfo.lastOrNull()?.index ?: 0
                        first to last
                    }
                        .distinctUntilChanged()
                        .collectLatest { (firstIndex, lastIndex) ->
                            while (activePreloads.isNotEmpty() && activePreloads.first().first < firstIndex - 2) {
                                activePreloads.removeFirst().second.dispose()
                            }
                            val list = latestVisible
                            if (list.isEmpty()) return@collectLatest
                            delay(65L)
                            if (enqueuedUrls.size > 240) enqueuedUrls.clear()
                            val start = (lastIndex + 1).coerceAtLeast(0)
                            val end = (lastIndex + 9).coerceAtMost(list.size)
                            if (start >= end) return@collectLatest
                            val loader = appContext.imageLoader
                            val maxDecode = waterfallMaxDecodeSizePx(waterfallQuality)
                            for (i in start until end) {
                                val item = list[i]
                                if (item.thumbUrl.isBlank() && item.fullUrl.isBlank()) continue
                                val url = resolveWaterfallThumbUrl(item.thumbUrl, item.fullUrl, waterfallQuality)
                                if (url.isBlank() || !enqueuedUrls.add(url)) continue
                                val reqBuilder = ImageRequest.Builder(appContext)
                                    .data(url)
                                    .allowRgb565(waterfallQuality != ImageQuality.ORIGINAL)
                                    .precision(Precision.INEXACT)
                                if (maxDecode > 0) reqBuilder.size(Size(maxDecode, maxDecode))
                                val disposable = loader.enqueue(reqBuilder.build())
                                activePreloads.addLast(i to disposable)
                            }
                        }
                }
                LaunchedEffect(gridState) {
                    snapshotFlow {
                        if (latestCount == 0 || latestEndReached || latestLoading || latestError != null) {
                            false
                        } else {
                            val info = gridState.layoutInfo
                            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 14
                        }
                    }
                        .distinctUntilChanged()
                        .filter { it }
                        .collect { latestOnLoadNextPage(false) }
                }
                val columns = rememberAdaptiveGridColumns()
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    modifier = Modifier
                        .fillMaxSize()
                        .overscroll(overscroll),
                    state = gridState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = topPadding,
                        bottom = bottomPadding,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                ) {
                    if (headerContent != null) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "tag-header") {
                            headerContent()
                        }
                    }

                    if (visible.isEmpty() && !loading) {
                        item(span = StaggeredGridItemSpan.FullLine, key = "empty") {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_no_result),
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            }
                        }
                    }

                    items(
                        items = visible,
                        key = { "${it.category}-${it.id}" },
                        contentType = { if (it.category == SearchCategory.NOVEL) "novel" else "artwork" },
                    ) { item ->
                        val liked = resolveCardLiked(item, bookmarkedIllusts, bookmarkedNovels)
                        ArtworkCard(
                            item = item,
                            contentFilter = contentFilter,
                            imageQuality = waterfallQuality,
                            colors = colors,
                            dark = dark,
                            cardIndication = cardIndication,
                            titleStyle = titleStyle,
                            summaryStyle = summaryStyle,
                            accentSummaryStyle = accentSummaryStyle,
                            backdrop = surfaceBackdrop,
                            isLiked = liked,
                            textMeasurer = cardTextMeasurer,
                            onToggleLike = { onToggleLike(item) },
                            onClick = { onOpenWork(item) },
                        )
                    }

                    item(span = StaggeredGridItemSpan.FullLine, key = "footer") {
                        if (error != null) {
                            RetryErrorState(
                                error = error,
                                onRetry = { onLoadNextPage(true) },
                                backdrop = surfaceBackdrop,
                                fillScreen = false,
                                fallbackMessage = stringResource(R.string.error_search_failed),
                            )
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = when {
                                        loading -> stringResource(R.string.search_loading)
                                        endReached -> stringResource(R.string.search_end)
                                        else -> ""
                                    },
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

@Composable
private fun AuthorResultsList(
    users: List<UserSearchItem>,
    loading: Boolean,
    ended: Boolean,
    requiresLogin: Boolean,
    error: String?,
    contentFilter: ContentFilter,
    listQuality: ImageQuality,
    listState: androidx.compose.foundation.lazy.LazyListState,
    overscroll: com.itos.coui.scroll.CouiOverscrollEffect,
    topPadding: Dp,
    bottomPadding: Dp,
    surfaceBackdrop: CouiBackdrop,
    onOpenAuthor: (String) -> Unit,
    onLogin: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    when {
        requiresLogin -> Box(
            Modifier
                .fillMaxSize()
                .padding(top = topPadding + 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier
                    .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                    .fillMaxWidth(),
            ) {
                Group {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.search_author_login_hint),
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton(
                            text = stringResource(R.string.login_title),
                            onClick = onLogin,
                            backdrop = surfaceBackdrop,
                        )
                    }
                }
            }
        }

        users.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.search_loading),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
        }

        users.isEmpty() && error != null -> RetryErrorState(
            error = error,
            onRetry = onRetry,
            backdrop = surfaceBackdrop,
            fallbackMessage = stringResource(R.string.error_search_failed),
        )

        users.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.search_author_empty),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
        }

        else -> {
            val latestUsersCount by rememberUpdatedState(users.size)
            val latestLoading by rememberUpdatedState(loading)
            val latestEnded by rememberUpdatedState(ended)
            val latestError by rememberUpdatedState(error)
            val latestOnLoadMore by rememberUpdatedState(onLoadMore)
            LaunchedEffect(listState) {
                snapshotFlow {
                    if (latestUsersCount == 0 || latestLoading || latestEnded || latestError != null) {
                        false
                    } else {
                        val info = listState.layoutInfo
                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                        info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 4
                    }
                }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect { latestOnLoadMore() }
            }
            val multiColumn = rememberWindowWidthTier() != WindowWidthTier.Compact
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overscroll(overscroll),
                contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            ) {
                if (multiColumn) {
                    val rows = users.chunked(2)
                    items(rows, key = { it.first().userId }) { rowUsers ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            UserCard(
                                user = rowUsers[0],
                                onClick = { onOpenAuthor(rowUsers[0].userId) },
                                modifier = Modifier.weight(1f),
                                outerPadding = PaddingValues(0.dp),
                                contentFilter = contentFilter,
                                listQuality = listQuality,
                            )
                            if (rowUsers.size > 1) {
                                UserCard(
                                    user = rowUsers[1],
                                    onClick = { onOpenAuthor(rowUsers[1].userId) },
                                    modifier = Modifier.weight(1f),
                                    outerPadding = PaddingValues(0.dp),
                                    contentFilter = contentFilter,
                                    listQuality = listQuality,
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    items(users, key = { it.userId }) { user ->
                        UserCard(
                            user = user,
                            onClick = { onOpenAuthor(user.userId) },
                            contentFilter = contentFilter,
                            listQuality = listQuality,
                        )
                    }
                }
                item(key = "user-footer") {
                    if (error != null) {
                        RetryErrorState(
                            error = error,
                            onRetry = onRetry,
                            backdrop = surfaceBackdrop,
                            fillScreen = false,
                            fallbackMessage = stringResource(R.string.error_search_failed),
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    loading -> stringResource(R.string.search_loading)
                                    ended -> stringResource(R.string.search_end)
                                    else -> ""
                                },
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

@Composable
private fun TagHeaderCard(
    tag: String,
    coverUrl: String,
    metadata: TagMetadata?,
    metadataLoading: Boolean,
    favorited: Boolean,
    blocked: Boolean,
    backdrop: CouiBackdrop,
    dark: Boolean,
    onToggleFavorite: () -> Unit,
    onUnblock: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val englishName = metadata?.englishName?.trim()?.takeIf { it.isNotEmpty() }
    val countText = when {
        metadata != null -> stringResource(
            R.string.tag_header_works_count,
            NumberFormat.getIntegerInstance().format(metadata.totalWorks),
        )
        metadataLoading -> stringResource(R.string.tag_header_works_loading)
        else -> stringResource(R.string.tag_header_works_unavailable)
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = AdaptiveTokens.TagHeaderMaxWidth)
                .fillMaxWidth()
                .clip(TagCardShape)
                .background(colors.card)
                .padding(TagCardPadding),
            verticalAlignment = Alignment.Top,
        ) {
            if (coverUrl.isBlank()) {
                Box(
                    Modifier
                        .size(108.dp)
                        .clip(TagCoverShape)
                        .background(colors.background),
                )
            } else {
                RetryableImage(
                    url = coverUrl,
                    contentDescription = tag,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(108.dp)
                        .clip(TagCoverShape)
                        .background(colors.background),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 108.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = tag,
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (englishName != null) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = englishName,
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = countText,
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                val blockedActionColor = if (blocked) {
                    if (dark) Color(0xFFE67E22) else Color(0xFFD96B1B)
                } else {
                    null
                }
                GlowChip(
                    text = stringResource(
                        when {
                            blocked -> R.string.content_badge_blocked
                            favorited -> R.string.tag_favorite_added
                            else -> R.string.tag_favorite_add
                        },
                    ),
                    selected = !blocked && favorited,
                    whiteMaterial = !blocked && !favorited,
                    colored = blockedActionColor,
                    onClick = if (blocked) onUnblock else onToggleFavorite,
                    backdrop = backdrop,
                    dark = dark,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}
