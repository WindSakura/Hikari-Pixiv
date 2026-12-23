/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.history

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.windowInsetsPadding
import com.itos.coui.layout.rememberCouiImeInsets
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.overscroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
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
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.FavoriteEntry
import moe.huiguang.pixiv.data.store.FavoriteStore
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.components.touchAction
import moe.huiguang.pixiv.design.components.touchSelection
import moe.huiguang.pixiv.ui.tags.rememberTagCovers
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.SwipeRevealRow
import moe.huiguang.pixiv.design.components.SwipeRevealState
import moe.huiguang.pixiv.design.components.WorkRowBody
import moe.huiguang.pixiv.design.components.dismissSwipeOnOutsideTap
import moe.huiguang.pixiv.design.components.isDarkBackdrop
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.smoothScrollListToTop
import moe.huiguang.pixiv.ui.common.workMeta

// PageActivity owns the session. SettingsStore replaces its immutable list on each
// visit, so retaining the old list keeps return targets stable through recreation.
private class HistorySession(private val settings: SettingsStore) : ViewModel() {
    private var accountId: String? = settings.current.session?.userId
    var entries by mutableStateOf(settings.current.history)
        private set

    fun refresh() {
        accountId = settings.current.session?.userId
        entries = settings.current.history
    }

    fun syncAccount(nextAccountId: String?): Boolean {
        if (accountId == nextAccountId) return false
        accountId = nextAccountId
        entries = settings.current.history
        return true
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

@Composable
fun HistoryScreen(
    api: PixivApi,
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
    val session = viewModel { HistorySession(settings) }
    val favoriteItems by favorites?.items?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    val bookmarkedIllusts by engagement?.bookmarkedIllusts?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val bookmarkedNovels by engagement?.bookmarkedNovels?.collectAsState() ?: remember { mutableStateOf(emptyMap()) }
    val favoriteKeys = remember(favoriteItems) {
        favoriteItems.mapTo(HashSet(favoriteItems.size)) { "${it.kind}-${it.id}" }
    }
    var likeFilter by rememberSaveable { mutableIntStateOf(HISTORY_LIKE_ALL) }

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
    val covers = rememberTagCovers(api, state.contentFilter)
    var confirmClear by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<HistoryPanel?>(null) }
    val filterLift = rememberPanelLift(panel == HistoryPanel.FILTER)
    val search = rememberTextFieldState()
    val query = search.text.toString()
    val filter = state.historyFilter
    val swipeController = remember { SwipeRevealState() }
    val activeListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val ime = rememberCouiImeInsets()
    BackHandler(enabled = panel != null && !menuExpanded && !confirmClear) { panel = null }
    fun resetScroll() {
        swipeController.close()
        activeListState.requestScrollToItem(0)
    }
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }.drop(1).collect { resetScroll() }
    }
    LaunchedEffect(activeListState.isScrollInProgress) {
        if (activeListState.isScrollInProgress) swipeController.close()
    }
    LaunchedEffect(state.session?.userId) {
        if (session.syncAccount(state.session?.userId)) {
            resetScroll()
        }
    }
    val effectDark = isDarkBackdrop(colors.background)
    var scrollTopActive by remember { mutableStateOf(false) }
    var autoScrollingToTop by remember { mutableStateOf(false) }
    val activeFirstItem by remember(activeListState) {
        derivedStateOf { activeListState.firstVisibleItemIndex }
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

    fun refreshHistory() {
        swipeController.close()
        if (filter != 0) settings.setHistoryFilter(0)
        session.refresh()
        activeListState.requestScrollToItem(0)
    }

    fun scrollHistoryToTop() {
        autoScrollingToTop = true
        scrollTopActive = false
        scope.launch {
            try {
                smoothScrollListToTop(
                    listState = activeListState,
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
            .dismissSwipeOnOutsideTap(swipeController)
            .windowInsetsPadding(ime),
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
            val overscroll = rememberCouiOverscrollEffect()
    val entries = remember(
        session.entries,
        filter,
        query,
        state.contentFilter,
        likeFilter,
        favoriteKeys,
        bookmarkedIllusts,
        bookmarkedNovels,
    ) {
        session.entries.filter {
            matchesHistoryFilter(it, filter, query) &&
                !state.contentFilter.shouldHide(it.xRestrict, it.aiType) &&
                matchesHistoryLikeFilter(it, likeFilter, isLiked = isEntryLiked(it))
        }
    }
            LazyColumn(
                state = activeListState,
                modifier = Modifier
                    .fillMaxSize()
                    .overscroll(overscroll),
                contentPadding = PaddingValues(
                    top = statusTop + 56.dp + 8.dp,
                    bottom = navBottom + 96.dp,
                ),
            ) {
                if (entries.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 72.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(if (session.entries.isEmpty()) R.string.history_empty else R.string.history_no_match),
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
                        if (entry.kind == HistoryEntry.KIND_TAG && entry.thumbUrl.isBlank()) {
                            LaunchedEffect(covers, entry) {
                                covers.load(entry.title)?.let { settings.updateTagHistoryCover(entry.pid, entry.at, it) }
                            }
                        }
                        val rowKey = "${entry.kind}-${entry.pid}"
                        CenteredReadableBox {
                            SwipeRevealRow(
                                rowKey = rowKey,
                                controller = swipeController,
                                backdrop = staticBackdrop,
                                onClick = { onOpen(entry) },
                                onDelete = { session.remove(entry) },
                            ) {
                                val isWork = entry.kind != HistoryEntry.KIND_AUTHOR && entry.kind != HistoryEntry.KIND_TAG
                                val liked = if (isWork) isEntryLiked(entry) else false
                                val likeCount = if (isWork) resolveEntryLikeCount(entry) else -1
                                WorkRowBody(
                                    thumbUrl = if (entry.kind == HistoryEntry.KIND_TAG && entry.thumbUrl.isBlank()) {
                                        covers[entry.title].orEmpty()
                                    } else entry.thumbUrl,
                                    title = entry.title,
                                    author = if (entry.kind == HistoryEntry.KIND_AUTHOR) "" else entry.userName,
                                    meta = if (entry.kind == HistoryEntry.KIND_TAG) stringResource(R.string.search_mode_tag)
                                    else workMeta(entry.kind, entry.illustType, entry.pid),
                                    placeholderIcon = if (entry.kind == HistoryEntry.KIND_TAG) LucideThin.Hash else null,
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
                    item(key = "bottom-spacer") {
                        Spacer(Modifier.height(8.dp + 68.dp * filterLift.value.coerceIn(0f, 1f)))
                    }
                }
            }
        }

        HistoryControls(
            backdrop = backdrop,
            panel = panel,
            filterLift = filterLift,
            onPanel = { panel = if (it == panel) null else it },
            mask = filter,
            onMask = { settings.setHistoryFilter(it); resetScroll() },
            search = search,
            showTop = state.bottomBarScrollToTop && scrollTopActive && !autoScrollingToTop,
            onTop = ::scrollHistoryToTop,
            onRefresh = ::refreshHistory,
            leftHanded = state.leftHanded,
            dark = effectDark,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
        SecondaryTopBar(
            title = stringResource(R.string.history_title),
            backdrop = backdrop,
            onBack = onBack,
            trailing = {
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
                                value = HistoryCategory.ILLUST.bit,
                                text = stringResource(R.string.filter_illust),
                                selected = filter and HistoryCategory.ILLUST.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HistoryCategory.MANGA.bit,
                                text = stringResource(R.string.filter_manga),
                                selected = filter and HistoryCategory.MANGA.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HistoryCategory.NOVEL.bit,
                                text = stringResource(R.string.filter_novel),
                                selected = filter and HistoryCategory.NOVEL.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HistoryCategory.AUTHOR.bit,
                                text = stringResource(R.string.work_type_author),
                                selected = filter and HistoryCategory.AUTHOR.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HistoryCategory.FEATURE.bit,
                                text = stringResource(R.string.pixivision_title),
                                selected = filter and HistoryCategory.FEATURE.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HistoryCategory.TAG.bit,
                                text = stringResource(R.string.search_mode_tag),
                                selected = filter and HistoryCategory.TAG.bit != 0,
                            ),
                            CouiMenuItem(
                                value = HISTORY_LIKE_ALL + 200,
                                text = stringResource(R.string.filter_all),
                                selected = likeFilter == HISTORY_LIKE_ALL,
                                dividerBefore = true,
                            ),
                            CouiMenuItem(
                                value = HISTORY_LIKE_ONLY + 200,
                                text = stringResource(R.string.history_filter_liked),
                                selected = likeFilter == HISTORY_LIKE_ONLY,
                            ),
                            CouiMenuItem(
                                value = HISTORY_LIKE_NONE + 200,
                                text = stringResource(R.string.history_filter_unliked),
                                selected = likeFilter == HISTORY_LIKE_NONE,
                            ),
                            CouiMenuItem(
                                value = 100,
                                text = stringResource(R.string.history_refresh_page),
                                dividerBefore = true,
                            ),
                            CouiMenuItem(
                                value = 101,
                                text = stringResource(R.string.search_menu_clear_history),
                                enabled = session.entries.isNotEmpty() || state.history.isNotEmpty(),
                            ),
                        ),
                        onItemClick = touchSelection { item ->
                            menuExpanded = false
                            when (item.value) {
                                0 -> {
                                    settings.setHistoryFilter(0)
                                    resetScroll()
                                }
                                HistoryCategory.ILLUST.bit,
                                HistoryCategory.MANGA.bit,
                                HistoryCategory.NOVEL.bit,
                                HistoryCategory.AUTHOR.bit,
                                HistoryCategory.FEATURE.bit,
                                HistoryCategory.TAG.bit,
                                -> {
                                    settings.setHistoryFilter(filter xor item.value)
                                    resetScroll()
                                }
                                HISTORY_LIKE_ALL + 200,
                                HISTORY_LIKE_ONLY + 200,
                                HISTORY_LIKE_NONE + 200,
                                -> {
                                    likeFilter = item.value - 200
                                    resetScroll()
                                }
                                100 -> refreshHistory()
                                101 -> confirmClear = true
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
            onClick = touchAction(HapticFeedbackType.Confirm) {
                swipeController.close()
                session.clear()
                confirmClear = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive),
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = touchAction { confirmClear = false },
        ),
    )
}

internal const val HISTORY_LIKE_ALL = 0
internal const val HISTORY_LIKE_ONLY = 1
internal const val HISTORY_LIKE_NONE = 2

internal enum class HistoryCategory(val bit: Int) {
    ILLUST(1), MANGA(2), NOVEL(4), AUTHOR(8), FEATURE(16), TAG(32),
}

internal fun matchesHistoryFilter(entry: HistoryEntry, mask: Int, query: String): Boolean {
    val category = when (entry.kind) {
        HistoryEntry.KIND_ILLUST -> if (entry.illustType == 1) HistoryCategory.MANGA else HistoryCategory.ILLUST
        HistoryEntry.KIND_NOVEL -> HistoryCategory.NOVEL
        HistoryEntry.KIND_AUTHOR -> HistoryCategory.AUTHOR
        HistoryEntry.KIND_TAG -> HistoryCategory.TAG
        HistoryEntry.KIND_PIXIVISION -> HistoryCategory.FEATURE
        else -> null
    }
    if (mask != 0 && (category == null || mask and category.bit == 0)) return false
    val term = query.trim()
    if (term.isEmpty()) return true
    val tag = term.removePrefix("#").trim()
    return entry.title.contains(term, true) || entry.userName.contains(term, true) ||
        entry.pid.contains(term) || (tag.isNotEmpty() && entry.tags.any { it.contains(tag, true) })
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

