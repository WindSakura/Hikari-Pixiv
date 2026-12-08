package moe.huiguang.pixiv.ui.history

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.navigation.CouiNavigationItem
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.FavoriteEntry
import moe.huiguang.pixiv.data.store.FavoriteStore
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.FloatingSegmentedControl
import moe.huiguang.pixiv.design.components.SwipeRevealRow
import moe.huiguang.pixiv.design.components.SwipeRevealState
import moe.huiguang.pixiv.design.components.TabActionBar
import moe.huiguang.pixiv.design.components.WorkRowBody
import moe.huiguang.pixiv.design.components.dismissSwipeOnOutsideTap
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.design.rememberIsLandscapeSplit
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop
import moe.huiguang.pixiv.ui.common.workMeta

internal const val HISTORY_LIKE_ALL = 0
internal const val HISTORY_LIKE_ONLY = 1
internal const val HISTORY_LIKE_NONE = 2
private const val MENU_CLEAR_HISTORY = 10

/**
 * On-device lookup history, newest first, filtered by work type across a
 * persistent 4-page [HorizontalPager]. Top-right actions provide in-history
 * title/tag search plus a Liked / Not-liked filter and clear-all menu.
 */
@Composable
fun HistoryScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpen: (HistoryEntry) -> Unit,
    favorites: FavoriteStore? = null,
    engagement: EngagementRepository? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val staticBackdrop = rememberCouiBackdrop()
    val windowBackdrop = rememberCouiWindowBackdrop()
    val scope = rememberCoroutineScope()
    val state by settings.state.collectAsState()
    val favoriteItems by favorites?.items?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val bookmarkedIllusts by engagement?.bookmarkedIllusts?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val bookmarkedNovels by engagement?.bookmarkedNovels?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }

    val favoriteKeys = remember(favoriteItems) {
        favoriteItems.mapTo(HashSet(favoriteItems.size)) { "${it.kind}-${it.id}" }
    }

    var confirmClear by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var likeFilter by rememberSaveable { mutableIntStateOf(HISTORY_LIKE_ALL) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var savedFilter by rememberSaveable { mutableIntStateOf(state.historyFilter) }
    val pagerState = rememberPagerState(initialPage = savedFilter, pageCount = { 4 })
    val filter by remember { derivedStateOf { pagerState.currentPage } }
    // Keep NavigationBar selection locked to the user's committed destination during multi-page
    // animateScrollToPage transitions so intermediate pages never flicker their selected icons.
    var selectedNavTab by rememberSaveable { mutableIntStateOf(savedFilter) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (scrolling, settled) ->
                savedFilter = settled
                if (!scrolling) {
                    selectedNavTab = settled
                    if (settled != settings.current.historyFilter) {
                        settings.setHistoryFilter(settled)
                    }
                }
            }
    }

    BackHandler(enabled = searchOpen) {
        searchQuery = ""
        searchOpen = false
    }

    fun isEntryLiked(entry: HistoryEntry): Boolean {
        if (entry.kind == HistoryEntry.KIND_AUTHOR) return false
        val override = if (entry.kind == HistoryEntry.KIND_NOVEL) {
            bookmarkedNovels[entry.pid]
        } else {
            bookmarkedIllusts[entry.pid]
        }
        return override ?: (("${entry.kind}-${entry.pid}" in favoriteKeys) || entry.isBookmarked)
    }

    fun resolveEntryLikeCount(entry: HistoryEntry): Int {
        if (entry.kind == HistoryEntry.KIND_AUTHOR || entry.bookmarkCount < 0) return -1
        val override = if (entry.kind == HistoryEntry.KIND_NOVEL) {
            bookmarkedNovels[entry.pid]
        } else {
            bookmarkedIllusts[entry.pid]
        }
        return when {
            override == null -> entry.bookmarkCount
            override && !entry.isBookmarked -> entry.bookmarkCount + 1
            !override && entry.isBookmarked -> (entry.bookmarkCount - 1).coerceAtLeast(0)
            else -> entry.bookmarkCount
        }
    }

    fun toggleEntryLike(entry: HistoryEntry, currentlyLiked: Boolean) {
        if (entry.kind == HistoryEntry.KIND_AUTHOR) return
        if (state.session == null || engagement == null) {
            Toast.makeText(
                context,
                resources.getString(R.string.bookmarks_need_login),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        engagement.toggleBookmark(
            entry = FavoriteEntry(
                id = entry.pid,
                title = entry.title,
                thumbUrl = entry.thumbUrl,
                userName = entry.userName,
                userId = entry.userId,
                kind = entry.kind,
                savedAt = System.currentTimeMillis(),
                illustType = entry.illustType,
            ),
            fallbackBookmarked = currentlyLiked,
        )
        settings.updateHistoryBookmark(
            pid = entry.pid,
            kind = entry.kind,
            bookmarked = !currentlyLiked,
        )
    }

    val swipeController = remember { SwipeRevealState() }
    val listStates = List(4) { index ->
        rememberSaveable(index, saver = LazyListState.Saver) { LazyListState() }
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isLandscapeSplit = rememberIsLandscapeSplit()
    val filterLabels = listOf(
        stringResource(R.string.filter_all),
        stringResource(R.string.filter_illust),
        stringResource(R.string.filter_manga),
        stringResource(R.string.filter_novel),
    )

    LaunchedEffect(filter, likeFilter, searchOpen) { swipeController.close() }
    val activeListState = listStates[filter]
    LaunchedEffect(activeListState.isScrollInProgress) {
        if (activeListState.isScrollInProgress) swipeController.close()
    }
    val effectDark = isDarkBackdrop(colors.background)
    var scrollTopActive by remember { mutableStateOf(false) }
    var autoScrollingToTop by remember { mutableStateOf(false) }
    val activeFirstItem by remember(filter, listStates) {
        derivedStateOf { listStates[filter].firstVisibleItemIndex }
    }
    LaunchedEffect(filter, activeFirstItem, autoScrollingToTop) {
        if (autoScrollingToTop) {
            scrollTopActive = false
            if (activeFirstItem <= 1) {
                autoScrollingToTop = false
            }
        } else if (!scrollTopActive && activeFirstItem >= 5) {
            scrollTopActive = true
        } else if (scrollTopActive && activeFirstItem <= 1) {
            scrollTopActive = false
        }
    }

    val density = LocalDensity.current
    fun scrollHistoryToTop(targetPage: Int = filter) {
        autoScrollingToTop = true
        scrollTopActive = false
        scope.launch {
            try {
                smoothScrollListToTop(
                    listState = listStates[targetPage],
                    densityPx = density.density,
                )
            } finally {
                autoScrollingToTop = false
            }
        }
    }

    val topContentPadding = statusTop + if (searchOpen) {
        CouiSearchBarDefaults.height + 16.dp
    } else {
        56.dp + 8.dp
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
                state = pagerState,
                beyondViewportPageCount = 3,
                userScrollEnabled = true,
                modifier = Modifier.fillMaxSize(),
            ) { pageFilter ->
                val overscroll = rememberCouiOverscrollEffect()
                val pageListState = listStates[pageFilter]
                val entries = remember(
                    state.history,
                    pageFilter,
                    state.contentFilter,
                    likeFilter,
                    searchQuery,
                    favoriteKeys,
                    bookmarkedIllusts,
                    bookmarkedNovels,
                ) {
                    state.history.filter { entry ->
                        matchesHistoryFilter(entry, pageFilter) &&
                            !state.contentFilter.shouldHide(entry.xRestrict, entry.aiType) &&
                            matchesHistoryLikeFilter(entry, likeFilter, isLiked = isEntryLiked(entry)) &&
                            matchesHistorySearch(entry, searchQuery)
                    }
                }
                val hasActiveCriteria = searchQuery.isNotBlank() || likeFilter != HISTORY_LIKE_ALL
                LazyColumn(
                    state = pageListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overscroll(overscroll),
                    contentPadding = PaddingValues(
                        top = topContentPadding,
                        bottom = navBottom + if (isLandscapeSplit) 24.dp else 88.dp,
                    ),
                ) {
                    if (entries.isEmpty()) {
                        item(key = "empty-$pageFilter") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 72.dp, horizontal = 32.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(
                                        if (hasActiveCriteria) R.string.history_no_matches else R.string.history_empty,
                                    ),
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            }
                        }
                    } else {
                        items(
                            items = entries,
                            key = { "${it.kind}-${it.pid}" },
                            contentType = { "historyRow" },
                        ) { entry ->
                            val rowKey = "${entry.kind}-${entry.pid}"
                            val isWork = entry.kind != HistoryEntry.KIND_AUTHOR
                            val liked = if (isWork) isEntryLiked(entry) else false
                            val likeCount = if (isWork) resolveEntryLikeCount(entry) else -1
                            CenteredReadableBox {
                                SwipeRevealRow(
                                    rowKey = rowKey,
                                    controller = swipeController,
                                    backdrop = staticBackdrop,
                                    onClick = { onOpen(entry) },
                                    onDelete = { settings.removeHistory(entry.pid, entry.kind) },
                                ) {
                                    WorkRowBody(
                                        thumbUrl = entry.thumbUrl,
                                        title = entry.title,
                                        author = if (entry.kind == HistoryEntry.KIND_AUTHOR) "" else entry.userName,
                                        meta = workMeta(entry.kind, entry.illustType, entry.pid),
                                        listQuality = state.listQuality,
                                        xRestrict = entry.xRestrict,
                                        aiType = entry.aiType,
                                        tags = entry.tags,
                                        maskBlockedTags = true,
                                        contentFilter = state.contentFilter,
                                        isLiked = liked,
                                        likeCount = likeCount,
                                        onToggleLike = if (isWork && engagement != null) {
                                            { toggleEntryLike(entry, liked) }
                                        } else {
                                            null
                                        },
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    )
                                }
                            }
                        }
                        item(key = "bottom-spacer-$pageFilter") { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }

        if (!isLandscapeSplit) {
            val navItems = listOf(
                CouiNavigationItem(
                    title = stringResource(R.string.filter_all),
                    icon = CouiIcons.Outlined.LayoutSpliced,
                    selectedIcon = CouiIcons.Filled.Grid,
                ),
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
                selectedIndex = selectedNavTab,
                onSelection = { target ->
                    selectedNavTab = target
                    scope.launch { pagerState.animateScrollToPage(target) }
                },
                onDoubleTap = { target -> scrollHistoryToTop(target) },
                primaryVisible = state.bottomBarScrollToTop && scrollTopActive && !autoScrollingToTop,
                primaryDescription = stringResource(R.string.action_scroll_to_top),
                onPrimaryClick = { scrollHistoryToTop(filter) },
                primaryOnLeft = state.leftHanded,
                dark = effectDark,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        if (searchOpen) {
            val searchState = rememberCouiSearchBarState(true)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = statusTop + 8.dp, start = 16.dp, end = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .widthIn(max = AdaptiveTokens.SearchBarMaxWidth)
                        .fillMaxWidth(),
                ) {
                    SearchBar(
                        state = searchState,
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        onExpandedChange = { expanded ->
                            if (!expanded) {
                                searchQuery = ""
                                searchOpen = false
                            }
                        },
                        onSearch = {},
                        placeholder = stringResource(R.string.history_search_placeholder),
                        cancelText = stringResource(R.string.action_cancel),
                        clearDescription = stringResource(R.string.search_clear),
                        backdrop = backdrop,
                        dark = dark,
                        shadowProgress = 1f,
                    )
                }
            }
        } else {
            val landscapeSwitcher: (@Composable () -> Unit)? = if (isLandscapeSplit) {
                {
                    FloatingSegmentedControl(
                        labels = filterLabels,
                        selectedIndex = selectedNavTab,
                        onSelected = { target ->
                            selectedNavTab = target
                            scope.launch { pagerState.animateScrollToPage(target) }
                        },
                        backdrop = backdrop,
                        dark = dark,
                    )
                }
            } else {
                null
            }
            val topBarTitle = when (likeFilter) {
                HISTORY_LIKE_ONLY -> "${stringResource(R.string.history_title)} · ${stringResource(R.string.history_filter_liked)}"
                HISTORY_LIKE_NONE -> "${stringResource(R.string.history_title)} · ${stringResource(R.string.history_filter_unliked)}"
                else -> stringResource(R.string.history_title)
            }
            SecondaryTopBar(
                title = topBarTitle,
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
                    CircleTopBarButton(
                        icon = LucideThin.Search,
                        contentDescription = stringResource(R.string.history_search_cd),
                        onClick = { searchOpen = true },
                        backdrop = backdrop,
                        dark = dark,
                        blurRadius = 20f,
                    )
                    Spacer(Modifier.width(8.dp))
                    Box {
                        CircleTopBarButton(
                            icon = CouiIcons.Filled.More,
                            contentDescription = stringResource(R.string.search_filter_menu),
                            onClick = { menuExpanded = true },
                            backdrop = backdrop,
                            dark = dark,
                            blurRadius = 20f,
                        )
                        Menu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            showSelectionCheckmark = true,
                            headerText = stringResource(R.string.history_menu_like_header),
                            headerTextAlign = TextAlign.Start,
                            modifier = Modifier.widthIn(min = 168.dp),
                            offset = DpOffset(0.dp, 8.dp),
                            items = listOf(
                                CouiMenuItem(
                                    value = HISTORY_LIKE_ALL,
                                    text = stringResource(R.string.filter_all),
                                    selected = likeFilter == HISTORY_LIKE_ALL,
                                ),
                                CouiMenuItem(
                                    value = HISTORY_LIKE_ONLY,
                                    text = stringResource(R.string.history_filter_liked),
                                    selected = likeFilter == HISTORY_LIKE_ONLY,
                                ),
                                CouiMenuItem(
                                    value = HISTORY_LIKE_NONE,
                                    text = stringResource(R.string.history_filter_unliked),
                                    selected = likeFilter == HISTORY_LIKE_NONE,
                                ),
                                CouiMenuItem(
                                    value = MENU_CLEAR_HISTORY,
                                    text = stringResource(R.string.search_menu_clear_history),
                                    dividerBefore = true,
                                    enabled = state.history.isNotEmpty(),
                                ),
                            ),
                            onItemClick = { item ->
                                menuExpanded = false
                                when (item.value) {
                                    HISTORY_LIKE_ALL,
                                    HISTORY_LIKE_ONLY,
                                    HISTORY_LIKE_NONE,
                                    -> likeFilter = item.value
                                    MENU_CLEAR_HISTORY -> confirmClear = true
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    Dialog(
        visible = confirmClear,
        onDismissRequest = { confirmClear = false },
        title = stringResource(R.string.history_clear),
        message = stringResource(R.string.history_clear_message),
        material = if (windowBackdrop != null) CouiDialogDefaults.material(dark) else null,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.history_clear),
            onClick = {
                settings.clearHistory()
                confirmClear = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive),
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { confirmClear = false },
        ),
    )
}

/** 0 = all, 1 = illustration, 2 = manga, 3 = novel. Authors only show under "all". */
internal fun matchesHistoryFilter(entry: HistoryEntry, filter: Int): Boolean = when (filter) {
    1 -> entry.kind == HistoryEntry.KIND_ILLUST && entry.illustType != 1
    2 -> entry.kind == HistoryEntry.KIND_ILLUST && entry.illustType == 1
    3 -> entry.kind == HistoryEntry.KIND_NOVEL
    else -> true
}

/** Filters history by liked/bookmarked status; authors only appear under [HISTORY_LIKE_ALL]. */
internal fun matchesHistoryLikeFilter(
    entry: HistoryEntry,
    likeFilter: Int,
    isLiked: Boolean,
): Boolean = when (likeFilter) {
    HISTORY_LIKE_ONLY -> entry.kind != HistoryEntry.KIND_AUTHOR && isLiked
    HISTORY_LIKE_NONE -> entry.kind != HistoryEntry.KIND_AUTHOR && !isLiked
    else -> true
}

/** Matches all whitespace-separated query tokens against work title, tags (optional `#`), author, or PID. */
internal fun matchesHistorySearch(entry: HistoryEntry, rawQuery: String): Boolean {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return true
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return tokens.all { rawToken ->
        val token = rawToken.removePrefix("#").ifEmpty { rawToken }
        entry.title.contains(token, ignoreCase = true) ||
            entry.tags.any { tag -> tag.contains(token, ignoreCase = true) } ||
            entry.userName.contains(token, ignoreCase = true) ||
            entry.pid.contains(token, ignoreCase = true)
    }
}
