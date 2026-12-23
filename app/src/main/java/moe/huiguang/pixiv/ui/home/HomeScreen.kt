package moe.huiguang.pixiv.ui.home

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.imageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.size.Precision
import coil3.size.Size
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarSurface
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.FollowingRestrict
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.RankingMode
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.repo.EngagementEvent
import moe.huiguang.pixiv.data.repo.EngagementKind
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.HomeDisplayLayout
import moe.huiguang.pixiv.data.store.HomeFeedCache
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.ArtworkCard
import moe.huiguang.pixiv.design.components.ArtworkCardOuterShape
import moe.huiguang.pixiv.design.components.ArtworkListCard
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.FloatingSegmentedControl
import moe.huiguang.pixiv.design.components.GlowSurface
import moe.huiguang.pixiv.design.components.PrimaryButton
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.RetryableImage
import moe.huiguang.pixiv.design.components.WaterfallSkeleton
import moe.huiguang.pixiv.design.components.WorkRowCardShape
import moe.huiguang.pixiv.design.components.listMaxDecodeSizePx
import moe.huiguang.pixiv.design.components.rememberAdaptiveSegmentedControlWidth
import moe.huiguang.pixiv.design.components.rememberCardPressIndication
import moe.huiguang.pixiv.design.components.resolveCardLiked
import moe.huiguang.pixiv.design.components.resolveListThumbUrl
import moe.huiguang.pixiv.design.components.resolveWaterfallThumbUrl
import moe.huiguang.pixiv.design.components.toFavoriteEntry
import moe.huiguang.pixiv.design.components.waterfallMaxDecodeSizePx
import moe.huiguang.pixiv.design.rememberAdaptiveGridColumns
import moe.huiguang.pixiv.ui.common.smoothScrollStaggeredGridToTop

internal const val HOME_SECTION_RECOMMEND = 0
internal const val HOME_SECTION_RANKING = 1
internal const val HOME_SECTION_DYNAMICS = 2
internal const val HOME_SECTION_BOOKMARKS = 3
internal const val HOME_SECTION_COUNT = 4

private val HOME_CATEGORIES = listOf(
    SearchCategory.ILLUST,
    SearchCategory.MANGA,
    SearchCategory.NOVEL,
)

private const val BOOKMARK_MENU_PUBLIC = -1
private const val BOOKMARK_MENU_PRIVATE = -2

@Stable
class HomeTabState internal constructor(
    /** 3 single-category pages × 4 sections = 12 independent waterfall scroll states. */
    val gridStatesByCategory: List<List<LazyStaggeredGridState>>,
    private val categoryIndexState: MutableIntState,
    private val sectionState: MutableIntState,
    private val illustRankingModeState: MutableState<RankingMode>,
    private val mangaRankingModeState: MutableState<RankingMode>,
    private val novelRankingModeState: MutableState<RankingMode>,
    private val followingRestrictState: MutableState<FollowingRestrict>,
    private val bookmarkPrivateState: MutableState<Boolean>,
) {
    var categoryIndex: Int
        get() = categoryIndexState.intValue.coerceIn(0, HOME_CATEGORIES.lastIndex)
        set(value) { categoryIndexState.intValue = value.coerceIn(0, HOME_CATEGORIES.lastIndex) }

    var category: SearchCategory
        get() = HOME_CATEGORIES[categoryIndex]
        set(value) { categoryIndex = HOME_CATEGORIES.indexOf(value).coerceAtLeast(0) }

    var section: Int
        get() = sectionState.intValue.coerceIn(0, HOME_SECTION_COUNT - 1)
        set(value) { sectionState.intValue = value.coerceIn(0, HOME_SECTION_COUNT - 1) }

    var followingRestrict: FollowingRestrict
        get() = followingRestrictState.value
        set(value) { followingRestrictState.value = value }

    var bookmarkPrivate: Boolean
        get() = bookmarkPrivateState.value
        set(value) { bookmarkPrivateState.value = value }

    fun rankingModeFor(cat: SearchCategory, allowR18: Boolean = true): RankingMode {
        val raw = when (cat) {
            SearchCategory.ILLUST -> illustRankingModeState.value
            SearchCategory.MANGA -> mangaRankingModeState.value
            SearchCategory.NOVEL -> novelRankingModeState.value
        }
        val available = RankingMode.modesFor(cat, includeR18 = allowR18)
        return if (raw in available) raw else available.first()
    }

    fun setRankingMode(cat: SearchCategory, mode: RankingMode) {
        val safe = if (mode.supports(cat)) mode else RankingMode.DAILY
        when (cat) {
            SearchCategory.ILLUST -> illustRankingModeState.value = safe
            SearchCategory.MANGA -> mangaRankingModeState.value = safe
            SearchCategory.NOVEL -> novelRankingModeState.value = safe
        }
    }

    fun gridStateFor(cat: SearchCategory, sec: Int): LazyStaggeredGridState =
        gridStatesByCategory[HOME_CATEGORIES.indexOf(cat).coerceAtLeast(0)][sec.coerceIn(0, HOME_SECTION_COUNT - 1)]

    fun activeGridState(): LazyStaggeredGridState = gridStateFor(category, section)

    fun bucketFor(cat: SearchCategory, sec: Int, allowR18: Boolean): HomeBucketKey = when (sec) {
        HOME_SECTION_RANKING -> HomeBucketKey.Ranking(cat, rankingModeFor(cat, allowR18))
        HOME_SECTION_DYNAMICS -> HomeBucketKey.Following(cat, followingRestrict)
        HOME_SECTION_BOOKMARKS -> HomeBucketKey.Bookmarks(cat, bookmarkPrivate)
        else -> HomeBucketKey.Recommend(cat)
    }

    fun activeBucket(allowR18: Boolean): HomeBucketKey = bucketFor(category, section, allowR18)
}

