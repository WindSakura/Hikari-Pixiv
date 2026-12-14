package moe.huiguang.pixiv.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.rememberIsLandscapeSplit
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.FloatingSegmentedControl
import moe.huiguang.pixiv.design.components.SwipeRevealRow
import moe.huiguang.pixiv.design.components.SwipeRevealState
import moe.huiguang.pixiv.design.components.TabActionBar
import moe.huiguang.pixiv.design.components.WorkRowBody
import moe.huiguang.pixiv.design.components.dismissSwipeOnOutsideTap
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop
import moe.huiguang.pixiv.ui.common.workMeta

// PageActivity owns the session. SettingsStore replaces its immutable list on each
// visit, so retaining the old list keeps return targets stable through recreation.
private class HistorySession(private val settings: SettingsStore) : ViewModel() {
    var entries by mutableStateOf(settings.current.history)
        private set

    fun refresh() {
        entries = settings.current.history
    }

    fun remove(entry: HistoryEntry) {
        settings.removeHistory(entry.pid, entry.kind)
        entries = entries.filterNot { it.pid == entry.pid && it.kind == entry.kind }
    }

    fun clear() {
        settings.clearHistory()
        entries = emptyList()
    }
}

/**
 * On-device lookup history, newest first, filtered by work type across a
 * persistent 4-page [HorizontalPager] so switching filters never recreates
 * or reloads list rows or thumbnails.
 */
@Composable
fun HistoryScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpen: (HistoryEntry) -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val staticBackdrop = rememberCouiBackdrop()
    val windowBackdrop = rememberCouiWindowBackdrop()
    val scope = rememberCoroutineScope()
    val state by settings.state.collectAsState()
    val session = viewModel { HistorySession(settings) }
    var confirmClear by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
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

    LaunchedEffect(filter) { swipeController.close() }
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
                val entries = remember(session.entries, pageFilter, state.contentFilter) {
                    session.entries.filter {
                        matchesHistoryFilter(it, pageFilter) &&
                            !state.contentFilter.shouldHide(it.xRestrict, it.aiType)
                    }
                }
                LazyColumn(
                    state = pageListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .overscroll(overscroll),
                    contentPadding = PaddingValues(
                        top = statusTop + 56.dp + 8.dp,
                        bottom = navBottom + if (isLandscapeSplit) 24.dp else 88.dp,
                    ),
                ) {
                    if (entries.isEmpty()) {
                        item(key = "empty-$pageFilter") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 72.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.history_empty),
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
                            CenteredReadableBox {
                                SwipeRevealRow(
                                    rowKey = rowKey,
                                    controller = swipeController,
                                    backdrop = staticBackdrop,
                                    onClick = { onOpen(entry) },
                                    onDelete = { session.remove(entry) },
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
        SecondaryTopBar(
            title = stringResource(R.string.history_title),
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
                    Menu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        showSelectionCheckmark = true,
                        headerText = stringResource(R.string.search_menu_category_header),
                        headerTextAlign = TextAlign.Start,
                        modifier = Modifier.widthIn(min = 168.dp),
                        offset = DpOffset(0.dp, 8.dp),
                        items = listOf(
                            CouiMenuItem(
                                value = 0,
                                text = stringResource(R.string.filter_all),
                                selected = filter == 0,
                            ),
                            CouiMenuItem(
                                value = 1,
                                text = stringResource(R.string.filter_illust),
                                selected = filter == 1,
                            ),
                            CouiMenuItem(
                                value = 2,
                                text = stringResource(R.string.filter_manga),
                                selected = filter == 2,
                            ),
                            CouiMenuItem(
                                value = 3,
                                text = stringResource(R.string.filter_novel),
                                selected = filter == 3,
                            ),
                            CouiMenuItem(
                                value = 4,
                                text = stringResource(R.string.history_refresh_page),
                                dividerBefore = true,
                            ),
                            CouiMenuItem(
                                value = 5,
                                text = stringResource(R.string.search_menu_clear_history),
                                enabled = session.entries.isNotEmpty() || state.history.isNotEmpty(),
                            ),
                        ),
                        onItemClick = { item ->
                            menuExpanded = false
                            if (item.value in 0..3) {
                                scope.launch { pagerState.animateScrollToPage(item.value) }
                            } else if (item.value == 4) {
                                swipeController.close()
                                session.refresh()
                                listStates.forEach { it.requestScrollToItem(0) }
                            } else if (item.value == 5) {
                                confirmClear = true
                            }
                        },
                    )
                }
            },
        )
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
                swipeController.close()
                session.clear()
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
