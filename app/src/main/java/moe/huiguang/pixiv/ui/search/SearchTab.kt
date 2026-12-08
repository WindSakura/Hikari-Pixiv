package moe.huiguang.pixiv.ui.search

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.LayerOutsets
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.drawCouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.TopAppBarSurface
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.SearchHistoryEntry
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.TrendingTagItem
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.GlowChip
import moe.huiguang.pixiv.design.components.GlowSurface
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.RetryableImage
import moe.huiguang.pixiv.design.components.TagButton
import moe.huiguang.pixiv.design.components.formatThrowableMarker
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.design.components.rememberCardPressIndication
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.design.shape.CachedCouiShape
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop

private const val COLLAPSED_SEARCH_HISTORY_COUNT = 12
private val TrendingTagCardShape = CachedCouiShape(14.dp, 3f)

@Stable
class SearchTabState internal constructor(
    val scrollState: LazyListState,
    private val queryState: MutableState<String>,
    private val searchingState: MutableState<Boolean>,
    private val modeKeyState: MutableState<String>,
    private val confirmClearState: MutableState<Boolean>,
    private val refreshTickState: MutableIntState,
    private val trendingTagsState: MutableState<List<TrendingTagItem>>,
    private val trendingLoadingState: MutableState<Boolean>,
    private val trendingErrorState: MutableState<String?>,
    private val trendingLoadedKeyState: MutableState<String?>,
) {
    var query: String
        get() = queryState.value
        set(value) { queryState.value = value }
    var searching: Boolean
        get() = searchingState.value
        set(value) { searchingState.value = value }
    var modeKey: String
        get() = modeKeyState.value
        set(value) { modeKeyState.value = value }
    var confirmClear: Boolean
        get() = confirmClearState.value
        set(value) { confirmClearState.value = value }
    var refreshTick: Int
        get() = refreshTickState.intValue
        set(value) { refreshTickState.intValue = value }
    var trendingTags: List<TrendingTagItem>
        get() = trendingTagsState.value
        set(value) { trendingTagsState.value = value }
    var trendingLoading: Boolean
        get() = trendingLoadingState.value
        set(value) { trendingLoadingState.value = value }
    var trendingError: String?
        get() = trendingErrorState.value
        set(value) { trendingErrorState.value = value }
    var trendingLoadedKey: String?
        get() = trendingLoadedKeyState.value
        set(value) { trendingLoadedKeyState.value = value }
}

@Composable
fun rememberSearchTabState(settings: SettingsStore? = null): SearchTabState {
    val scrollState = rememberLazyListState()
    val queryState = rememberSaveable { mutableStateOf("") }
    val searchingState = rememberSaveable { mutableStateOf(false) }
    val modeKeyState = rememberSaveable { mutableStateOf("keyword") }
    val confirmClearState = remember { mutableStateOf(false) }
    val refreshTickState = remember { mutableIntStateOf(0) }
    val trendingTagsState = remember { mutableStateOf<List<TrendingTagItem>>(emptyList()) }
    val trendingLoadingState = remember { mutableStateOf(false) }
    val trendingErrorState = remember { mutableStateOf<String?>(null) }
    val trendingLoadedKeyState = remember { mutableStateOf<String?>(null) }
    return remember(scrollState, settings) {
        SearchTabState(
            scrollState = scrollState,
            queryState = queryState,
            searchingState = searchingState,
            modeKeyState = modeKeyState,
            confirmClearState = confirmClearState,
            refreshTickState = refreshTickState,
            trendingTagsState = trendingTagsState,
            trendingLoadingState = trendingLoadingState,
            trendingErrorState = trendingErrorState,
            trendingLoadedKeyState = trendingLoadedKeyState,
        )
    }
}

/**
 * Search overlay chrome: uses the exact Home top-row title geometry (`30.sp` -> `20.sp`
 * GPU scale inside `64.dp`, `20.dp` horizontal padding), keeps the right `(⋮)` action button
 * pinned at top on scroll while shrinking the docked [SearchBar] horizontally to make room for it,
 * and smoothly expands [SearchBar] to full width with COUI's sticky cancel capsule when searching.
 */