@Composable
fun rememberHomeTabState(settings: SettingsStore? = null): HomeTabState {
    val initial = settings?.current
    val gridStatesByCategory = List(HOME_CATEGORIES.size) {
        List(HOME_SECTION_COUNT) { rememberLazyStaggeredGridState() }
    }
    val categoryIndexState = rememberSaveable {
        mutableIntStateOf(
            HOME_CATEGORIES.indexOf(initial?.homeCategory ?: SearchCategory.ILLUST).coerceAtLeast(0),
        )
    }
    val sectionState = rememberSaveable { mutableIntStateOf(HOME_SECTION_RECOMMEND) }
    val illustRankingModeState = rememberSaveable {
        mutableStateOf(initial?.homeIllustRankingMode ?: RankingMode.DAILY)
    }
    val mangaRankingModeState = rememberSaveable {
        mutableStateOf(initial?.homeMangaRankingMode ?: RankingMode.DAILY)
    }
    val novelRankingModeState = rememberSaveable {
        mutableStateOf(initial?.homeNovelRankingMode ?: RankingMode.DAILY)
    }
    val followingRestrictState = rememberSaveable {
        mutableStateOf(initial?.homeFollowingRestrict ?: FollowingRestrict.ALL)
    }
    val bookmarkPrivateState = rememberSaveable {
        mutableStateOf(initial?.homeBookmarkPrivate ?: false)
    }
    return remember(gridStatesByCategory) {
        HomeTabState(
            gridStatesByCategory = gridStatesByCategory,
            categoryIndexState = categoryIndexState,
            sectionState = sectionState,
            illustRankingModeState = illustRankingModeState,
            mangaRankingModeState = mangaRankingModeState,
            novelRankingModeState = novelRankingModeState,
            followingRestrictState = followingRestrictState,
            bookmarkPrivateState = bookmarkPrivateState,
        )
    }
}

@Composable
fun HomeTopBar(
    tabState: HomeTabState,
    backdrop: CouiBackdrop,
    @Suppress("UNUSED_PARAMETER") staticBackdrop: CouiBackdrop = backdrop,
    statusTop: Dp,
    leftHanded: Boolean = false,
    settings: SettingsStore? = null,
) {
    val activeCategory = tabState.category
    val activeCategoryIndex = tabState.categoryIndex
    val section = tabState.section
    val activeGrid = tabState.activeGridState()
    val collapsed by remember(activeGrid) {
        derivedStateOf {
            activeGrid.firstVisibleItemIndex > 0 || activeGrid.firstVisibleItemScrollOffset > 24
        }
    }
    HomeOverlayHeader(
        appTitle = stringResource(R.string.app_name),
        collapsed = collapsed,
        statusTop = statusTop,
        category = activeCategory,
        categoryIndex = activeCategoryIndex,
        onCategorySelected = { idx ->
            val target = HOME_CATEGORIES[idx.coerceIn(0, HOME_CATEGORIES.lastIndex)]
            tabState.category = target
            settings?.setHomeCategory(target)
        },
        section = section,
        onSectionSelected = { tabState.section = it },
        backdrop = backdrop,
        leftHanded = leftHanded,
    )
}

private val MIN_RANKING_DATE: LocalDate = LocalDate.of(2007, 9, 13)
private val TOKYO_ZONE: ZoneId = ZoneId.of("Asia/Tokyo")

internal fun latestRankingDateJst(nowMillis: Long = System.currentTimeMillis()): LocalDate =
    Instant.ofEpochMilli(nowMillis).atZone(TOKYO_ZONE).toLocalDate().minusDays(1)

internal fun clampRankingDate(raw: String?, maxDate: LocalDate = latestRankingDateJst()): LocalDate {
    val parsed = raw?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return (parsed ?: maxDate).coerceIn(MIN_RANKING_DATE, maxDate)
}

/**
 * Home: Dedicated single-category pages (**插画** / **漫画** / **小说**), each with
 * four swipeable PixEz-inspired sections (**推荐** / **排行** / **动态** / **收藏**)
 * plus contextual sub-filter chips (detailed ranking modes, follow restrict, bookmark privacy).
 */
