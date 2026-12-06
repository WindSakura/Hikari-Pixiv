package moe.huiguang.pixiv.ui.download

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.media.DownloadHistoryRecord
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.store.SettingsStore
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

/**
 * Completed & failed download records screen, matching HistoryScreen's
 * WorkRow + SwipeRevealRow + TabActionBar layout.
 */
@Composable
fun DownloadHistoryScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenWork: (kind: String, id: String) -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val staticBackdrop = rememberCouiBackdrop()
    val windowBackdrop = rememberCouiWindowBackdrop()
    val scope = rememberCoroutineScope()
    val state by settings.state.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var savedFilter by rememberSaveable { mutableIntStateOf(state.downloadHistoryFilter) }
    val pagerState = rememberPagerState(initialPage = savedFilter, pageCount = { 3 })
    val filter by remember { derivedStateOf { pagerState.currentPage } }
    var selectedNavTab by rememberSaveable { mutableIntStateOf(savedFilter) }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (scrolling, settled) ->
                savedFilter = settled
                if (!scrolling) {
                    selectedNavTab = settled
                    if (settled != settings.current.downloadHistoryFilter) {
                        settings.setDownloadHistoryFilter(settled)
                    }
                }
            }
    }

    val swipeController = remember { SwipeRevealState() }
    val listStates = List(3) { index ->
        rememberSaveable(index, saver = LazyListState.Saver) { LazyListState() }
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isLandscapeSplit = rememberIsLandscapeSplit()
    val filterLabels = listOf(
        stringResource(R.string.filter_all),
        stringResource(R.string.download_history_filter_done),
        stringResource(R.string.download_history_filter_failed),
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
    val context = LocalContext.current
    val resources = LocalResources.current
    fun scrollToTop(targetPage: Int = filter) {
        autoScrollingToTop = true
        scrollTopActive = false
        scope.launch {
            try {
                smoothScrollListToTop(listState = listStates[targetPage], densityPx = density.density)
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
                beyondViewportPageCount = 2,
                userScrollEnabled = true,
                modifier = Modifier.fillMaxSize(),
            ) { pageFilter ->
                val overscroll = rememberCouiOverscrollEffect()
                val pageListState = listStates[pageFilter]
                val entries = remember(state.downloadHistory, pageFilter, state.contentFilter) {
                    state.downloadHistory.filter { record ->
                        val matchesTab = when (pageFilter) {
                            1 -> record.status == DownloadHistoryRecord.STATUS_COMPLETED
                            2 -> record.status != DownloadHistoryRecord.STATUS_COMPLETED
                            else -> true
                        }
                        matchesTab && !state.contentFilter.shouldHide(record.xRestrict, record.aiType)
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
                                    text = stringResource(R.string.download_history_empty),
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            }
                        }
                    } else {
                        items(
                            items = entries,
                            key = { it.id },
                            contentType = { "downloadHistoryRow" },
                        ) { entry ->
                            val statusText = when (entry.status) {
                                DownloadHistoryRecord.STATUS_COMPLETED ->
                                    stringResource(R.string.download_status_done)
                                DownloadHistoryRecord.STATUS_CANCELLED ->
                                    stringResource(R.string.download_status_cancelled)
                                else -> stringResource(R.string.download_status_failed)
                            }
                            val baseMeta = workMeta(entry.kind, entry.illustType, entry.workId)
                            val rowMeta = "$baseMeta · $statusText (${entry.completedCount}/${entry.totalCount})"
                            val routeKind = if (entry.kind == HistoryEntry.KIND_NOVEL) "novel" else "illust"
                            CenteredReadableBox {
                                SwipeRevealRow(
                                    rowKey = entry.id,
                                    controller = swipeController,
                                    backdrop = staticBackdrop,
                                    onClick = { onOpenWork(routeKind, entry.workId) },
                                    onDelete = { settings.removeDownloadHistory(entry.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        WorkRowBody(
                                            thumbUrl = entry.thumbUrl,
                                            title = entry.title,
                                            author = entry.userName,
                                            meta = rowMeta,
                                            listQuality = state.listQuality,
                                            xRestrict = entry.xRestrict,
                                            aiType = entry.aiType,
                                            contentFilter = state.contentFilter,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (entry.savedUris.isNotEmpty()) {
                                            Spacer(Modifier.width(8.dp))
                                            CircleTopBarButton(
                                                icon = LucideThin.Folder,
                                                contentDescription = stringResource(R.string.download_action_open_with),
                                                onClick = {
                                                    if (!openUriWithSystemChooser(context, entry.savedUris.firstOrNull())) {
                                                        Toast.makeText(
                                                            context,
                                                            resources.getString(R.string.download_file_missing),
                                                            Toast.LENGTH_SHORT,
                                                        ).show()
                                                    }
                                                },
                                                backdrop = staticBackdrop,
                                                dark = effectDark,
                                                size = 38.dp,
                                                blurRadius = 20f,
                                                staticSurface = true,
                                            )
                                        }
                                    }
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
                    title = filterLabels[0],
                    icon = CouiIcons.Outlined.LayoutSpliced,
                    selectedIcon = CouiIcons.Filled.Grid,
                ),
                CouiNavigationItem(
                    title = filterLabels[1],
                    icon = LucideThin.Check,
                    selectedIcon = LucideThin.Check,
                ),
                CouiNavigationItem(
                    title = filterLabels[2],
                    icon = LucideThin.X,
                    selectedIcon = LucideThin.X,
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
                onDoubleTap = { target -> scrollToTop(target) },
                primaryVisible = state.bottomBarScrollToTop && scrollTopActive && !autoScrollingToTop,
                primaryDescription = stringResource(R.string.action_scroll_to_top),
                onPrimaryClick = { scrollToTop(filter) },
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
            title = stringResource(R.string.download_history_title),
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
                        contentDescription = stringResource(R.string.action_more),
                        onClick = { menuExpanded = true },
                        backdrop = backdrop,
                        dark = dark,
                        blurRadius = 20f,
                    )
                    Menu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        showSelectionCheckmark = true,
                        modifier = Modifier.widthIn(min = 168.dp),
                        offset = DpOffset(0.dp, 8.dp),
                        items = listOf(
                            CouiMenuItem(
                                value = 0,
                                text = filterLabels[0],
                                selected = filter == 0,
                            ),
                            CouiMenuItem(
                                value = 1,
                                text = filterLabels[1],
                                selected = filter == 1,
                            ),
                            CouiMenuItem(
                                value = 2,
                                text = filterLabels[2],
                                selected = filter == 2,
                            ),
                            CouiMenuItem(
                                value = 3,
                                text = stringResource(R.string.download_history_clear),
                                dividerBefore = true,
                                enabled = state.downloadHistory.isNotEmpty(),
                            ),
                        ),
                        onItemClick = { item ->
                            menuExpanded = false
                            when (item.value) {
                                in 0..2 -> scope.launch { pagerState.animateScrollToPage(item.value) }
                                3 -> confirmClear = true
                            }
                        },
                    )
                }
            },
        )
    }

    val dialogMaterial = if (windowBackdrop != null) CouiDialogDefaults.material(dark) else null
    val destructiveColors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive)
    Dialog(
        visible = confirmClear,
        onDismissRequest = { confirmClear = false },
        title = stringResource(R.string.download_history_clear),
        message = stringResource(R.string.download_history_clear_message),
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.download_history_clear),
            onClick = {
                settings.clearDownloadHistory()
                confirmClear = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = destructiveColors,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { confirmClear = false },
        ),
    )
}