@Composable
fun SearchTopBar(
    tabState: SearchTabState,
    hasSearchHistory: Boolean,
    backdrop: CouiBackdrop,
    staticBackdrop: CouiBackdrop = backdrop,
    statusTop: Dp,
    onSubmit: (String, SearchMode) -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val effectDark = isDarkBackdrop(colors.background)
    val density = LocalDensity.current
    var menuExpanded by remember { mutableStateOf(false) }
    val scrollState = tabState.scrollState
    val collapsed by remember(scrollState) {
        derivedStateOf { scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 8 }
    }
    val scrollProgress by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
        label = "searchScrollCollapse",
    )
    val searchActiveProgress by animateFloatAsState(
        targetValue = if (tabState.searching) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
        label = "searchActiveState",
    )
    val search = rememberCouiSearchBarState(tabState.searching)

    val riseProgress = maxOf(scrollProgress, searchActiveProgress).coerceIn(0f, 1f)
    val shrinkProgress = (scrollProgress * (1f - searchActiveProgress)).coerceIn(0f, 1f)
    val titleRowHeightDp = statusTop + 64.dp
    val searchBaseTopDp = titleRowHeightDp + 6.dp
    val searchShiftYDp = 6.dp - (64.dp + 6.dp)
    val expandedTotalDp = searchBaseTopDp + CouiSearchBarDefaults.height
    val collapsedTotalDp = titleRowHeightDp
    val collapseSpanDp = (expandedTotalDp - collapsedTotalDp).coerceAtLeast(0.dp)
    val searchBaseTopPx = with(density) { searchBaseTopDp.roundToPx() }
    val searchShiftYPx = with(density) { searchShiftYDp.toPx() }
    val collapsedEndReservePx = with(density) { 52.dp.roundToPx() }
    val searchMaxWidthPx = with(density) { AdaptiveTokens.SearchBarMaxWidth.roundToPx() }

    val baseTitleStyle = remember(colors.title) {
        TextStyle(
            color = colors.title,
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }

    // COUI SearchBar passes blurRadius = 0f in systemMaterial(), so supply a
    // pre-blurred backdrop matching COUI's 14.dp frosted glass blur for both the SearchBar and
    // its Cancel capsule, while keeping SearchBar outside TopAppBarSurface's LocalCouiToolbarBackdrop.
    val searchBlurPx = with(density) { 14.dp.toPx() }
    val searchBackdrop = rememberCouiBackdrop()

    Box(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = 0.001f }
                .couiBackdrop(searchBackdrop)
                .drawCouiBackdrop(
                    backdrop = backdrop,
                    shape = { RectangleShape },
                    effects = { blur(searchBlurPx, TileMode.Mirror) },
                ),
        )

        TopAppBarSurface(
            modifier = Modifier.fillMaxWidth(),
            backdrop = backdrop,
            fadeHeight = 112.dp,
            referenceBlurRadius = 16.dp,
            bottomExtension = 40.dp,
            backgroundAlpha = riseProgress,
            gradientColor = colors.background,
            dark = dark,
            topExtension = { collapseSpanDp * riseProgress },
        ) {
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(collapsedTotalDp + collapseSpanDp * (1f - riseProgress)),
            )
        }

        Layout(
            modifier = Modifier.fillMaxWidth(),
            content = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = statusTop)
                        .height(64.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = stringResource(R.string.tab_search),
                        style = baseTitleStyle,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            val s = 1f + (20f / 30f - 1f) * riseProgress
                            scaleX = s
                            scaleY = s
                            alpha = (1f - riseProgress * 1.45f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    val actionOutsets = remember { LayerOutsets(all = 48.dp) }
                    val actionAlpha = (1f - searchActiveProgress * 3.5f).coerceIn(0f, 1f)
                    val actionScale = 0.85f + 0.15f * actionAlpha
                    if (actionAlpha > 0.01f) {
                        Box(
                            Modifier
                                .graphicsLayer {
                                    alpha = actionAlpha
                                    scaleX = actionScale
                                    scaleY = actionScale
                                    outsets = actionOutsets
                                }
                                .then(if (tabState.searching) Modifier.clearAndSetSemantics {} else Modifier),
                        ) {
                            CircleTopBarButton(
                                icon = CouiIcons.Filled.More,
                                contentDescription = stringResource(R.string.action_more),
                                onClick = { menuExpanded = true },
                                backdrop = staticBackdrop,
                                dark = effectDark,
                                blurRadius = 20f,
                                staticSurface = true,
                            )
                            Menu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                                modifier = Modifier.widthIn(min = 168.dp),
                                offset = DpOffset(0.dp, 8.dp),
                                items = listOf(
                                    CouiMenuItem(
                                        value = 0,
                                        text = stringResource(R.string.search_refresh_trending),
                                    ),
                                    CouiMenuItem(
                                        value = 1,
                                        text = stringResource(R.string.search_clear_term_history),
                                        dividerBefore = true,
                                        enabled = hasSearchHistory,
                                    ),
                                ),
                                onItemClick = { item ->
                                    menuExpanded = false
                                    when (item.value) {
                                        0 -> tabState.refreshTick++
                                        1 -> tabState.confirmClear = true
                                    }
                                },
                            )
                        }
                    }
                }

                SearchBar(
                    state = search,
                    query = tabState.query,
                    onQueryChange = { tabState.query = it },
                    onExpandedChange = { expanded ->
                        tabState.searching = expanded
                        if (!expanded) tabState.query = ""
                    },
                    onSearch = {
                        val raw = tabState.query.trim()
                        if (raw.isNotEmpty()) {
                            if (raw.startsWith("#") && raw.length > 1) {
                                onSubmit(raw.removePrefix("#").trim(), SearchMode.TAG)
                            } else {
                                onSubmit(raw, SearchMode.KEYWORD)
                            }
                        }
                    },
                    placeholder = stringResource(R.string.search_placeholder),
                    cancelText = stringResource(R.string.action_cancel),
                    clearDescription = stringResource(R.string.search_clear),
                    backdrop = searchBackdrop,
                    dark = dark,
                    shadowProgress = 1f,
                )
            },
        ) { measurables, constraints ->
            val headerPlaceable = measurables[0].measure(
                constraints.copy(minHeight = 0),
            )
            val endReserve = (collapsedEndReservePx * shrinkProgress).roundToInt()
            val availableW = (constraints.maxWidth - endReserve).coerceAtLeast(0)
            val searchW = availableW.coerceAtMost(searchMaxWidthPx)
            val searchX = (availableW - searchW) / 2
            val searchPlaceable = measurables[1].measure(
                Constraints.fixedWidth(searchW),
            )
            val expandedH = searchBaseTopPx + searchPlaceable.height
            val searchY = (searchBaseTopPx + searchShiftYPx * riseProgress).roundToInt()
            val collapsedH = maxOf(headerPlaceable.height, searchY + searchPlaceable.height)
            val totalH = (expandedH + (collapsedH - expandedH) * riseProgress).roundToInt()
                .coerceAtLeast(headerPlaceable.height)
            layout(constraints.maxWidth, totalH) {
                headerPlaceable.placeRelative(0, 0)
                searchPlaceable.placeRelative(searchX, searchY)
            }
        }
    }
}