@Composable
fun HomeScreen(
    padding: PaddingValues,
    api: PixivApi,
    settings: SettingsStore,
    cache: HomeFeedCache,
    tabState: HomeTabState = rememberHomeTabState(),
    engagement: EngagementRepository? = null,
    staticBackdrop: CouiBackdrop,
    refreshBackdrop: CouiBackdrop = staticBackdrop,
    scrollToTopTick: Int = 0,
    onScrollToTopFinished: () -> Unit = {},
    onOpenWork: (SearchItem) -> Unit,
    onOpenPixivision: (String) -> Unit,
    onLogin: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val settingsState by settings.state.collectAsState()
    val sessionId = settingsState.session?.userId
    val contentFilter = settingsState.contentFilter
    val allowR18 = contentFilter.allowR18Search

    val vm: HomeViewModel = viewModel(key = "home") {
        HomeViewModel(api, cache, sessionId, settingsState.recommendFilter)
    }
    LaunchedEffect(settingsState.recommendFilter) {
        vm.updateRecommendFilter(settingsState.recommendFilter)
    }
    val state by vm.state.collectAsState()
    val buckets by vm.buckets.collectAsState()
    val bucketErrors by vm.bucketErrors.collectAsState()
    val loadingMore by vm.loadingMore.collectAsState()
    val loadMoreErrors by vm.loadMoreErrors.collectAsState()
    val loadMoreErrorMessages by vm.loadMoreErrorMessages.collectAsState()
    val endReached by vm.endReached.collectAsState()
    val refreshing by vm.refreshing.collectAsState()
    val pendingRefreshFeed by vm.pendingRefreshFeed.collectAsState()

    val activeCategory = tabState.category
    val section = tabState.section
    val activeGrid = tabState.activeGridState()
    val activeBucket = tabState.activeBucket(allowR18)

    val addRevision by engagement?.bookmarkAddRevision?.collectAsState() ?: remember { mutableStateOf(0L) }
    val bookmarkedIllusts by engagement?.bookmarkedIllusts?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val bookmarkedNovels by engagement?.bookmarkedNovels?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    var syncedBookmarkRevision by remember { mutableStateOf(0L) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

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

    // Keep Home 收藏 streams synchronized when a work is unbookmarked in Detail/NovelDetail.
    LaunchedEffect(engagement) {
        val repo = engagement ?: return@LaunchedEffect
        repo.events.collect { event ->
            if (event !is EngagementEvent.Succeeded || event.active) return@collect
            when (event.kind) {
                EngagementKind.NOVEL -> vm.removeBookmarkedWork(SearchCategory.NOVEL, event.id)
                EngagementKind.ILLUST -> {
                    vm.removeBookmarkedWork(SearchCategory.ILLUST, event.id)
                    vm.removeBookmarkedWork(SearchCategory.MANGA, event.id)
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(section, activeCategory, addRevision, resumeTick, sessionId) {
        if (section == HOME_SECTION_BOOKMARKS && sessionId != null && addRevision > syncedBookmarkRevision) {
            syncedBookmarkRevision = addRevision
            vm.mergeNewHeadBookmarks(activeCategory, sessionId)
        }
    }

    val recommendScrolledAway by remember(tabState, activeCategory) {
        derivedStateOf {
            val g = tabState.gridStateFor(activeCategory, HOME_SECTION_RECOMMEND)
            g.firstVisibleItemIndex > 1 || (g.firstVisibleItemIndex == 1 && g.firstVisibleItemScrollOffset > 24)
        }
    }
    LaunchedEffect(recommendScrolledAway) {
        vm.setRecommendScrolledAway(recommendScrolledAway)
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scrollToTopColumns = rememberAdaptiveGridColumns().coerceAtLeast(1)
    var handledScrollToTopTick by rememberSaveable { mutableIntStateOf(scrollToTopTick) }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > handledScrollToTopTick) {
            handledScrollToTopTick = scrollToTopTick
            try {
                smoothScrollStaggeredGridToTop(
                    gridState = activeGrid,
                    densityPx = density.density,
                    columns = scrollToTopColumns,
                    firstGridItemIndex = 1,
                )
            } finally {
                onScrollToTopFinished()
            }
        }
    }

    LaunchedEffect(activeCategory, section, activeBucket, sessionId, state, refreshing) {
        if (state is HomeUiState.Content) {
            if (section == HOME_SECTION_RECOMMEND && activeCategory != SearchCategory.NOVEL) {
                vm.ensurePixivisionLoaded()
            }
            if (section == HOME_SECTION_DYNAMICS && sessionId != null && !refreshing) {
                settings.markForegroundFollowFeedActive()
            }
            vm.ensureBucketLoaded(activeBucket, sessionId)
        }
    }

    val localeTag = LocalLocale.current.platformLocale.toLanguageTag()
    var lastLocaleTag by rememberSaveable { mutableStateOf(localeTag) }
    LaunchedEffect(sessionId, localeTag) {
        if (localeTag != lastLocaleTag) {
            lastLocaleTag = localeTag
            vm.refresh(sessionId)
        } else {
            vm.ensureLoaded(sessionId)
        }
    }

    val dark = CouiTheme.isDark
    val cardIndication = rememberCardPressIndication(ArtworkCardOuterShape, dark)
    val listCardIndication = rememberCardPressIndication(WorkRowCardShape, dark)
    val cardTextMeasurer = rememberTextMeasurer(cacheSize = 64)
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
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Pull-to-refresh state across all sections when overscrolling downward at the top.
    val triggerPullPx = with(density) { 72.dp.toPx() }
    val maxPullPx = with(density) { 112.dp.toPx() }
    val refreshingHoldPx = with(density) { 56.dp.toPx() }
    var rawPullPx by remember { mutableFloatStateOf(0f) }
    var isPulling by remember { mutableStateOf(false) }
    val currentRefreshing by rememberUpdatedState(refreshing)
    val currentSessionId by rememberUpdatedState(sessionId)
    val currentActiveBucket by rememberUpdatedState(activeBucket)

    LaunchedEffect(activeCategory, section) {
        isPulling = false
        rawPullPx = 0f
    }

    val pullConnection = remember(activeGrid) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && rawPullPx > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-rawPullPx)
                    rawPullPx = (rawPullPx + consumedY).coerceAtLeast(0f)
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput &&
                    available.y > 0f &&
                    activeGrid.firstVisibleItemIndex == 0 &&
                    activeGrid.firstVisibleItemScrollOffset == 0
                ) {
                    isPulling = true
                    rawPullPx = (rawPullPx + available.y * 0.5f).coerceIn(0f, maxPullPx)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPullPx >= triggerPullPx && !currentRefreshing) {
                    vm.refresh(currentSessionId, currentActiveBucket)
                }
                isPulling = false
                rawPullPx = 0f
                return Velocity.Zero
            }
        }
    }

    val animatedPullPxState = animateFloatAsState(
        targetValue = when {
            isPulling -> rawPullPx
            refreshing -> refreshingHoldPx
            else -> 0f
        },
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
        label = "homePullRefresh",
    )

    val fixedGridTopPadding = statusTop + 60.dp + 54.dp

    val statePhase = when (state) {
        is HomeUiState.Loading -> 0
        is HomeUiState.Error -> 1
        is HomeUiState.Content -> 2
    }

    Box(Modifier.fillMaxSize()) {
        Crossfade(
            targetState = statePhase,
            animationSpec = tween(200),
            label = "homeUiState",
        ) { phase ->
            when (phase) {
                0 -> WaterfallSkeleton(
                    topPadding = fixedGridTopPadding,
                    bottomPadding = navBottom + 104.dp,
                )

                1 -> ErrorState(
                    message = (state as? HomeUiState.Error)?.message ?: "",
                    backdrop = refreshBackdrop,
                ) { vm.refresh(sessionId) }

                else -> {
                    val current = state as? HomeUiState.Content ?: return@Crossfade
                    val pagerState = rememberPagerState(initialPage = section, pageCount = { HOME_SECTION_COUNT })
                    var animatingTo by remember { mutableStateOf<Int?>(null) }
                    LaunchedEffect(section) {
                        if (pagerState.currentPage != section || pagerState.currentPageOffsetFraction != 0f) {
                            animatingTo = section
                            try {
                                pagerState.animateScrollToPage(section)
                            } finally {
                                animatingTo = null
                            }
                        }
                    }
                    LaunchedEffect(pagerState) {
                        snapshotFlow { Triple(pagerState.currentPage, pagerState.isScrollInProgress, animatingTo) }
                            .distinctUntilChanged()
                            .collect { (page, scrolling, target) ->
                                if (target != null) {
                                    if (!scrolling && page == target) {
                                        animatingTo = null
                                    }
                                } else if (tabState.section != page) {
                                    tabState.section = page
                                }
                            }
                    }
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .nestedScroll(pullConnection),
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 0,
                                modifier = Modifier.fillMaxSize(),
                            ) { selectedSection ->
                                val bucket = tabState.bucketFor(activeCategory, selectedSection, allowR18)
                                val waterfallQuality = settingsState.waterfallQuality
                                val listQuality = settingsState.listQuality
                                val isListLayout = settingsState.homeLayoutFor(activeCategory) == HomeDisplayLayout.LIST
                                val needsLogin = sessionId == null &&
                                    (selectedSection == HOME_SECTION_DYNAMICS || selectedSection == HOME_SECTION_BOOKMARKS)

                                val visible = remember(
                                    bucket,
                                    current.feed,
                                    buckets[bucket],
                                    contentFilter,
                                    bookmarkedIllusts,
                                    bookmarkedNovels,
                                    needsLogin,
                                ) {
                                    if (needsLogin) {
                                        emptyList()
                                    } else {
                                        resolveHomeBucketItems(bucket, current.feed, buckets)
                                            .filterNot { item ->
                                                val removedBookmark = bucket is HomeBucketKey.Bookmarks &&
                                                    if (item.category == SearchCategory.NOVEL) {
                                                        bookmarkedNovels[item.id] == false
                                                    } else {
                                                        bookmarkedIllusts[item.id] == false
                                                    }
                                                val hideByFilter = if (bucket is HomeBucketKey.Bookmarks) {
                                                    contentFilter.shouldHide(item.xRestrict, item.aiType)
                                                } else {
                                                    contentFilter.shouldHide(item.xRestrict, item.aiType, item.tags)
                                                }
                                                removedBookmark || hideByFilter
                                            }
                                    }
                                }

                                val isLoadingMore = bucket in loadingMore
                                val hasLoadError = bucket in loadMoreErrors
                                val isEnd = bucket in endReached
                                val initialError = bucketErrors[bucket]
                                val gridState = tabState.gridStateFor(activeCategory, selectedSection)
                                val pageOverscroll = rememberCouiOverscrollEffect()
                                val appContext = LocalContext.current

                                val latestVisible by rememberUpdatedState(visible)
                                LaunchedEffect(gridState, bucket, waterfallQuality, listQuality, isListLayout) {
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
                                            delay(100L)
                                            if (enqueuedUrls.size > 240) enqueuedUrls.clear()
                                            val start = lastIndex.coerceAtLeast(0)
                                            val end = (lastIndex + 7).coerceAtMost(list.size)
                                            if (start >= end) return@collectLatest
                                            val loader = appContext.imageLoader
                                            val activeQuality = if (isListLayout) listQuality else waterfallQuality
                                            val maxDecode = if (isListLayout) {
                                                listMaxDecodeSizePx(listQuality)
                                            } else {
                                                waterfallMaxDecodeSizePx(waterfallQuality)
                                            }
                                            for (i in start until end) {
                                                val item = list[i]
                                                if (item.thumbUrl.isBlank() && item.fullUrl.isBlank()) continue
                                                val url = if (isListLayout) {
                                                    resolveListThumbUrl(item.thumbUrl.ifBlank { item.fullUrl }, listQuality)
                                                } else {
                                                    resolveWaterfallThumbUrl(item.thumbUrl, item.fullUrl, waterfallQuality)
                                                }
                                                if (url.isBlank() || !enqueuedUrls.add(url)) continue
                                                val reqBuilder = ImageRequest.Builder(appContext)
                                                    .data(url)
                                                    .allowRgb565(activeQuality != ImageQuality.ORIGINAL)
                                                    .precision(Precision.INEXACT)
                                                if (maxDecode > 0) reqBuilder.size(Size(maxDecode, maxDecode))
                                                val disposable = loader.enqueue(reqBuilder.build())
                                                activePreloads.addLast(i to disposable)
                                            }
                                        }
                                }

                                LaunchedEffect(gridState, bucket, isLoadingMore, isEnd, hasLoadError, needsLogin) {
                                    if (needsLogin || isEnd || isLoadingMore || hasLoadError) return@LaunchedEffect
                                    snapshotFlow {
                                        val info = gridState.layoutInfo
                                        val total = info.totalItemsCount
                                        val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                                        total > 0 && lastVisible >= total - 16
                                    }
                                        .distinctUntilChanged()
                                        .filter { it }
                                        .collect {
                                            vm.loadMore(bucket, sessionId)
                                        }
                                }

                                val columns = rememberAdaptiveGridColumns()
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Fixed(columns),
                                    state = gridState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .overscroll(pageOverscroll),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = (fixedGridTopPadding - 10.dp).coerceAtLeast(0.dp),
                                        bottom = navBottom + 104.dp,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalItemSpacing = 12.dp,
                                ) {
                                    // Permanent index-0 anchor so LazyVerticalStaggeredGrid always reports stable top bounds.
                                    item(span = StaggeredGridItemSpan.FullLine, key = "home-top-anchor-${bucket}") {
                                        Spacer(Modifier.fillMaxWidth().height(1.dp))
                                    }

                                    // Section-specific sub-filter strip (ranking modes / dynamics visibility / bookmark visibility).
                                    // Bleeds edge-to-edge past the grid's 16.dp horizontal padding so scrolled pills never clip mid-label.
                                    when (selectedSection) {
                                        HOME_SECTION_RANKING -> {
                                            val modes = RankingMode.modesFor(activeCategory, includeR18 = allowR18)
                                            val currentMode = tabState.rankingModeFor(activeCategory, allowR18)
                                            item(span = StaggeredGridItemSpan.FullLine, key = "ranking-modes-${activeCategory.name}") {
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .fullBleedHorizontal(16.dp),
                                                ) {
                                                    items(modes, key = { it.name }) { mode ->
                                                        HomeSubFilterChip(
                                                            text = stringResource(rankingModeLabelRes(mode)),
                                                            selected = mode == currentMode,
                                                            dark = dark,
                                                            onClick = {
                                                                if (mode != currentMode) {
                                                                    tabState.setRankingMode(activeCategory, mode)
                                                                    settings.setHomeRankingMode(activeCategory, mode)
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        HOME_SECTION_DYNAMICS -> if (!needsLogin) {
                                            val currentRestrict = tabState.followingRestrict
                                            item(span = StaggeredGridItemSpan.FullLine, key = "dynamics-restrict-${activeCategory.name}") {
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .fullBleedHorizontal(16.dp),
                                                ) {
                                                    items(FollowingRestrict.entries, key = { it.name }) { restrict ->
                                                        HomeSubFilterChip(
                                                            text = stringResource(followingRestrictLabelRes(restrict)),
                                                            selected = restrict == currentRestrict,
                                                            dark = dark,
                                                            onClick = {
                                                                if (restrict != currentRestrict) {
                                                                    tabState.followingRestrict = restrict
                                                                    settings.setHomeFollowingRestrict(restrict)
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        HOME_SECTION_BOOKMARKS -> if (!needsLogin) {
                                            val isPrivate = tabState.bookmarkPrivate
                                            item(span = StaggeredGridItemSpan.FullLine, key = "bookmarks-vis-${activeCategory.name}") {
                                                LazyRow(
                                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .fullBleedHorizontal(16.dp),
                                                ) {
                                                    item(key = "public") {
                                                        HomeSubFilterChip(
                                                            text = stringResource(R.string.bookmarks_visibility_public),
                                                            selected = !isPrivate,
                                                            dark = dark,
                                                            onClick = {
                                                                if (isPrivate) {
                                                                    tabState.bookmarkPrivate = false
                                                                    settings.setHomeBookmarkPrivate(false)
                                                                }
                                                            },
                                                        )
                                                    }
                                                    item(key = "private") {
                                                        HomeSubFilterChip(
                                                            text = stringResource(R.string.bookmarks_visibility_private),
                                                            selected = isPrivate,
                                                            dark = dark,
                                                            onClick = {
                                                                if (!isPrivate) {
                                                                    tabState.bookmarkPrivate = true
                                                                    settings.setHomeBookmarkPrivate(true)
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Logged-out fallback notice on Recommend / Ranking.
                                    if (!needsLogin && (sessionId == null || current.feed.isFallback) &&
                                        selectedSection == HOME_SECTION_RECOMMEND
                                    ) {
                                        item(span = StaggeredGridItemSpan.FullLine, key = "login-hint") {
                                            CenteredReadableBox {
                                                Group {
                                                    Item(
                                                        summary = {
                                                            Text(
                                                                text = stringResource(R.string.home_login_hint_summary),
                                                                kind = CouiTextKind.ItemSummary,
                                                                color = colors.summary,
                                                            )
                                                        },
                                                        onClick = onLogin,
                                                    ) {
                                                        Text(
                                                            text = stringResource(R.string.home_login_hint),
                                                            kind = CouiTextKind.ItemTitle,
                                                            color = colors.title,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Pixivision editorial features on Illust/Manga Recommend (like PixEz's Spotlight).
                                    if (selectedSection == HOME_SECTION_RECOMMEND &&
                                        activeCategory != SearchCategory.NOVEL &&
                                        current.feed.pixivision.isNotEmpty()
                                    ) {
                                        item(span = StaggeredGridItemSpan.FullLine, key = "pixivision-header") {
                                            SectionHeader(text = stringResource(R.string.home_section_pixivision))
                                        }
                                        item(span = StaggeredGridItemSpan.FullLine, key = "pixivision-row") {
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .fullBleedHorizontal(16.dp),
                                            ) {
                                                items(current.feed.pixivision, key = { it.id }) { feature ->
                                                    PixivisionCard(
                                                        item = feature,
                                                        onClick = { onOpenPixivision(feature.id) },
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (needsLogin) {
                                        item(span = StaggeredGridItemSpan.FullLine, key = "needs-login-$selectedSection") {
                                            LoginRequiredPrompt(
                                                message = stringResource(
                                                    if (selectedSection == HOME_SECTION_BOOKMARKS) {
                                                        R.string.home_bookmarks_login_hint
                                                    } else {
                                                        R.string.home_dynamics_login_hint
                                                    },
                                                ),
                                                backdrop = staticBackdrop,
                                                onLogin = onLogin,
                                            )
                                        }
                                    } else if (visible.isEmpty() && !isLoadingMore) {
                                        item(span = StaggeredGridItemSpan.FullLine, key = "empty-$bucket") {
                                            if (initialError != null) {
                                                RetryErrorState(
                                                    error = initialError,
                                                    onRetry = { vm.ensureBucketLoaded(bucket, sessionId, forceRetry = true) },
                                                    backdrop = refreshBackdrop,
                                                    fillScreen = false,
                                                )
                                            } else {
                                                Column(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 40.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    Text(
                                                        text = stringResource(
                                                            when {
                                                                selectedSection == HOME_SECTION_BOOKMARKS && tabState.bookmarkPrivate ->
                                                                    R.string.bookmarks_private_empty
                                                                selectedSection == HOME_SECTION_BOOKMARKS ->
                                                                    R.string.bookmarks_cloud_empty
                                                                selectedSection == HOME_SECTION_DYNAMICS && activeCategory == SearchCategory.NOVEL ->
                                                                    R.string.home_novel_follow_empty
                                                                else -> R.string.home_category_empty
                                                            },
                                                        ),
                                                        kind = CouiTextKind.ItemSummary,
                                                        color = colors.summary,
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        items(
                                            items = visible,
                                            key = { "${bucket}-${it.category.name}-${it.id}" },
                                            span = {
                                                if (isListLayout) StaggeredGridItemSpan.FullLine
                                                else StaggeredGridItemSpan.SingleLane
                                            },
                                            contentType = {
                                                when {
                                                    isListLayout && it.category == SearchCategory.NOVEL -> "novel_list"
                                                    isListLayout -> "artwork_list"
                                                    it.category == SearchCategory.NOVEL -> "novel"
                                                    else -> "artwork"
                                                }
                                            },
                                        ) { item ->
                                            val fallbackLiked = item.isBookmarked || bucket is HomeBucketKey.Bookmarks
                                            val liked = resolveCardLiked(
                                                item = item,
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
                                            val handleToggleLike: () -> Unit = {
                                                if (sessionId == null || engagement == null) {
                                                    onLogin()
                                                } else {
                                                    engagement.toggleBookmark(
                                                        entry = item.toFavoriteEntry(),
                                                        fallbackBookmarked = fallbackLiked,
                                                    )
                                                }
                                            }
                                            val maskBlocked = bucket is HomeBucketKey.Bookmarks
                                            if (isListLayout) {
                                                CenteredReadableBox {
                                                    ArtworkListCard(
                                                        item = item,
                                                        contentFilter = contentFilter,
                                                        maskBlockedTags = maskBlocked,
                                                        listQuality = listQuality,
                                                        colors = colors,
                                                        dark = dark,
                                                        cardIndication = listCardIndication,
                                                        titleStyle = cardTitleStyle,
                                                        summaryStyle = cardSummaryStyle,
                                                        accentSummaryStyle = cardAccentSummaryStyle,
                                                        isLiked = liked,
                                                        likeCount = likeCount,
                                                        onToggleLike = handleToggleLike,
                                                        onClick = { onOpenWork(item) },
                                                    )
                                                }
                                            } else {
                                                ArtworkCard(
                                                    item = item,
                                                    contentFilter = contentFilter,
                                                    maskBlockedTags = maskBlocked,
                                                    imageQuality = waterfallQuality,
                                                    colors = colors,
                                                    dark = dark,
                                                    cardIndication = cardIndication,
                                                    titleStyle = cardTitleStyle,
                                                    summaryStyle = cardSummaryStyle,
                                                    accentSummaryStyle = cardAccentSummaryStyle,
                                                    backdrop = staticBackdrop,
                                                    isLiked = liked,
                                                    textMeasurer = cardTextMeasurer,
                                                    onToggleLike = handleToggleLike,
                                                    onClick = { onOpenWork(item) },
                                                )
                                            }
                                        }
                                    }

                                    if (!needsLogin) {
                                        item(span = StaggeredGridItemSpan.FullLine, key = "footer-$bucket") {
                                            if (hasLoadError) {
                                                RetryErrorState(
                                                    error = loadMoreErrorMessages[bucket],
                                                    onRetry = {
                                                        vm.loadMore(bucket, sessionId, retryFromError = true)
                                                    },
                                                    backdrop = staticBackdrop,
                                                    fillScreen = false,
                                                )
                                            } else {
                                                Box(
                                                    Modifier
                                                        .fillMaxWidth()
                                                        .height(44.dp),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        text = when {
                                                            isLoadingMore -> stringResource(R.string.search_loading)
                                                            isEnd && visible.isNotEmpty() -> stringResource(R.string.search_end)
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

                        HomePullRefreshPill(
                            animatedPullPxState = animatedPullPxState,
                            refreshing = refreshing,
                            rawPullPx = rawPullPx,
                            triggerPullPx = triggerPullPx,
                            fixedGridTopPadding = fixedGridTopPadding,
                            refreshBackdrop = refreshBackdrop,
                            dark = dark,
                            titleColor = colors.title,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                        if (!refreshing && pendingRefreshFeed != null && section == HOME_SECTION_RECOMMEND) {
                            GlowSurface(
                                backdrop = refreshBackdrop,
                                dark = dark,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = statusTop + 60.dp + 8.dp)
                                    .height(34.dp),
                                shape = CouiCapsuleShape,
                                cornerWeight = 1f,
                                whiteMaterial = true,
                                staticSurface = true,
                                foregroundComposition = true,
                                onClick = {
                                    scope.launch {
                                        tabState.gridStateFor(activeCategory, HOME_SECTION_RECOMMEND).scrollToItem(0)
                                        vm.applyPendingRefresh()
                                    }
                                },
                            ) {
                                BasicText(
                                    text = stringResource(R.string.home_new_recommendations),
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    style = TextStyle(
                                        color = colors.accent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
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
private fun LoginRequiredPrompt(
    message: String,
    backdrop: CouiBackdrop,
    onLogin: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    CenteredReadableBox {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = message,
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(
                text = stringResource(R.string.login_title),
                onClick = onLogin,
                backdrop = backdrop,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}

@Composable
private fun HomeOverlayHeader(
    appTitle: String,
    collapsed: Boolean,
    statusTop: Dp,
    category: SearchCategory,
    categoryIndex: Int,
    onCategorySelected: (Int) -> Unit,
    section: Int,
    onSectionSelected: (Int) -> Unit,
    backdrop: CouiBackdrop,
    leftHanded: Boolean,
) {
    val colors = CouiPageDefaults.themeColors()
    val dark = CouiTheme.isDark
    val density = LocalDensity.current
    val collapseProgressState = animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
        label = "homeHeaderCollapse",
    )
    val titleStyle = remember(colors.title) {
        TextStyle(
            color = colors.title,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
    val categoryLabels = listOf(
        stringResource(R.string.filter_illust),
        stringResource(R.string.filter_manga),
        stringResource(R.string.filter_novel),
    )
    val categoryMenuItems = listOf(
        CouiMenuItem(0, categoryLabels[0], selected = categoryIndex == 0),
        CouiMenuItem(1, categoryLabels[1], selected = categoryIndex == 1),
        CouiMenuItem(2, categoryLabels[2], selected = categoryIndex == 2),
    )
    val activeCategoryIcon = when (category) {
        SearchCategory.ILLUST -> CouiIcons.Filled.Photo
        SearchCategory.MANGA -> CouiIcons.Filled.Album
        SearchCategory.NOVEL -> CouiIcons.Filled.BookOpen
    }

    val textMeasurer = rememberTextMeasurer()
    val titleWidthDp = remember(appTitle, titleStyle, density) {
        with(density) { textMeasurer.measure(appTitle, titleStyle).size.width.toDp() }
    }
    val topRowHeight = 60.dp
    val collapsedBarHeight = 56.dp
    val sectionBaseTopPx = with(density) { (statusTop + topRowHeight + 2.dp).roundToPx() }
    val sectionCollapsedTopPx = with(density) { (statusTop + 8.dp).roundToPx() }
    val sectionShiftYPx = (sectionCollapsedTopPx - sectionBaseTopPx).toFloat()
    val topRowShiftYPx = with(density) { (-topRowHeight).toPx() }
    val sidePadPx = with(density) { 16.dp.roundToPx() }
    val collapsedBtnSpacePx = with(density) { (16.dp + 40.dp + 8.dp).roundToPx() }
    val switcherMaxWidthPx = with(density) { AdaptiveTokens.SwitcherMaxWidth.roundToPx() }

    var menuOpen by remember { mutableStateOf(false) }
    val collapsedProgress = collapseProgressState.value.coerceIn(0f, 1f)

    Box(Modifier.fillMaxWidth()) {
        // Frosted top backdrop that activates on scroll.
        HomeTopBarBackdrop(
            backdrop = backdrop,
            alphaState = collapseProgressState,
            gradientColor = colors.background,
            modifier = Modifier
                .fillMaxWidth()
                .height(statusTop + collapsedBarHeight)
                .pointerInput(Unit) {},
        )

        // Row 1 (expanded): Brand title + single-select category switcher (插画 | 漫画 | 小说).
        if (collapsedProgress < 0.92f) {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .padding(top = statusTop)
                    .height(topRowHeight)
                    .padding(start = 20.dp, end = 16.dp)
                    .graphicsLayer {
                        val p = collapseProgressState.value.coerceIn(0f, 1f)
                        alpha = (1f - p * 1.4f).coerceIn(0f, 1f)
                        translationY = topRowShiftYPx * p
                    },
            ) {
                val switcherMaxW = (maxWidth - titleWidthDp - 16.dp).coerceAtLeast(160.dp)
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = appTitle,
                        style = titleStyle,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Spacer(Modifier.weight(1f))
                    FloatingSegmentedControl(
                        labels = categoryLabels,
                        selectedIndex = categoryIndex,
                        onSelected = onCategorySelected,
                        backdrop = backdrop,
                        dark = dark,
                        maxWidth = switcherMaxW,
                    )
                }
            }
        }

        // Tier 2 -> collapses smoothly into the top bar: Sole primary COUI SegmentedControl (推荐 | 排行 | 动态 | 收藏).
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val p = collapseProgressState.value.coerceIn(0f, 1f)
                    val startPx = if (leftHanded) {
                        (sidePadPx + (collapsedBtnSpacePx - sidePadPx) * p).toInt()
                    } else {
                        sidePadPx
                    }
                    val endPx = if (leftHanded) {
                        sidePadPx
                    } else {
                        (sidePadPx + (collapsedBtnSpacePx - sidePadPx) * p).toInt()
                    }
                    val availableW = (constraints.maxWidth - startPx - endPx).coerceAtLeast(0)
                    val childW = availableW.coerceAtMost(switcherMaxWidthPx)
                    val placeable = measurable.measure(constraints.copy(minWidth = childW, maxWidth = childW))
                    val offsetX = startPx + (availableW - placeable.width) / 2
                    layout(constraints.maxWidth, sectionBaseTopPx + placeable.height) {
                        placeable.placeRelative(offsetX, sectionBaseTopPx)
                    }
                }
                .graphicsLayer {
                    val p = collapseProgressState.value.coerceIn(0f, 1f)
                    translationY = sectionShiftYPx * p
                },
        ) {
            SectionSegmentedControl(
                selected = section,
                onSelected = onSectionSelected,
                backdrop = backdrop,
                fillWidth = true,
            )
        }

        // Collapsed-state quick category menu button so users can switch 插画/漫画/小说 from any scroll depth.
        if (collapsedProgress > 0.05f || menuOpen) {
            Box(
                Modifier
                    .align(if (leftHanded) Alignment.TopStart else Alignment.TopEnd)
                    .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp)
                    .graphicsLayer {
                        val a = ((collapsedProgress - 0.15f) / 0.85f).coerceIn(0f, 1f)
                        alpha = if (menuOpen) 1f else a
                        val s = 0.85f + 0.15f * alpha
                        scaleX = s
                        scaleY = s
                    },
            ) {
                CircleTopBarButton(
                    icon = activeCategoryIcon,
                    contentDescription = stringResource(R.string.search_menu_category_header),
                    onClick = { menuOpen = true },
                    backdrop = backdrop,
                    dark = dark,
                    blurRadius = 0f,
                    whiteMaterial = false,
                    segmentMaterial = true,
                    staticSurface = false,
                )
                Menu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    showSelectionCheckmark = true,
                    headerText = stringResource(R.string.search_menu_category_header),
                    headerTextAlign = TextAlign.Start,
                    modifier = Modifier.widthIn(min = 168.dp),
                    offset = DpOffset(0.dp, 8.dp),
                    items = categoryMenuItems,
                    onItemClick = { item ->
                        menuOpen = false
                        onCategorySelected(item.value)
                    },
                )
            }
        }
    }
}

/**
 * Expands a FullLine child inside a horizontally padded [LazyVerticalStaggeredGrid]
 * to full screen width so horizontal [LazyRow] strips scroll edge-to-edge without
 * hard-clipping items or shadows at the grid's 16.dp content padding boundary.
 */
private fun Modifier.fullBleedHorizontal(horizontalPadding: Dp): Modifier = layout { measurable, constraints ->
    val bleedPx = horizontalPadding.roundToPx()
    val expandedWidth = constraints.maxWidth + bleedPx * 2
    val placeable = measurable.measure(
        constraints.copy(minWidth = expandedWidth, maxWidth = expandedWidth),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.placeRelative(-bleedPx, 0)
    }
}

/**
 * Tier-3 subordinate filter pill (ranking modes / dynamics restrict / bookmark visibility).
 *
 * Intentionally flat and low-weight (soft tinted accent active state, no heavy drop shadow)
 * so visual hierarchy stays cleanly ordered: Category Tabs > Section SegmentedControl > Sub-filters.
 */
@Composable
private fun HomeSubFilterChip(
    text: String,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> colors.accent.copy(alpha = if (dark) 0.22f else 0.12f)
            else -> colors.card.copy(alpha = if (dark) 0.72f else 0.85f)
        },
        animationSpec = tween(160),
        label = "subChipBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> colors.accent.copy(alpha = if (dark) 0.36f else 0.22f)
            else -> colors.title.copy(alpha = if (dark) 0.08f else 0.06f)
        },
        animationSpec = tween(160),
        label = "subChipBorder",
    )
    val labelColor by animateColorAsState(
        targetValue = when {
            selected -> if (dark) Color(0xFF66B3FF) else Color(0xFF0066CC)
            else -> colors.title.copy(alpha = 0.72f)
        },
        animationSpec = tween(160),
        label = "subChipText",
    )
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(CouiCapsuleShape)
            .background(bgColor, CouiCapsuleShape)
            .border(width = 0.5.dp, color = borderColor, shape = CouiCapsuleShape)
            .couiButtonFeedback(dark, interaction, true)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = labelColor,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
        )
    }
}

@Composable
private fun HomeTopBarBackdrop(
    backdrop: CouiBackdrop,
    alphaState: State<Float>,
    gradientColor: Color,
    modifier: Modifier = Modifier,
) {
    val visible by remember(alphaState) { derivedStateOf { alphaState.value > 0.001f } }
    if (!visible) return
    TopAppBarSurface(
        modifier = modifier.graphicsLayer {
            alpha = alphaState.value.coerceIn(0f, 1f)
        },
        backdrop = backdrop,
        backgroundAlpha = 1f,
        gradientColor = gradientColor,
    ) {
        Spacer(Modifier.fillMaxSize())
    }
}

@Composable
private fun HomePullRefreshPill(
    animatedPullPxState: State<Float>,
    refreshing: Boolean,
    rawPullPx: Float,
    triggerPullPx: Float,
    fixedGridTopPadding: Dp,
    refreshBackdrop: CouiBackdrop,
    dark: Boolean,
    titleColor: Color,
    modifier: Modifier = Modifier,
) {
    val visible by remember(animatedPullPxState, refreshing) {
        derivedStateOf { animatedPullPxState.value > 4f || refreshing }
    }
    if (!visible) return
    val density = LocalDensity.current
    val animatedPullPx = animatedPullPxState.value
    val pullAlpha = (animatedPullPx / (triggerPullPx * 0.6f)).coerceIn(0f, 1f)
    val pullTop = fixedGridTopPadding + with(density) { (animatedPullPx * 0.65f).toDp() }
    val pullLabel = when {
        refreshing -> stringResource(R.string.home_refreshing)
        rawPullPx >= triggerPullPx -> stringResource(R.string.home_release_refresh)
        else -> stringResource(R.string.home_pull_refresh)
    }
    GlowSurface(
        backdrop = refreshBackdrop,
        dark = dark,
        modifier = modifier
            .padding(top = pullTop)
            .alpha(pullAlpha)
            .height(34.dp),
        shape = CouiCapsuleShape,
        cornerWeight = 1f,
        whiteMaterial = true,
        interactive = false,
        foregroundComposition = true,
    ) {
        BasicText(
            text = pullLabel,
            modifier = Modifier.padding(horizontal = 16.dp),
            style = TextStyle(
                color = titleColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = CouiPageDefaults.themeColors()
    BasicText(
        text = text,
        modifier = modifier.padding(vertical = 2.dp),
        style = TextStyle(
            color = colors.title,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        ),
    )
}

private val PixivisionCardShape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
private val PixivisionBadgeShape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)

@Composable
private fun PixivisionCard(
    item: PixivisionSummary,
    onClick: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val interaction = remember { MutableInteractionSource() }
    val cardIndication = rememberCardPressIndication(PixivisionCardShape, dark)
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .width(236.dp)
            .clip(PixivisionCardShape)
            .background(colors.card, PixivisionCardShape)
            .clickable(
                interactionSource = interaction,
                indication = cardIndication,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.75f),
        ) {
            RetryableImage(
                url = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                placeholderColor = colors.background.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxSize(),
            )
            if (item.category.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(
                            colors.accent.copy(alpha = 0.9f),
                            PixivisionBadgeShape,
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    BasicText(
                        text = item.category,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(
                text = item.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    color = colors.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                ),
            )
        }
    }
}

@Composable
private fun SectionSegmentedControl(
    selected: Int,
    onSelected: (Int) -> Unit,
    backdrop: CouiBackdrop,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
) {
    val labels = listOf(
        stringResource(R.string.home_section_recommend),
        stringResource(R.string.home_section_ranking_short),
        stringResource(R.string.home_section_dynamics),
        stringResource(R.string.home_section_bookmarks),
    )
    val controlModifier = if (fillWidth) {
        modifier.fillMaxWidth()
    } else {
        modifier.width(rememberAdaptiveSegmentedControlWidth(labels))
    }
    SegmentedControl(
        modifier = controlModifier,
        labels = labels,
        selectedIndex = selected,
        onSelected = onSelected,
        backdrop = backdrop,
    )
}

@Composable
private fun ErrorState(
    message: String,
    backdrop: CouiBackdrop? = null,
    onRetry: () -> Unit,
) {
    RetryErrorState(
        error = message,
        onRetry = onRetry,
        backdrop = backdrop,
    )
}

private fun rankingModeLabelRes(mode: RankingMode): Int = when (mode) {
    RankingMode.DAILY -> R.string.ranking_daily
    RankingMode.WEEKLY -> R.string.ranking_weekly
    RankingMode.MONTHLY -> R.string.ranking_monthly
    RankingMode.MALE -> R.string.ranking_male
    RankingMode.FEMALE -> R.string.ranking_female
    RankingMode.ORIGINAL -> R.string.ranking_original
    RankingMode.ROOKIE -> R.string.ranking_rookie
    RankingMode.AI -> R.string.ranking_ai
    RankingMode.DAILY_R18 -> R.string.ranking_daily_r18
    RankingMode.WEEKLY_R18 -> R.string.ranking_weekly_r18
}

private fun followingRestrictLabelRes(restrict: FollowingRestrict): Int = when (restrict) {
    FollowingRestrict.ALL -> R.string.home_follow_all
    FollowingRestrict.PUBLIC -> R.string.home_follow_public
    FollowingRestrict.PRIVATE -> R.string.home_follow_private
}