/**
 * The search tab, decoupled from work browsing history (`HistoryScreen`):
 * - docked COUI search pill & keyword/tag mode switch;
 * - dedicated search-term history chips (tap to re-run, long-press to remove, expand/clear);
 * - optional bookmarked tags shortcut section;
 * - PixEz-inspired recommended/trending tags cover grid (tap to search tag, long-press cover for artwork).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchTab(
    padding: PaddingValues,
    api: PixivApi,
    settings: SettingsStore,
    tabState: SearchTabState = rememberSearchTabState(),
    staticBackdrop: CouiBackdrop,
    scrollToTopTick: Int = 0,
    onScrollToTopFinished: () -> Unit = {},
    onSubmitSearch: (String, SearchMode) -> Unit,
    onOpenWork: (kind: String, id: String) -> Unit = { _, _ -> },
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val context = LocalContext.current
    val resources = LocalResources.current
    val windowBackdrop = rememberCouiWindowBackdrop()
    val effectDark = isDarkBackdrop(colors.background)
    val state by settings.state.collectAsState()
    val density = LocalDensity.current
    val scrollState = tabState.scrollState
    val overscroll = rememberCouiOverscrollEffect()

    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var lastDeleteQuery by rememberSaveable { mutableStateOf("") }
    if (pendingDeleteQuery != null) {
        lastDeleteQuery = pendingDeleteQuery.orEmpty()
    }

    var handledScrollToTopTick by rememberSaveable { mutableIntStateOf(scrollToTopTick) }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > handledScrollToTopTick) {
            handledScrollToTopTick = scrollToTopTick
            try {
                smoothScrollListToTop(scrollState, density.density)
            } finally {
                onScrollToTopFinished()
            }
        }
    }

    val loadKey = "${state.session?.userId.orEmpty()}|${state.contentFilter.allowR18Search}|${tabState.refreshTick}"
    var lastNotifiedRefreshTick by rememberSaveable { mutableIntStateOf(tabState.refreshTick) }
    LaunchedEffect(loadKey) {
        if (tabState.trendingLoadedKey == loadKey && tabState.trendingTags.isNotEmpty()) {
            return@LaunchedEffect
        }
        val manualRefresh = tabState.refreshTick > lastNotifiedRefreshTick
        tabState.trendingLoading = true
        tabState.trendingError = null
        try {
            val fetched = api.trendingTagItems(
                limit = 36,
                includeAdult = state.contentFilter.allowR18Search,
            )
            tabState.trendingTags = fetched
            tabState.trendingLoadedKey = loadKey
            if (manualRefresh) {
                lastNotifiedRefreshTick = tabState.refreshTick
                Toast.makeText(
                    context,
                    resources.getString(R.string.search_trending_refreshed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            tabState.trendingError = formatThrowableMarker(e)
            if (manualRefresh) {
                lastNotifiedRefreshTick = tabState.refreshTick
                Toast.makeText(
                    context,
                    resources.getString(R.string.action_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        } finally {
            tabState.trendingLoading = false
        }
    }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val activeTopMin = statusTop + 64.dp
    val defaultTop = statusTop + 64.dp + 6.dp + CouiSearchBarDefaults.height + 8.dp
    val activeProgress by animateFloatAsState(
        targetValue = if (tabState.searching) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
        label = "searchListTop",
    )
    val trendingGridAlpha by animateFloatAsState(
        targetValue = if (tabState.trendingLoading && tabState.trendingTags.isNotEmpty()) 0.55f else 1f,
        animationSpec = tween(durationMillis = 180),
        label = "trendingGridAlpha",
    )
    val listTopPadding = defaultTop - (defaultTop - activeTopMin) * activeProgress
    val imePadding = if (LocalWindowInfo.current.isWindowFocused) Modifier.imePadding() else Modifier

    val activeFilterQuery = tabState.query.trim()
    val filteredSearchHistory = remember(state.searchHistory, activeFilterQuery) {
        if (activeFilterQuery.isEmpty()) {
            state.searchHistory
        } else {
            state.searchHistory.filter { it.query.contains(activeFilterQuery, ignoreCase = true) }
        }
    }
    val visibleTrendingTags = remember(tabState.trendingTags, state.contentFilter, activeFilterQuery) {
        tabState.trendingTags.filter { item ->
            !state.contentFilter.shouldHide(item.xRestrict, item.aiType) &&
                (activeFilterQuery.isEmpty() ||
                    item.tag.contains(activeFilterQuery, ignoreCase = true) ||
                    item.translatedName.contains(activeFilterQuery, ignoreCase = true))
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding),
    ) {
        val gridColumns = ((maxWidth.coerceAtMost(AdaptiveTokens.ReadableMaxWidth) - 32.dp) / 118.dp)
            .toInt()
            .coerceIn(3, 6)
        val trendingRows = remember(visibleTrendingTags, gridColumns) {
            visibleTrendingTags.chunked(gridColumns)
        }

        LazyColumn(
            state = scrollState,
            modifier = Modifier
                .fillMaxSize()
                .then(imePadding)
                .overscroll(overscroll),
            contentPadding = PaddingValues(
                top = listTopPadding,
                bottom = navBottom + 96.dp,
            ),
        ) {
            if (filteredSearchHistory.isNotEmpty()) {
                item(key = "search-history-header") {
                    CenteredReadableBox {
                        SearchSectionHeader(
                            title = stringResource(R.string.search_history_label),
                            actionLabel = if (activeFilterQuery.isEmpty()) {
                                stringResource(R.string.action_clear)
                            } else {
                                null
                            },
                            onAction = { tabState.confirmClear = true },
                            dark = dark,
                            colors = colors,
                        )
                    }
                }

                item(key = "search-history-chips") {
                    val canCollapse = activeFilterQuery.isEmpty() &&
                        filteredSearchHistory.size > COLLAPSED_SEARCH_HISTORY_COUNT
                    val displayed = if (canCollapse && !historyExpanded) {
                        filteredSearchHistory.take(COLLAPSED_SEARCH_HISTORY_COUNT)
                    } else {
                        filteredSearchHistory
                    }
                    CenteredReadableBox {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 4.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            displayed.forEach { entry ->
                                SearchHistoryTermChip(
                                    entry = entry,
                                    backdrop = staticBackdrop,
                                    dark = effectDark,
                                    onClick = {
                                        val entryMode = if (entry.mode == "tag") {
                                            SearchMode.TAG
                                        } else {
                                            SearchMode.KEYWORD
                                        }
                                        onSubmitSearch(entry.query, entryMode)
                                    },
                                    onLongClick = {
                                        pendingDeleteQuery = entry.query
                                    },
                                )
                            }
                            if (canCollapse) {
                                GlowChip(
                                    text = if (historyExpanded) {
                                        stringResource(R.string.search_history_collapse)
                                    } else {
                                        stringResource(
                                            R.string.search_history_expand,
                                            filteredSearchHistory.size,
                                        )
                                    },
                                    onClick = { historyExpanded = !historyExpanded },
                                    backdrop = staticBackdrop,
                                    dark = effectDark,
                                    chipTabShadow = true,
                                    textColor = colors.accent,
                                )
                            }
                        }
                    }
                }
            }

            if (state.favoriteTags.isNotEmpty() && activeFilterQuery.isEmpty()) {
                item(key = "favorite-tags-header") {
                    CenteredReadableBox {
                        SearchSectionHeader(
                            title = stringResource(R.string.search_favorite_tags_label),
                            actionLabel = null,
                            onAction = {},
                            dark = dark,
                            colors = colors,
                        )
                    }
                }
                item(key = "favorite-tags-chips") {
                    CenteredReadableBox {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .padding(top = 4.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.favoriteTags.forEach { tag ->
                                TagButton(
                                    text = "#$tag",
                                    onClick = { onSubmitSearch(tag, SearchMode.TAG) },
                                    backdrop = staticBackdrop,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "trending-header") {
                CenteredReadableBox {
                    SearchSectionHeader(
                        title = stringResource(R.string.search_trending_tags_label),
                        actionLabel = stringResource(R.string.search_refresh_trending_short),
                        actionIcon = LucideThin.RotateCcw,
                        actionLoading = tabState.trendingLoading,
                        onAction = {
                            if (!tabState.trendingLoading) {
                                tabState.refreshTick++
                            }
                        },
                        dark = dark,
                        colors = colors,
                    )
                }
            }

            when {
                tabState.trendingLoading && visibleTrendingTags.isEmpty() -> {
                    items(count = 3, key = { "trend-skeleton-$it" }) {
                        CenteredReadableBox {
                            TrendingTagSkeletonRow(
                                columns = gridColumns,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                tabState.trendingError != null && visibleTrendingTags.isEmpty() -> {
                    item(key = "trend-error") {
                        CenteredReadableBox {
                            RetryErrorState(
                                error = tabState.trendingError,
                                onRetry = { tabState.refreshTick++ },
                                backdrop = staticBackdrop,
                                fillScreen = false,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                            )
                        }
                    }
                }
                trendingRows.isEmpty() -> {
                    item(key = "trend-empty") {
                        CenteredReadableBox {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (activeFilterQuery.isNotEmpty()) {
                                            R.string.search_no_matching_tags
                                        } else {
                                            R.string.search_tip
                                        },
                                    ),
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            }
                        }
                    }
                }

                else -> {
                    itemsIndexed(
                        items = trendingRows,
                        key = { index, row -> "trend-row-$index-${row.firstOrNull()?.tag.orEmpty()}" },
                        contentType = { _, _ -> "trendingTagRow" },
                    ) { _, row ->
                        CenteredReadableBox {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { alpha = trendingGridAlpha }
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { item ->
                                    TrendingTagCard(
                                        item = item,
                                        dark = dark,
                                        contentFilter = state.contentFilter,
                                        onClick = { onSubmitSearch(item.tag, SearchMode.TAG) },
                                        onLongClick = {
                                            if (item.illustId.isNotBlank()) {
                                                onOpenWork("illust", item.illustId)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(gridColumns - row.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val dialogMaterial = if (CouiDialogDefaults.isMaterialSupported() && windowBackdrop != null) {
        CouiDialogDefaults.material(dark)
    } else {
        null
    }
    val destructiveColors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive)

    Dialog(
        visible = tabState.confirmClear,
        onDismissRequest = { tabState.confirmClear = false },
        title = stringResource(R.string.search_clear_term_history),
        message = stringResource(R.string.search_clear_term_history_message),
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_clear),
            onClick = {
                settings.clearSearchHistory()
                tabState.confirmClear = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = destructiveColors,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { tabState.confirmClear = false },
        ),
    )

    Dialog(
        visible = pendingDeleteQuery != null,
        onDismissRequest = { pendingDeleteQuery = null },
        title = stringResource(R.string.search_delete_term_title),
        message = stringResource(R.string.search_delete_term_message, lastDeleteQuery),
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_confirm),
            onClick = {
                val target = pendingDeleteQuery
                pendingDeleteQuery = null
                if (target != null) {
                    settings.removeSearchHistory(target)
                }
            },
            style = CouiDialogActionStyle.Primary,
            colors = destructiveColors,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { pendingDeleteQuery = null },
        ),
    )
}

@Composable
private fun SearchSectionHeader(
    title: String,
    actionLabel: String?,
    onAction: () -> Unit,
    dark: Boolean,
    colors: com.itos.coui.layout.CouiPageColors,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    actionLoading: Boolean = false,
) {
    val actionSource = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val actionTint = if (actionLoading) colors.accent else colors.summary
    val spinAngle = if (actionLoading && actionIcon != null) {
        val transition = rememberInfiniteTransition(label = "trendingRefreshSpin")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = -360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "trendingRefreshAngle",
        ).value
    } else {
        0f
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp)
            .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            modifier = Modifier.weight(1f),
        )
        if (!actionLabel.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
                    .clip(CouiCapsuleShape)
                    .couiButtonFeedback(dark, actionSource, enabled = !actionLoading)
                    .clickable(
                        interactionSource = actionSource,
                        indication = null,
                        enabled = !actionLoading,
                        role = Role.Button,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAction()
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (actionIcon != null) {
                    Image(
                        imageVector = actionIcon,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(actionTint),
                        modifier = Modifier
                            .size(15.dp)
                            .graphicsLayer { rotationZ = spinAngle },
                    )
                }
                Text(
                    text = actionLabel,
                    kind = CouiTextKind.ItemSummary,
                    color = actionTint,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SearchHistoryTermChip(
    entry: SearchHistoryEntry,
    backdrop: CouiBackdrop,
    dark: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val label = if (entry.mode == "tag") "#${entry.query}" else entry.query
    GlowSurface(
        backdrop = backdrop,
        dark = dark,
        modifier = Modifier
            .height(32.dp)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
        shape = CouiCapsuleShape,
        cornerWeight = 1f,
        preset = SpotlightPreset.ChipTab,
        chipTabShadow = true,
        cancelSpotlightOnScroll = true,
        onClick = null,
        foregroundComposition = true,
        staticSurface = true,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = colors.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrendingTagCard(
    item: TrendingTagItem,
    dark: Boolean,
    contentFilter: ContentFilter,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CouiPageDefaults.themeColors()
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val indication = rememberCardPressIndication(TrendingTagCardShape, dark)
    val shouldBlur = contentFilter.shouldBlur(item.xRestrict, item.aiType)
    val showTranslation = item.translatedName.isNotBlank() &&
        !item.translatedName.equals(item.tag, ignoreCase = true)

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(TrendingTagCardShape)
            .background(colors.card, TrendingTagCardShape)
            .combinedClickable(
                interactionSource = interaction,
                indication = indication,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            ),
    ) {
        if (item.thumbUrl.isNotBlank()) {
            RetryableImage(
                url = item.thumbUrl,
                contentDescription = item.tag,
                contentScale = ContentScale.Crop,
                allowRgb565 = true,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (shouldBlur) Modifier.blur(18.dp) else Modifier),
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.accent.copy(alpha = if (dark) 0.24f else 0.14f)),
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.38f to Color(0x28000000),
                        1.0f to Color(0xCC000000),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = "#${item.tag}",
                style = TextStyle(
                    color = Color.White,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = if (showTranslation) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showTranslation) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = item.translatedName,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TrendingTagSkeletonRow(
    columns: Int,
    modifier: Modifier = Modifier,
) {
    val placeholder = CouiTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        repeat(columns) {
            Box(
                Modifier
                    .weight(1f)
                    .aspectRatio(1f)
                    .clip(TrendingTagCardShape)
                    .background(placeholder, TrendingTagCardShape),
            )
        }
    }
}
