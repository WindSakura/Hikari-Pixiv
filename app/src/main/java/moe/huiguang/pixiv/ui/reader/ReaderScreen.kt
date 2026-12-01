@file:OptIn(kotlinx.coroutines.FlowPreview::class)

package moe.huiguang.pixiv.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.segmentbutton.SegmentedControl
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.slider.CouiSliderColors
import com.itos.coui.slider.CouiSliderDefaults
import com.itos.coui.slider.Slider
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiContentColor
import com.itos.coui.topappbar.TopAppBarSurface
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.media.DownloadManager
import moe.huiguang.pixiv.data.media.DownloadPageTarget
import moe.huiguang.pixiv.data.media.DownloadWorkRequest
import moe.huiguang.pixiv.data.media.ImageDownloader
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.CaptionTarget
import moe.huiguang.pixiv.data.model.IllustPage
import moe.huiguang.pixiv.data.model.NovelBlock
import moe.huiguang.pixiv.data.model.NovelBlocks
import moe.huiguang.pixiv.data.model.NovelImage
import moe.huiguang.pixiv.data.model.ReadingMark
import moe.huiguang.pixiv.data.model.resolveCaptionTarget
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.PaperTheme
import moe.huiguang.pixiv.data.store.ReaderStyle
import moe.huiguang.pixiv.data.store.ReadingStore
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.CircleTopBarButton
import moe.huiguang.pixiv.design.components.LabeledFloatingToolbar
import moe.huiguang.pixiv.design.components.LabeledToolbarItem
import moe.huiguang.pixiv.design.components.GlowSurface
import moe.huiguang.pixiv.design.components.PrimaryButton
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.RetryableImage
import moe.huiguang.pixiv.design.components.SecondaryButton
import moe.huiguang.pixiv.design.components.SwitchSettingItem
import moe.huiguang.pixiv.design.shape.CachedCouiShape
import moe.huiguang.pixiv.ui.common.ExternalLinkConfirmDialog
import moe.huiguang.pixiv.ui.common.copyPlainText
import moe.huiguang.pixiv.ui.common.openExternalUrl
import moe.huiguang.pixiv.ui.novel.NovelCache
import moe.huiguang.pixiv.ui.viewer.ImageViewerContent
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class ReaderToolbarAction {
    TOC,
    BOOKMARK,
    STYLE,
    MODE,
}

private data class PaperPalette(
    val background: Color,
    val ink: Color,
    val subtle: Color,
    val dark: Boolean,
)

@Composable
private fun paperPalette(theme: PaperTheme, appDark: Boolean): PaperPalette = when (theme) {
    PaperTheme.IVORY -> PaperPalette(
        background = Color(0xFFF7F2E7),
        ink = Color(0xFF2A251D),
        subtle = Color(0x992A251D),
        dark = false,
    )

    PaperTheme.SAGE -> PaperPalette(
        background = Color(0xFFE7F0E6),
        ink = Color(0xFF1F2D21),
        subtle = Color(0x991F2D21),
        dark = false,
    )

    PaperTheme.DARK -> PaperPalette(
        background = Color(0xFF0B0B0C),
        ink = Color(0xFFE8E6E1),
        subtle = Color(0x99E8E6E1),
        dark = true,
    )

    PaperTheme.SYSTEM -> if (appDark) {
        PaperPalette(
            background = Color(0xFF0B0B0C),
            ink = Color(0xFFE8E6E1),
            subtle = Color(0x99E8E6E1),
            dark = true,
        )
    } else {
        PaperPalette(
            background = Color(0xFFF7F5F0),
            ink = Color(0xFF232323),
            subtle = Color(0x99232323),
            dark = false,
        )
    }
}

/**
 * Immersive novel reader:
 * - Paper theme & typography persisted in [SettingsStore]
 * - Screen kept awake while reading
 * - Pixiv markup (`[chapter:]`, `[newpage]`, `[uploadedimage:]`, `[pixivimage:]`, `[[rb:]]`)
 * - Floating COUI [GlowSurface] chrome + interactive progress rail with illustration
 *   anchor snapping and haptic ticks
 * - Series chapter navigation & table of contents
 */
@Composable
fun ReaderScreen(
    novelId: String,
    api: PixivApi,
    cache: NovelCache,
    settings: SettingsStore,
    reading: ReadingStore,
    downloads: ImageDownloader,
    downloadManager: DownloadManager? = null,
    onBack: () -> Unit,
    onOpenEpisode: (String) -> Unit = {},
    onOpenSeries: (String, String) -> Unit = { _, _ -> },
    onOpenWork: (String, String) -> Unit = { _, _ -> },
    onOpenAuthor: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val appDark = CouiTheme.isDark
    val windowBackdrop = rememberCouiWindowBackdrop()
    val overscroll = rememberCouiOverscrollEffect()
    val state by settings.state.collectAsState()
    val style = state.reader
    val palette = paperPalette(style.paperTheme, appDark)
    val accent = CouiTheme.colorScheme.accent

    // Keep screen on and ensure status bar icons match the active paper canvas
    // (SideEffect overrides HikariActivity's theme-level status bar pass).
    SideEffect {
        val window = context.findActivity()?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !palette.dark
    }
    DisposableEffect(Unit) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
        }
    }

    var novel by remember(novelId) { mutableStateOf(cache.get(novelId)) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(novelId, reloadKey) {
        if (novel != null && reloadKey == 0) return@LaunchedEffect
        val offline = downloadManager?.loadOfflineNovel(novelId)
        if (offline != null && novel == null) {
            cache.put(novelId, offline.detail)
            novel = offline.detail
            error = null
        }
        error = null
        runCatching { api.novel(novelId) ?: error(resources.getString(R.string.error_novel_not_found)) }
            .onSuccess {
                cache.put(novelId, it)
                novel = it
            }
            .onFailure { err ->
                val fallback = offline ?: downloadManager?.loadOfflineNovel(novelId)
                if (fallback != null) {
                    if (novel == null) {
                        cache.put(novelId, fallback.detail)
                        novel = fallback.detail
                    }
                    error = null
                } else if (novel == null) {
                    error = err.message ?: resources.getString(R.string.error_load_failed)
                }
            }
    }

    val work = novel
    if (work == null) {
        val errorBackdrop = rememberCouiBackdrop()
        Box(
            Modifier
                .fillMaxSize()
                .background(palette.background),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .couiBackdrop(errorBackdrop)
                    .background(palette.background),
            )
            if (error != null) {
                RetryErrorState(
                    error = error,
                    onRetry = { reloadKey++ },
                    backdrop = errorBackdrop,
                )
            } else {
                Text(
                    text = stringResource(R.string.search_loading),
                    kind = CouiTextKind.ItemSummary,
                    color = palette.subtle,
                )
            }
        }
        return
    }

    val rawBlocks = remember(work.id, work.content, work.embeddedImages) {
        NovelBlocks.build(work.content, work.embeddedImages)
    }
    var resolvedPixivImages by remember(work.id) { mutableStateOf<Map<String, NovelImage>>(emptyMap()) }
    LaunchedEffect(work.id, rawBlocks) {
        val pending = rawBlocks.filterIsInstance<NovelBlock.Image>()
            .filter { it.image == null && it.pixivIllustId != null }
        if (pending.isEmpty()) return@LaunchedEffect
        val resolved = LinkedHashMap<String, NovelImage>()
        val pagesCache = HashMap<String, List<IllustPage>>()
        for (item in pending) {
            val illustId = item.pixivIllustId ?: continue
            val illustPages = pagesCache.getOrPut(illustId) {
                runCatching { api.illustPages(illustId) }.getOrNull().orEmpty()
            }
            val chosen = illustPages.getOrNull((item.pixivPage - 1).coerceAtLeast(0))
            if (chosen != null) {
                resolved[item.imageId] = NovelImage(
                    imageId = item.imageId,
                    displayUrl = chosen.regularUrl,
                    originalUrl = chosen.originalUrl,
                )
            } else if (item.pixivPage == 1) {
                val detail = runCatching { api.illust(illustId) }.getOrNull()
                if (detail != null && detail.thumbUrl.isNotEmpty()) {
                    resolved[item.imageId] = NovelImage(
                        imageId = item.imageId,
                        displayUrl = detail.thumbUrl,
                        originalUrl = detail.thumbUrl,
                    )
                }
            }
        }
        if (resolved.isNotEmpty()) {
            resolvedPixivImages = resolved
        }
    }
    val blocks = remember(rawBlocks, resolvedPixivImages) {
        if (resolvedPixivImages.isEmpty()) {
            rawBlocks
        } else {
            rawBlocks.map { block ->
                if (block is NovelBlock.Image && block.image == null) {
                    resolvedPixivImages[block.imageId]?.let { block.copy(image = it) } ?: block
                } else {
                    block
                }
            }
        }
    }
    val authorFormattedIndent = remember(blocks) {
        NovelBlocks.hasExplicitAuthorIndentation(blocks)
    }
    val embeddedImages = remember(blocks) {
        blocks.mapIndexedNotNull { idx, b -> (b as? NovelBlock.Image)?.image?.let { idx to it } }
    }
    val viewerPages = remember(embeddedImages) {
        embeddedImages.map { IllustPage(it.second.displayUrl, it.second.originalUrl, 0, 0) }
    }
    val chapters = remember(blocks) {
        blocks.withIndex().mapNotNull { (idx, b) ->
            (b as? NovelBlock.Chapter)?.let { idx to it.title }
        }
    }

    val listState = rememberLazyListState()
    var chrome by remember { mutableStateOf(true) }
    val showStyle = remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var previewImageIndex by remember { mutableStateOf<Int?>(null) }
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var bookmarked by remember(work.id) {
        mutableStateOf(reading.mark(work.id)?.bookmarked ?: false)
    }
    var highlightedBlock by remember { mutableStateOf<Int?>(null) }
    var restored by rememberSaveable(work.id) { mutableStateOf(false) }
    var pendingModeTargetBlock by remember(work.id) { mutableStateOf<Int?>(null) }

    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val series = work.series
    val prevEp = series?.prev?.takeIf { it.available }
    val nextEp = series?.next?.takeIf { it.available }

    val paged = style.paged
    var pagedContentSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val bodyStyle = remember(style, palette.ink) {
        TextStyle(
            color = palette.ink,
            fontSize = style.fontSize.sp,
            fontWeight = FontWeight(style.weight),
            lineHeight = (style.fontSize * style.lineSpacing).sp,
            textAlign = TextAlign.Start,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        )
    }
    val jumpToPageHolder = remember { mutableStateOf<(Int) -> Unit>({}) }
    val bodyUriHolder = remember { mutableStateOf<(String) -> Unit>({}) }

    val untitledTitle = stringResource(R.string.untitled_work)
    val readerPages = remember(
        blocks,
        work.title,
        untitledTitle,
        work.userName,
        style,
        authorFormattedIndent,
        accent,
        pagedContentSize,
        paged,
        series != null,
    ) {
        if (!paged || blocks.isEmpty() || pagedContentSize.width <= 0 || pagedContentSize.height <= 0) {
            emptyList()
        } else {
            paginateNovelBlocks(
                blocks = blocks,
                title = work.title.ifBlank { untitledTitle },
                author = work.userName,
                fontSize = style.fontSize,
                baseWeight = style.weight,
                indent = style.indent,
                hasExplicitAuthorIndent = authorFormattedIndent,
                bodyStyle = bodyStyle,
                accent = accent,
                jumpPageFormatter = { p -> resources.getString(R.string.reader_jump_page, p) },
                hasSeriesFooter = series != null,
                widthPx = pagedContentSize.width,
                heightPx = pagedContentSize.height,
                density = density,
                measurer = textMeasurer,
                onJumpPage = { p -> jumpToPageHolder.value(p) },
                onJumpUri = { url -> bodyUriHolder.value(url) },
            )
        }
    }
    val pagerState = rememberPagerState(pageCount = { readerPages.size.coerceAtLeast(1) })

    fun jumpToBlock(blockIndex: Int) {
        val clamped = blockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
        if (paged && readerPages.isNotEmpty()) {
            val targetPage = readerPages.indexOfLast { it.firstBlockIndex <= clamped }.coerceAtLeast(0)
            scope.launch { pagerState.animateScrollToPage(targetPage) }
        } else {
            val listItemIndex = if (clamped == 0) 0 else (clamped + 1).coerceAtMost(blocks.size)
            scope.launch { listState.animateScrollToItem(listItemIndex) }
        }
    }

    fun jumpToPixivSectionPage(sectionPage: Int) {
        val targetBlock = NovelBlocks.blockIndexForSectionPage(blocks, sectionPage)
        if (targetBlock != null) {
            jumpToBlock(targetBlock)
        } else {
            Toast.makeText(
                context,
                resources.getString(R.string.reader_jump_out_of_range, sectionPage),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun handleBodyUri(url: String) {
        when (val target = resolveCaptionTarget(url)) {
            is CaptionTarget.Illust -> onOpenWork("illust", target.id)
            is CaptionTarget.Novel -> if (target.id != work.id) onOpenEpisode(target.id)
            is CaptionTarget.User -> onOpenAuthor(target.id)
            is CaptionTarget.External -> pendingExternalUrl = target.url
            null -> Unit
        }
    }

    jumpToPageHolder.value = ::jumpToPixivSectionPage
    bodyUriHolder.value = ::handleBodyUri

    fun openImagePreview(blockIndex: Int) {
        val idx = embeddedImages.indexOfFirst { it.first == blockIndex }
        if (idx >= 0) previewImageIndex = idx
    }

    fun blockIndexFromListItem(listItemIndex: Int): Int {
        if (blocks.isEmpty()) return 0
        return (listItemIndex - 1).coerceIn(0, blocks.lastIndex)
    }

    fun listItemFromBlockIndex(blockIndex: Int): Int {
        if (blocks.isEmpty()) return 0
        val clamped = blockIndex.coerceIn(0, blocks.lastIndex)
        return if (clamped == 0) 0 else clamped + 1
    }

    fun captureReadingPosition(): Pair<Int, Float> {
        if (blocks.isEmpty()) return 0 to 0f
        return if (paged) {
            val blockIdx = (readerPages.getOrNull(pagerState.currentPage)?.firstBlockIndex ?: 0)
                .coerceIn(0, blocks.lastIndex)
            blockIdx to 0f
        } else {
            val listIdx = listState.firstVisibleItemIndex
            if (listIdx <= 0) {
                0 to 0f
            } else {
                val blockIdx = blockIndexFromListItem(listIdx)
                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == listIdx }
                val inBlock = if (item != null && item.size > 0 && listIdx - 1 == blockIdx) {
                    (listState.firstVisibleItemScrollOffset.toFloat() / item.size).coerceIn(0f, 0.999f)
                } else {
                    0f
                }
                blockIdx to inBlock
            }
        }
    }

    // Live sub-item progress read inside the bottom bar leaves so scroll
    // frames never trigger a full ReaderScreen recomposition.
    val progressState = remember(blocks.size, paged, readerPages.size) {
        derivedStateOf {
            if (paged) {
                val totalPages = readerPages.size
                if (totalPages <= 1) 0f else (pagerState.currentPage.toFloat() / (totalPages - 1)).coerceIn(0f, 1f)
            } else {
                val total = blocks.size
                if (total <= 1) {
                    0f
                } else {
                    val listIdx = listState.firstVisibleItemIndex
                    if (listIdx <= 0) {
                        0f
                    } else if (!listState.canScrollForward) {
                        1f
                    } else {
                        val blockIdx = (listIdx - 1).coerceIn(0, total - 1)
                        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == listIdx }
                        val inner = if (item != null && item.size > 0 && listIdx - 1 == blockIdx) {
                            (listState.firstVisibleItemScrollOffset.toFloat() / item.size).coerceIn(0f, 0.999f)
                        } else {
                            0f
                        }
                        ((blockIdx + inner) / (total - 1)).coerceIn(0f, 1f)
                    }
                }
            }
        }
    }
    val canStepPrevState = remember(blocks.size, paged, readerPages.size) {
        derivedStateOf {
            if (paged) {
                readerPages.size > 1 && pagerState.currentPage > 0
            } else {
                blocks.size > 1 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)
            }
        }
    }
    val canStepNextState = remember(blocks.size, paged, readerPages.size) {
        derivedStateOf {
            if (paged) {
                readerPages.size > 1 && pagerState.currentPage < readerPages.lastIndex
            } else {
                blocks.size > 1 && listState.canScrollForward
            }
        }
    }

    LaunchedEffect(work.id, blocks.size, paged, readerPages.size) {
        if (restored || blocks.isEmpty()) return@LaunchedEffect
        val saved = reading.mark(work.id)
        val hasSavedProgress = saved != null &&
            saved.blockIndex in blocks.indices &&
            (saved.blockIndex > 0 || saved.inBlockFraction > 0.01f)
        if (hasSavedProgress) {
            if (paged) {
                if (readerPages.isEmpty()) return@LaunchedEffect
                val targetPage = readerPages.indexOfLast { it.firstBlockIndex <= saved.blockIndex }.coerceAtLeast(0)
                pagerState.scrollToPage(targetPage)
            } else {
                val targetListItem = if (saved.blockIndex == 0) {
                    1
                } else {
                    (saved.blockIndex + 1).coerceAtMost(blocks.size)
                }
                listState.scrollToItem(targetListItem)
                if (saved.inBlockFraction > 0.01f) {
                    val measuredSize = withTimeoutOrNull(180L) {
                        snapshotFlow {
                            listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.index == targetListItem }
                                ?.size ?: 0
                        }.first { it > 0 }
                    }
                    if (measuredSize != null && measuredSize > 0) {
                        val offsetPx = (measuredSize * saved.inBlockFraction).roundToInt().coerceAtLeast(0)
                        if (offsetPx > 0) {
                            listState.scrollToItem(targetListItem, offsetPx)
                        }
                    }
                }
            }
            val pct = (saved.fraction * 100).roundToInt()
            Toast.makeText(
                context,
                resources.getString(R.string.reader_restored, pct),
                Toast.LENGTH_SHORT,
            ).show()
        }
        restored = true
    }

    LaunchedEffect(paged, readerPages, pendingModeTargetBlock) {
        val targetBlock = pendingModeTargetBlock ?: return@LaunchedEffect
        if (paged) {
            if (readerPages.isEmpty()) return@LaunchedEffect
            val targetPage = readerPages.indexOfLast { it.firstBlockIndex <= targetBlock }.coerceAtLeast(0)
            pagerState.scrollToPage(targetPage)
        } else {
            listState.scrollToItem(listItemFromBlockIndex(targetBlock))
        }
        pendingModeTargetBlock = null
    }

    // Auto-save debounced so scrolling/paging does not hammer SharedPreferences.
    LaunchedEffect(work.id, blocks.size, paged, readerPages.size) {
        if (blocks.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val (blockIdx, inBlock) = captureReadingPosition()
            blockIdx to ((inBlock * 100f).roundToInt() / 100f)
        }
            .debounce(700)
            .distinctUntilChanged()
            .collect { (index, subFraction) ->
                reading.saveAuto(
                    ReadingMark(
                        novelId = work.id,
                        title = work.title,
                        blockIndex = index,
                        inBlockFraction = subFraction,
                        totalBlocks = blocks.size,
                        updatedAt = System.currentTimeMillis(),
                        bookmarked = bookmarked,
                    ),
                )
            }
    }

    // Flush final reading position when leaving ReaderContent so quick exits before
    // the 700ms debounce do not lose sub-block scroll progress.
    val latestBlocks by rememberUpdatedState(blocks)
    val latestBookmarked by rememberUpdatedState(bookmarked)
    val latestTitle by rememberUpdatedState(work.title)
    val latestCapture by rememberUpdatedState(::captureReadingPosition)
    DisposableEffect(work.id) {
        onDispose {
            if (latestBlocks.isEmpty()) return@onDispose
            val (index, subFraction) = latestCapture()
            reading.saveAuto(
                ReadingMark(
                    novelId = work.id,
                    title = latestTitle,
                    blockIndex = index,
                    inBlockFraction = subFraction,
                    totalBlocks = latestBlocks.size,
                    updatedAt = System.currentTimeMillis(),
                    bookmarked = latestBookmarked,
                ),
            )
        }
    }

    var lastSeek by remember { mutableIntStateOf(-1) }
    var seekJob by remember { mutableStateOf<Job?>(null) }

    fun seekToFraction(fraction: Float) {
        highlightedBlock = null
        val clamped = fraction.coerceIn(0f, 1f)
        if (paged && readerPages.isNotEmpty()) {
            val targetPage = (clamped * (readerPages.size - 1)).roundToInt().coerceIn(0, readerPages.lastIndex)
            if (targetPage != pagerState.currentPage || targetPage != lastSeek) {
                lastSeek = targetPage
                seekJob?.cancel()
                seekJob = scope.launch { pagerState.scrollToPage(targetPage) }
            }
            return
        }
        if (blocks.size <= 1) return
        val targetListItem = if (clamped >= 0.995f) {
            (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(blocks.size)
        } else {
            val targetBlock = (clamped * (blocks.size - 1)).roundToInt().coerceIn(0, blocks.lastIndex)
            listItemFromBlockIndex(targetBlock)
        }
        if (targetListItem != lastSeek) {
            lastSeek = targetListItem
            seekJob?.cancel()
            seekJob = scope.launch { listState.scrollToItem(targetListItem) }
        }
    }

    fun stepProgress(deltaSteps: Int) {
        if (blocks.size <= 1 || deltaSteps == 0) return
        lastSeek = -1
        if (paged && readerPages.isNotEmpty()) {
            val targetPage = (pagerState.currentPage + deltaSteps).coerceIn(0, readerPages.lastIndex)
            if (targetPage != pagerState.currentPage) {
                seekJob?.cancel()
                seekJob = scope.launch { pagerState.animateScrollToPage(targetPage) }
            }
            return
        }
        val (currentBlock, _) = captureReadingPosition()
        val currentPercent = (progressState.value * 100f).roundToInt().coerceIn(0, 100)
        val targetBlock = computeSteppedScrollBlock(
            blockCount = blocks.size,
            currentBlock = currentBlock,
            currentPercent = currentPercent,
            deltaSteps = deltaSteps,
        )
        val targetListItem = if (deltaSteps > 0 && targetBlock >= blocks.lastIndex) {
            (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(blocks.size)
        } else {
            listItemFromBlockIndex(targetBlock)
        }
        seekJob?.cancel()
        seekJob = scope.launch { listState.animateScrollToItem(targetListItem) }
    }

    fun togglePagedMode() {
        val (currentBlock, _) = captureReadingPosition()
        val nextPaged = !paged
        lastSeek = -1
        seekJob?.cancel()
        pendingModeTargetBlock = currentBlock
        settings.setReaderPaged(nextPaged)
    }

    val contentBackdrop = rememberCouiBackdrop()

    Box(
        Modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
        // Opaque backdrop source wrapping the paper background + novel content so
        // floating COUI top/bottom bars, the progress bar and its drag bubble blur real text behind them.
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(contentBackdrop)
                .background(palette.background),
        ) {
            if (blocks.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { chrome = !chrome }
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (work.isLoginOnly) R.string.reader_login_only else R.string.reader_no_content,
                        ),
                        kind = CouiTextKind.ItemSummary,
                        color = palette.subtle,
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (paged) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { chrome = !chrome },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val halfScreenWidth = maxWidth * 0.5f
                    BoxWithConstraints(
                        Modifier
                            .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                            .fillMaxSize()
                            .padding(
                                start = 22.dp,
                                end = 28.dp,
                                top = statusTop + 68.dp,
                                bottom = navBottom + 20.dp,
                            ),
                    ) {
                    val widthPx = with(density) { maxWidth.roundToPx() }
                    val heightPx = with(density) { maxHeight.roundToPx() }
                    LaunchedEffect(widthPx, heightPx) {
                        pagedContentSize = androidx.compose.ui.unit.IntSize(widthPx, heightPx)
                    }
                    if (readerPages.isNotEmpty()) {
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxSize(),
                        ) { pageIdx ->
                            val page = readerPages[pageIdx]
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .pointerInput(pageIdx, readerPages.size) {
                                        detectTapGestures { offset ->
                                            val w = size.width.toFloat()
                                            when {
                                                offset.x < w * 0.24f && pageIdx > 0 ->
                                                    scope.launch { pagerState.animateScrollToPage(pageIdx - 1) }
                                                offset.x > w * 0.76f && pageIdx < readerPages.lastIndex ->
                                                    scope.launch { pagerState.animateScrollToPage(pageIdx + 1) }
                                                else -> chrome = !chrome
                                            }
                                        }
                                    },
                            ) {
                                SelectionContainer {
                                    Column(
                                        Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        page.slices.forEach { slice ->
                                            when (slice) {
                                                is PageSlice.Heading -> Column(Modifier.padding(bottom = 10.dp)) {
                                                    BasicText(
                                                        text = slice.title.ifBlank { stringResource(R.string.untitled_work) },
                                                        style = TextStyle(
                                                            color = palette.ink,
                                                            fontSize = (style.fontSize + 6).sp,
                                                            fontWeight = FontWeight.Bold,
                                                            lineHeight = (style.fontSize + 14).sp,
                                                        ),
                                                    )
                                                    Spacer(Modifier.height(6.dp))
                                                    BasicText(
                                                        text = slice.author,
                                                        style = TextStyle(color = palette.subtle, fontSize = 13.sp),
                                                    )
                                                }

                                                is PageSlice.Chapter -> ChapterHeading(
                                                    title = slice.title,
                                                    fontSize = style.fontSize,
                                                    ink = palette.ink,
                                                    accent = accent,
                                                )

                                                is PageSlice.Paragraph -> BasicText(
                                                    text = slice.text,
                                                    inlineContent = slice.inlineContent,
                                                    style = bodyStyle,
                                                )

                                                is PageSlice.Image -> EmbeddedImage(
                                                    image = slice.image,
                                                    active = slice.blockIndex == highlightedBlock,
                                                    accent = accent,
                                                    subtle = palette.subtle,
                                                    onClick = { openImagePreview(slice.blockIndex) },
                                                )

                                                is PageSlice.PageBreak -> PageBreakLine(palette.subtle)

                                                is PageSlice.SeriesFooter -> if (series != null) {
                                                    SeriesFooterCard(
                                                        seriesTitle = series.title,
                                                        order = series.order,
                                                        prevId = prevEp?.id,
                                                        prevTitle = prevEp?.title,
                                                        nextId = nextEp?.id,
                                                        nextTitle = nextEp?.title,
                                                        onOpenEpisode = onOpenEpisode,
                                                        onOpenSeries = { onOpenSeries(series.seriesId, work.id) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BasicText(
                                        text = work.title.ifBlank { untitledTitle },
                                        style = TextStyle(
                                            color = palette.subtle.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = halfScreenWidth),
                                    )
                                    BasicText(
                                        text = "${pageIdx + 1} / ${readerPages.size}",
                                        style = TextStyle(
                                            color = palette.subtle.copy(alpha = 0.7f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { chrome = !chrome },
                ) {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .overscroll(overscroll),
                            contentPadding = PaddingValues(
                                start = 22.dp,
                                end = 28.dp,
                                top = statusTop + 68.dp,
                                bottom = navBottom + 124.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            item(key = "novel-heading") {
                                CenteredReadableBox {
                                    Column(Modifier.padding(bottom = 12.dp)) {
                                        BasicText(
                                            text = work.title.ifBlank { stringResource(R.string.untitled_work) },
                                            style = TextStyle(
                                                color = palette.ink,
                                                fontSize = (style.fontSize + 6).sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = (style.fontSize + 14).sp,
                                            ),
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        BasicText(
                                            text = work.userName,
                                            style = TextStyle(
                                                color = palette.subtle,
                                                fontSize = 13.sp,
                                            ),
                                        )
                                    }
                                }
                            }

                            items(blocks.size, key = { it }) { index ->
                                CenteredReadableBox {
                                    when (val block = blocks[index]) {
                                        is NovelBlock.Chapter -> ChapterHeading(
                                            title = block.title,
                                            fontSize = style.fontSize,
                                            ink = palette.ink,
                                            accent = accent,
                                        )

                                        is NovelBlock.Paragraph -> ParagraphText(
                                            paragraph = block,
                                            indentPrefix = NovelBlocks.resolveIndentPrefix(
                                                paragraph = block,
                                                indentSetting = style.indent,
                                                hasExplicitAuthorIndent = authorFormattedIndent,
                                            ),
                                            fontSizeSp = style.fontSize,
                                            baseWeight = style.weight,
                                            bodyStyle = bodyStyle,
                                            accent = accent,
                                            measurer = textMeasurer,
                                            onJumpPage = ::jumpToPixivSectionPage,
                                            onJumpUri = ::handleBodyUri,
                                        )

                                        is NovelBlock.Image -> EmbeddedImage(
                                            image = block.image,
                                            active = index == highlightedBlock,
                                            accent = accent,
                                            subtle = palette.subtle,
                                            onClick = { openImagePreview(index) },
                                        )

                                        is NovelBlock.PageBreak -> PageBreakLine(palette.subtle)
                                    }
                                }
                            }

                            if (series != null) {
                                item(key = "series-footer") {
                                    CenteredReadableBox {
                                        SeriesFooterCard(
                                            seriesTitle = series.title,
                                            order = series.order,
                                            prevId = prevEp?.id,
                                            prevTitle = prevEp?.title,
                                            nextId = nextEp?.id,
                                            nextTitle = nextEp?.title,
                                            onOpenEpisode = onOpenEpisode,
                                            onOpenSeries = { onOpenSeries(series.seriesId, work.id) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val chromeSlideExtraPx = with(density) { (navBottom + 44.dp).roundToPx() }

        // Floating top chrome (slide only, avoiding outer alpha layers over COUI RenderEffect surfaces).
        AnimatedVisibility(
            visible = chrome,
            enter = slideInVertically(tween(220)) { -it - chromeSlideExtraPx },
            exit = slideOutVertically(tween(220)) { -it - chromeSlideExtraPx },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            ReaderTopBar(
                title = work.title,
                backdrop = contentBackdrop,
                paperColor = palette.background,
                dark = palette.dark,
                ink = palette.ink,
                exporting = exporting,
                hasSeries = series != null,
                hasPrevEpisode = prevEp != null,
                hasNextEpisode = nextEp != null,
                onBack = onBack,
                onPrevEpisode = { prevEp?.let { onOpenEpisode(it.id) } },
                onNextEpisode = { nextEp?.let { onOpenEpisode(it.id) } },
                onOpenSeries = { series?.let { onOpenSeries(it.seriesId, work.id) } },
                onExport = {
                    if (exporting) return@ReaderTopBar
                    val body = NovelBlocks.toPlainText(blocks)
                    val header = buildString {
                        append(work.title).append('\n')
                        append(resources.getString(R.string.novel_export_author_line, work.userName)).append('\n')
                        append(PixivApi.NOVEL_PAGE_URL).append(work.id).append("\n\n")
                    }
                    if (downloadManager != null) {
                        val req = DownloadWorkRequest(
                            workId = work.id,
                            kind = HistoryEntry.KIND_NOVEL,
                            illustType = 0,
                            title = work.title,
                            userName = work.userName,
                            userId = work.userId,
                            thumbUrl = work.coverUrl,
                            xRestrict = work.xRestrict,
                            aiType = work.aiType,
                            typeLabel = resources.getString(R.string.filter_novel),
                            items = listOf(DownloadPageTarget.TextFile(0, header + body)),
                            offlineNovel = work,
                        )
                        downloadManager.enqueue(req)
                        Toast.makeText(
                            context,
                            resources.getString(R.string.download_task_enqueued),
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        exporting = true
                        scope.launch {
                            val name = ImageDownloader.safeName(
                                "pixiv_novel_${work.id}_${work.title}.txt",
                                "pixiv_novel_${work.id}.txt",
                            )
                            val result = runCatching { downloads.saveText(context, name, header + body) }
                            exporting = false
                            Toast.makeText(
                                context,
                                resources.getString(
                                    if (result.isSuccess) R.string.viewer_saved else R.string.viewer_save_failed,
                                    result.getOrNull() ?: "",
                                ),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
            )
        }

        // Non-persistent bottom dock: slide only so COUI backdrop blur & caustic surfaces
        // never get wrapped in a translucent offscreen alpha layer during hide/show transitions.
        AnimatedVisibility(
            visible = chrome && blocks.isNotEmpty(),
            enter = slideInVertically(tween(220)) { it + chromeSlideExtraPx },
            exit = slideOutVertically(tween(220)) { it + chromeSlideExtraPx },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBottom + 12.dp, start = 16.dp, end = 16.dp),
        ) {
            val toolbarItems = listOf(
                LabeledToolbarItem(
                    value = ReaderToolbarAction.TOC,
                    label = stringResource(R.string.reader_toc),
                    icon = CouiIcons.Outlined.ListFilter,
                    enabled = chapters.isNotEmpty(),
                ),
                LabeledToolbarItem(
                    value = ReaderToolbarAction.BOOKMARK,
                    label = stringResource(if (bookmarked) R.string.reader_bookmarked_short else R.string.reader_bookmark),
                    icon = if (bookmarked) LucideThin.BookmarkCheck else LucideThin.Bookmark,
                    selected = bookmarked,
                    tint = if (bookmarked) accent else null,
                ),
                LabeledToolbarItem(
                    value = ReaderToolbarAction.STYLE,
                    label = stringResource(R.string.reader_style),
                    icon = CouiIcons.Outlined.SliderCustom,
                ),
                LabeledToolbarItem(
                    value = ReaderToolbarAction.MODE,
                    label = stringResource(if (paged) R.string.reader_page_turn_scroll else R.string.reader_page_turn_paged),
                    icon = if (paged) CouiIcons.Outlined.LayoutSpliced else CouiIcons.Filled.BookOpen,
                ),
            )
            Column(
                modifier = Modifier
                    .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReaderBottomProgressBar(
                    backdrop = contentBackdrop,
                    dark = palette.dark,
                    accent = accent,
                    progress = progressState,
                    canSeek = if (paged) readerPages.size > 1 else blocks.size > 1,
                    canStepPrev = canStepPrevState,
                    canStepNext = canStepNextState,
                    onSeekFraction = ::seekToFraction,
                    onSeekFinished = { lastSeek = -1 },
                    onStepPrev = { stepProgress(-1) },
                    onStepNext = { stepProgress(1) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                )
                LabeledFloatingToolbar(
                    items = toolbarItems,
                    onItemClick = { action ->
                        when (action) {
                            ReaderToolbarAction.TOC -> showToc = true
                            ReaderToolbarAction.BOOKMARK -> {
                                val (currentBlock, inBlock) = captureReadingPosition()
                                val now = reading.toggleBookmark(
                                    ReadingMark(
                                        novelId = work.id,
                                        title = work.title,
                                        blockIndex = currentBlock,
                                        inBlockFraction = inBlock,
                                        totalBlocks = blocks.size,
                                        updatedAt = System.currentTimeMillis(),
                                        bookmarked = bookmarked,
                                    ),
                                )
                                bookmarked = now
                                Toast.makeText(
                                    context,
                                    resources.getString(if (now) R.string.reader_bookmarked else R.string.reader_unbookmarked),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            ReaderToolbarAction.STYLE -> showStyle.value = true
                            ReaderToolbarAction.MODE -> togglePagedMode()
                        }
                    },
                    backdrop = contentBackdrop,
                    modifier = Modifier.fillMaxWidth(),
                    dark = palette.dark,
                )
            }
        }
    }

    val dialogMaterial = if (windowBackdrop != null) CouiDialogDefaults.material(appDark) else null

    TypographySheet(
        visible = showStyle,
        style = style,
        dark = appDark,
        windowBackdrop = windowBackdrop,
        onFontSize = { settings.setReaderFontSize(it) },
        onWeight = { settings.setReaderWeight(it) },
        onIndent = { settings.setReaderIndent(it) },
        onPaperTheme = { settings.setReaderPaperTheme(it) },
        onLineSpacing = { settings.setReaderLineSpacing(it) },
        onReset = { settings.resetReaderStyle() },
    )

    TocDialog(
        visible = showToc,
        chapters = chapters,
        dark = appDark,
        material = dialogMaterial,
        windowBackdrop = windowBackdrop,
        onSelectBlock = { idx ->
            showToc = false
            jumpToBlock(idx)
        },
        onDismiss = { showToc = false },
    )

    pendingExternalUrl?.let { extUrl ->
        ExternalLinkConfirmDialog(
            visible = true,
            url = extUrl,
            dark = appDark,
            colors = CouiPageDefaults.themeColors(),
            material = dialogMaterial,
            backdrop = windowBackdrop,
            onDismiss = { pendingExternalUrl = null },
            onCopyUrl = {
                copyPlainText(
                    context = context,
                    label = "url",
                    text = extUrl,
                    toastMessage = resources.getString(R.string.detail_link_copied),
                )
            },
            onOpenUrl = {
                pendingExternalUrl = null
                openExternalUrl(context, extUrl)
            },
        )
    }

    val activePreviewIndex = previewImageIndex
    if (activePreviewIndex != null && viewerPages.isNotEmpty()) {
        BackHandler { previewImageIndex = null }
        ImageViewerContent(
            pages = viewerPages,
            initialPage = activePreviewIndex,
            loading = false,
            workId = "novel_${work.id}",
            downloads = downloads,
            settings = settings,
            onBack = { previewImageIndex = null },
        )
    }
}

@Composable
private fun ChapterHeading(
    title: String,
    fontSize: Int,
    ink: Color,
    accent: Color,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height((fontSize + 7).dp)
                .clip(CouiCapsuleShape)
                .background(accent),
        )
        Spacer(Modifier.width(10.dp))
        BasicText(
            text = title,
            style = TextStyle(
                color = ink,
                fontSize = (fontSize + 4).sp,
                fontWeight = FontWeight.Bold,
                lineHeight = ((fontSize + 4) * 1.4f).sp,
            ),
        )
    }
}

@Composable
private fun ParagraphText(
    paragraph: NovelBlock.Paragraph,
    indentPrefix: String,
    fontSizeSp: Int,
    baseWeight: Int,
    bodyStyle: TextStyle,
    accent: Color,
    measurer: TextMeasurer,
    onJumpPage: (Int) -> Unit,
    onJumpUri: (String) -> Unit,
) {
    val resources = LocalResources.current
    val density = LocalDensity.current
    val latestJumpPage by rememberUpdatedState(onJumpPage)
    val latestJumpUri by rememberUpdatedState(onJumpUri)
    val rendered = remember(paragraph, indentPrefix, fontSizeSp, baseWeight, bodyStyle, accent) {
        buildRenderedParagraph(
            paragraph = paragraph,
            indentPrefix = indentPrefix,
            fontSizeSp = fontSizeSp,
            baseWeight = baseWeight,
            bodyStyle = bodyStyle,
            accent = accent,
            jumpPageFormatter = { p -> resources.getString(R.string.reader_jump_page, p) },
            density = density,
            measurer = measurer,
            onJumpPage = { p -> latestJumpPage(p) },
            onJumpUri = { url -> latestJumpUri(url) },
        )
    }
    BasicText(
        text = rendered.text,
        inlineContent = rendered.inlineContent,
        style = bodyStyle,
    )
}

@Composable
private fun PageBreakLine(subtle: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.36f)
                .height(1.dp)
                .background(subtle.copy(alpha = 0.25f)),
        )
    }
}

@Composable
private fun EmbeddedImage(
    image: NovelImage?,
    active: Boolean,
    accent: Color,
    subtle: Color,
    onClick: () -> Unit,
) {
    if (image == null) {
        Text(
            text = stringResource(R.string.reader_image_missing),
            kind = CouiTextKind.ItemSummary,
            color = subtle,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    val shape = CouiShape(14.dp, 3f)
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .heightIn(min = 180.dp)
            .then(if (active) Modifier.border(2.dp, accent, shape) else Modifier)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        RetryableImage(
            url = image.displayUrl,
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SeriesFooterCard(
    seriesTitle: String,
    order: Int,
    prevId: String?,
    prevTitle: String?,
    nextId: String?,
    nextTitle: String?,
    onOpenEpisode: (String) -> Unit,
    onOpenSeries: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    Spacer(Modifier.height(16.dp))
    Group(title = seriesTitle.ifBlank { stringResource(R.string.detail_series) }) {
        Column(Modifier.padding(16.dp)) {
            if (order > 0) {
                Text(
                    text = stringResource(R.string.detail_series_order, order),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
                Spacer(Modifier.height(10.dp))
            }
            if (nextId != null) {
                PrimaryButton(
                    text = if (!nextTitle.isNullOrBlank()) {
                        "${stringResource(R.string.reader_next_episode)} · $nextTitle"
                    } else {
                        stringResource(R.string.reader_next_episode)
                    },
                    onClick = { onOpenEpisode(nextId) },
                )
                Spacer(Modifier.height(10.dp))
            } else {
                Text(
                    text = stringResource(R.string.reader_series_end),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
                Spacer(Modifier.height(10.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (prevId != null) {
                    SecondaryButton(
                        text = stringResource(R.string.reader_prev_episode),
                        onClick = { onOpenEpisode(prevId) },
                        modifier = Modifier.weight(1f),
                    )
                }
                SecondaryButton(
                    text = stringResource(R.string.series_view),
                    onClick = onOpenSeries,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReaderTopBar(
    title: String,
    backdrop: CouiBackdrop,
    paperColor: Color,
    dark: Boolean,
    ink: Color,
    exporting: Boolean,
    hasSeries: Boolean,
    hasPrevEpisode: Boolean,
    hasNextEpisode: Boolean,
    onBack: () -> Unit,
    onPrevEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    onOpenSeries: () -> Unit,
    onExport: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val exportLabel = if (exporting) "…" else stringResource(R.string.reader_export)
    val prevLabel = stringResource(R.string.reader_prev_episode)
    val nextLabel = stringResource(R.string.reader_next_episode)
    val seriesLabel = stringResource(R.string.series_title)
    val menuItems = remember(exportLabel, hasSeries, hasPrevEpisode, hasNextEpisode, prevLabel, nextLabel, seriesLabel) {
        buildList {
            add(CouiMenuItem(value = 0, text = exportLabel))
            if (hasPrevEpisode) add(CouiMenuItem(value = 1, text = prevLabel))
            if (hasNextEpisode) add(CouiMenuItem(value = 2, text = nextLabel))
            if (hasSeries) add(CouiMenuItem(value = 3, text = seriesLabel))
        }
    }
    TopAppBarSurface(
        modifier = Modifier.fillMaxWidth(),
        backdrop = backdrop,
        backgroundAlpha = 1f,
        gradientColor = paperColor,
        dark = dark,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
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
            Spacer(Modifier.width(8.dp))
            GlowSurface(
                backdrop = backdrop,
                dark = dark,
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp),
                shape = CouiCapsuleShape,
                whiteMaterial = true,
                interactive = false,
                foregroundComposition = true,
            ) {
                BasicText(
                    text = title,
                    style = TextStyle(
                        color = if (dark) Color.White else ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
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
                    modifier = Modifier.widthIn(min = 168.dp),
                    offset = DpOffset(0.dp, 8.dp),
                    style = CouiMenuDefaults.style(dark = dark),
                    items = menuItems,
                    onItemClick = { item ->
                        menuExpanded = false
                        when (item.value) {
                            0 -> onExport()
                            1 -> onPrevEpisode()
                            2 -> onNextEpisode()
                            3 -> onOpenSeries()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ReaderBottomProgressBar(
    backdrop: CouiBackdrop,
    dark: Boolean,
    accent: Color,
    progress: State<Float>,
    canSeek: Boolean,
    canStepPrev: State<Boolean>,
    canStepNext: State<Boolean>,
    onSeekFraction: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onStepPrev: () -> Unit,
    onStepNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val sliderAccent = CouiTheme.colorSchemeFor(dark).controlAccent
    val sliderColors = remember(sliderAccent, dark, canSeek) {
        CouiSliderDefaults.colors(sliderAccent, dark, enabled = canSeek)
    }
    var dragging by remember { mutableStateOf(false) }
    var draftFraction by remember { mutableFloatStateOf(0f) }
    var capsuleWidthPx by remember { mutableIntStateOf(0) }
    var bubbleWidthPx by remember { mutableIntStateOf(0) }
    var bubbleHeightPx by remember { mutableIntStateOf(0) }

    val displayFraction = (if (dragging) draftFraction else progress.value).coerceIn(0f, 1f)
    val percentInt = (displayFraction * 100f).roundToInt().coerceIn(0, 100)
    val trackPadPx = with(density) { 14.dp.toPx() }
    val bubbleGapPx = with(density) { 10.dp.roundToPx() }
    val fallbackBubbleH = with(density) { 32.dp.roundToPx() }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircleTopBarButton(
            icon = CouiIcons.Filled.Back,
            contentDescription = stringResource(R.string.reader_progress_prev_step),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onStepPrev()
            },
            backdrop = backdrop,
            dark = dark,
            enabled = canStepPrev.value,
            size = 40.dp,
            blurRadius = 25f,
            whiteMaterial = false,
            toolbarMaterial = true,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(44.dp),
            contentAlignment = Alignment.Center,
        ) {
            GlowSurface(
                backdrop = backdrop,
                dark = dark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .onSizeChanged { capsuleWidthPx = it.width },
                shape = CouiCapsuleShape,
                whiteMaterial = false,
                toolbarMaterial = true,
                blurRadius = 25f,
                interactive = false,
                foregroundComposition = true,
            ) {
                SteppedProgressSlider(
                    fraction = displayFraction,
                    colors = sliderColors,
                    dark = dark,
                    enabled = canSeek,
                    onDragStateChange = { isDragging ->
                        if (isDragging && !dragging) {
                            draftFraction = progress.value.coerceIn(0f, 1f)
                        }
                        dragging = isDragging
                    },
                    onValueChange = { nextFraction ->
                        draftFraction = nextFraction
                        onSeekFraction(nextFraction)
                    },
                    onValueChangeFinished = {
                        dragging = false
                        onSeekFinished()
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            val usablePx = (capsuleWidthPx - 2f * trackPadPx).coerceAtLeast(1f)
            val thumbCenterX = trackPadPx + displayFraction * usablePx
            val bubbleX = (thumbCenterX - bubbleWidthPx / 2f)
                .roundToInt()
                .coerceIn(0, (capsuleWidthPx - bubbleWidthPx).coerceAtLeast(0))
            val bubbleYOffset = (if (bubbleHeightPx > 0) bubbleHeightPx else fallbackBubbleH) + bubbleGapPx

            androidx.compose.animation.AnimatedVisibility(
                visible = dragging,
                enter = scaleIn(tween(140), initialScale = 0f),
                exit = scaleOut(tween(110), targetScale = 0f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(bubbleX, -bubbleYOffset) },
            ) {
                GlowSurface(
                    backdrop = backdrop,
                    dark = dark,
                    shape = CouiCapsuleShape,
                    preset = SpotlightPreset.OpaqueSmall2,
                    whiteMaterial = false,
                    toolbarMaterial = true,
                    blurRadius = 25f,
                    interactive = false,
                    foregroundComposition = true,
                    modifier = Modifier.onSizeChanged {
                        bubbleWidthPx = it.width
                        bubbleHeightPx = it.height
                    },
                ) {
                    BasicText(
                        text = "$percentInt%",
                        style = TextStyle(
                            color = if (dark) Color.White else CouiTheme.colorSchemeFor(false).onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }
        }
        CircleTopBarButton(
            icon = CouiIcons.Filled.Next,
            contentDescription = stringResource(R.string.reader_progress_next_step),
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onStepNext()
            },
            backdrop = backdrop,
            dark = dark,
            enabled = canStepNext.value,
            size = 40.dp,
            blurRadius = 25f,
            whiteMaterial = false,
            toolbarMaterial = true,
        )
    }
}

@Composable
private fun SteppedProgressSlider(
    fraction: Float,
    colors: CouiSliderColors,
    dark: Boolean,
    enabled: Boolean,
    onDragStateChange: (Boolean) -> Unit,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 100,
) {
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestFraction by rememberUpdatedState(fraction)
    val latestOnDragStateChange by rememberUpdatedState(onDragStateChange)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    var activeTouch by remember { mutableStateOf(false) }
    val trackHeightDp by animateDpAsState(
        targetValue = if (activeTouch) 10.dp else 6.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "readerSliderTrack",
    )
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (activeTouch) 9.dp else 7.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "readerSliderThumb",
    )
    val (spotspotlightInput, drawSpotlight) = rememberCouiSpotlight(
        interactive = enabled,
        preset = SpotlightPreset.OpaqueMedium1,
        dark = dark,
    )
    val trackPadPx = with(density) { 14.dp.toPx() }

    Canvas(
        modifier = modifier
            .then(spotspotlightInput)
            .pointerInput(enabled, steps, trackPadPx) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val usable = (size.width - 2f * trackPadPx).coerceAtLeast(1f)
                    val anchorX = down.position.x
                    val anchorFraction = latestFraction.coerceIn(0f, 1f)
                    var dragging = false
                    var completed = false
                    var lastStep = (anchorFraction * steps).roundToInt().coerceIn(0, steps)
                    activeTouch = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!dragging) {
                                    val inside = change.position.x in 0f..size.width.toFloat() &&
                                        change.position.y in -24f..(size.height + 24f)
                                    if (inside) {
                                        val tapped = ((change.position.x - trackPadPx) / usable).coerceIn(0f, 1f)
                                        val step = (tapped * steps).roundToInt().coerceIn(0, steps)
                                        if (step != lastStep) {
                                            performSteppedSliderHaptic(view, haptics, step == 0 || step == steps)
                                        }
                                        latestOnValueChange(step.toFloat() / steps)
                                        latestOnValueChangeFinished()
                                        change.consume()
                                    }
                                } else {
                                    latestOnDragStateChange(false)
                                    latestOnValueChangeFinished()
                                    change.consume()
                                }
                                completed = true
                                break
                            }

                            val dx = change.position.x - anchorX
                            val dy = change.position.y - down.position.y
                            if (!dragging) {
                                val slop = viewConfiguration.touchSlop * 0.5f
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                                    break
                                }
                                if (abs(dx) > slop) {
                                    dragging = true
                                    latestOnDragStateChange(true)
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val step = computeRelativeSliderStep(anchorFraction, dx, usable, steps)
                                if (step != lastStep) {
                                    lastStep = step
                                    performSteppedSliderHaptic(view, haptics, step == 0 || step == steps)
                                }
                                latestOnValueChange(step.toFloat() / steps)
                            }
                        }
                    } finally {
                        activeTouch = false
                        if (!completed) {
                            latestOnDragStateChange(false)
                            if (dragging) latestOnValueChangeFinished()
                        }
                    }
                }
            },
    ) {
        val usable = (size.width - 2f * trackPadPx).coerceAtLeast(1f)
        val trackHeight = trackHeightDp.toPx()
        val cy = size.height / 2f
        val radius = CornerRadius(trackHeight / 2f)

        drawRoundRect(
            color = colors.inactiveTrack,
            topLeft = Offset(trackPadPx, cy - trackHeight / 2f),
            size = Size(usable, trackHeight),
            cornerRadius = radius,
        )

        val clamped = fraction.coerceIn(0f, 1f)
        val activeWidth = (clamped * usable).coerceAtLeast(0f)
        if (activeWidth > 0f) {
            drawRoundRect(
                color = colors.activeTrack,
                topLeft = Offset(trackPadPx, cy - trackHeight / 2f),
                size = Size(activeWidth, trackHeight),
                cornerRadius = radius,
            )
        }

        drawSpotlight?.invoke(this)

        val thumbRadius = thumbRadiusDp.toPx()
        val thumbCenter = Offset(trackPadPx + activeWidth, cy)
        drawCircle(
            color = colors.thumbShadow,
            radius = thumbRadius + 2.dp.toPx(),
            center = thumbCenter + Offset(0f, 1.5.dp.toPx()),
        )
        drawCircle(
            color = colors.thumb,
            radius = thumbRadius,
            center = thumbCenter,
        )
    }
}

private fun performSteppedSliderHaptic(view: View, haptics: HapticFeedback, isEndpoint: Boolean) {
    val hapticCode = if (isEndpoint) 306 else 305
    if (view.performHapticFeedback(hapticCode)) return
    val fallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        if (isEndpoint) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
    } else {
        HapticFeedbackConstants.CLOCK_TICK
    }
    if (!view.performHapticFeedback(fallback)) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
}

/**
 * Computes the quantized step index when dragging relative to the current thumb position,
 * preventing an immediate jump to the finger's touch-down coordinate.
 */
internal fun computeRelativeSliderStep(
    anchorFraction: Float,
    deltaXPx: Float,
    usableWidthPx: Float,
    steps: Int = 100,
): Int {
    if (steps <= 0 || usableWidthPx <= 0f) return 0
    val raw = (anchorFraction.coerceIn(0f, 1f) + deltaXPx / usableWidthPx).coerceIn(0f, 1f)
    return (raw * steps).roundToInt().coerceIn(0, steps)
}

/**
 * Computes the next scroll-mode block index for a single +/-1 step (out of 100 slider ticks),
 * advancing at least one block when movement is possible so precision step buttons never stall.
 */
internal fun computeSteppedScrollBlock(
    blockCount: Int,
    currentBlock: Int,
    currentPercent: Int,
    deltaSteps: Int,
): Int {
    if (blockCount <= 1 || deltaSteps == 0) return currentBlock.coerceIn(0, (blockCount - 1).coerceAtLeast(0))
    val last = blockCount - 1
    val clampedCurrent = currentBlock.coerceIn(0, last)
    val clampedPercent = currentPercent.coerceIn(0, 100)
    val targetPercent = (clampedPercent + deltaSteps).coerceIn(0, 100)
    val scaledTarget = ((targetPercent / 100f) * last).roundToInt().coerceIn(0, last)
    return if (deltaSteps > 0) {
        if (clampedCurrent >= last) last else maxOf(clampedCurrent + 1, scaledTarget).coerceAtMost(last)
    } else {
        if (clampedCurrent <= 0) 0 else minOf(clampedCurrent - 1, scaledTarget).coerceAtLeast(0)
    }
}

private val SwatchShape = CachedCouiShape(14.dp, 3f)

@Composable
private fun TypographySheet(
    visible: MutableState<Boolean>,
    style: ReaderStyle,
    dark: Boolean,
    windowBackdrop: CouiBackdrop?,
    onFontSize: (Int) -> Unit,
    onWeight: (Int) -> Unit,
    onIndent: (Boolean) -> Unit,
    onPaperTheme: (PaperTheme) -> Unit,
    onLineSpacing: (Float) -> Unit,
    onReset: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val haptics = LocalHapticFeedback.current
    val checkIcon = LucideThin.Check
    val restartIcon = LucideThin.RotateCcw
    val sheetMaterial = if (CouiDialogDefaults.isMaterialSupported() && windowBackdrop != null) {
        CouiSheetDefaults.material(dark)
    } else {
        null
    }
    var confirmReset by remember { mutableStateOf(false) }

    BottomSheet(
        visible = visible,
        dark = dark,
        sheetHeight = null,
        showDragHandle = true,
        backdrop = windowBackdrop,
        material = sheetMaterial,
        leadingButton = CouiSheetButton(
            onClick = { visible.value = false },
            enabled = visible.value,
            icon = {
                Image(
                    imageVector = checkIcon,
                    contentDescription = stringResource(R.string.action_ok),
                    colorFilter = ColorFilter.tint(LocalCouiContentColor.current),
                    modifier = Modifier.size(22.dp),
                )
            },
        ),
        titleContent = {
            Text(
                text = stringResource(R.string.reader_style_title),
                kind = CouiTextKind.SheetTitle,
            )
        },
        trailingButton = CouiSheetButton(
            onClick = { confirmReset = true },
            enabled = visible.value,
            icon = {
                Image(
                    imageVector = restartIcon,
                    contentDescription = stringResource(R.string.share_format_reset),
                    colorFilter = ColorFilter.tint(LocalCouiContentColor.current),
                    modifier = Modifier.size(22.dp),
                )
            },
        ),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.reader_paper_theme),
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            modifier = Modifier.padding(horizontal = CouiPageDefaults.horizontalMargin + 4.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.horizontalMargin),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val themes = listOf(PaperTheme.SYSTEM, PaperTheme.IVORY, PaperTheme.SAGE, PaperTheme.DARK)
            themes.forEach { theme ->
                PaperSwatchChip(
                    theme = theme,
                    appDark = dark,
                    selected = style.paperTheme == theme,
                    accent = colors.accent,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPaperTheme(theme)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Group {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                Text(
                    text = stringResource(R.string.reader_font_size, style.fontSize),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FontStepButton(
                        label = "A-",
                        enabled = style.fontSize > 13,
                        dark = dark,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFontSize((style.fontSize - 1).coerceAtLeast(13))
                        },
                    )
                    Slider(
                        modifier = Modifier.weight(1f),
                        value = style.fontSize.toFloat(),
                        onValueChange = { onFontSize(it.roundToInt()) },
                        valueRange = 13f..23f,
                        steps = 9,
                    )
                    FontStepButton(
                        label = "A+",
                        enabled = style.fontSize < 23,
                        dark = dark,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFontSize((style.fontSize + 1).coerceAtMost(23))
                        },
                    )
                }
                Spacer(Modifier.height(14.dp))
                val spacings = listOf(1.6f, 1.9f, 2.2f)
                val spacingIndex = spacings.indices.minByOrNull { abs(spacings[it] - style.lineSpacing) } ?: 1
                Text(
                    text = stringResource(R.string.reader_line_spacing, spacings[spacingIndex].toString()),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
                Spacer(Modifier.height(8.dp))
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth(),
                    labels = listOf("1.6×", "1.9×", "2.2×"),
                    selectedIndex = spacingIndex,
                    onSelected = { onLineSpacing(spacings[it]) },
                    small = true,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.reader_weight),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
                Spacer(Modifier.height(8.dp))
                val weights = listOf(300, 400, 500, 700)
                SegmentedControl(
                    modifier = Modifier.fillMaxWidth(),
                    labels = listOf(
                        stringResource(R.string.reader_weight_light),
                        stringResource(R.string.reader_weight_regular),
                        stringResource(R.string.reader_weight_medium),
                        stringResource(R.string.reader_weight_bold),
                    ),
                    selectedIndex = weights.indexOf(style.weight).coerceAtLeast(0),
                    onSelected = { onWeight(weights[it]) },
                    small = true,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Group {
            SwitchSettingItem(
                title = stringResource(R.string.reader_indent),
                checked = style.indent,
                onCheckedChange = onIndent,
            )
        }
        Spacer(Modifier.height(16.dp))

        val sheetDialogBackdrop = rememberCouiWindowBackdrop()
        val sheetDialogMaterial = if (sheetDialogBackdrop != null) CouiDialogDefaults.material(dark) else null
        val destructiveColors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive)
        Dialog(
            visible = confirmReset,
            onDismissRequest = { confirmReset = false },
            title = stringResource(R.string.reader_style_reset_title),
            message = stringResource(R.string.reader_style_reset_message),
            dark = dark,
            material = sheetDialogMaterial,
            backdrop = sheetDialogBackdrop,
            confirmAction = CouiDialogAction(
                text = stringResource(R.string.reader_style_reset_confirm),
                onClick = {
                    onReset()
                    confirmReset = false
                },
                style = CouiDialogActionStyle.Primary,
                colors = destructiveColors,
            ),
            dismissAction = CouiDialogAction(
                text = stringResource(R.string.action_cancel),
                onClick = { confirmReset = false },
            ),
        )
    }
}

@Composable
private fun PaperSwatchChip(
    theme: PaperTheme,
    appDark: Boolean,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val swatchPalette = paperPalette(theme, appDark)
    val label = when (theme) {
        PaperTheme.SYSTEM -> stringResource(R.string.reader_paper_system)
        PaperTheme.IVORY -> stringResource(R.string.reader_paper_ivory)
        PaperTheme.SAGE -> stringResource(R.string.reader_paper_sage)
        PaperTheme.DARK -> stringResource(R.string.reader_paper_dark)
    }
    val interaction = remember { MutableInteractionSource() }
    val border = if (selected) {
        BorderStroke(2.dp, accent)
    } else {
        BorderStroke(0.5.dp, if (swatchPalette.dark) Color(0x33FFFFFF) else Color(0x26000000))
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(SwatchShape)
            .background(swatchPalette.background, SwatchShape)
            .border(border, SwatchShape)
            .couiButtonFeedback(swatchPalette.dark, interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (theme == PaperTheme.SYSTEM) {
                Canvas(Modifier.size(12.dp)) {
                    val strokeColor = if (appDark) Color(0xFFE8E6E1) else Color(0xFF232323)
                    drawCircle(color = Color(0xFFF7F5F0))
                    drawArc(
                        color = Color(0xFF141416),
                        startAngle = 90f,
                        sweepAngle = 180f,
                        useCenter = true,
                    )
                    drawCircle(
                        color = strokeColor.copy(alpha = 0.45f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            BasicText(
                text = label,
                style = TextStyle(
                    color = swatchPalette.ink,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FontStepButton(
    label: String,
    enabled: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(30.dp)
            .clip(CouiCapsuleShape)
            .background(if (dark) Color(0x1FFFFFFF) else Color(0x12000000), CouiCapsuleShape)
            .couiButtonFeedback(dark, interaction, enabled)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (enabled) colors.title else colors.summary.copy(alpha = 0.45f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun TocDialog(
    visible: Boolean,
    chapters: List<Pair<Int, String>>,
    dark: Boolean,
    material: com.itos.coui.dialog.CouiDialogMaterial?,
    windowBackdrop: CouiBackdrop?,
    onSelectBlock: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    Dialog(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        material = material,
        backdrop = windowBackdrop,
        title = stringResource(R.string.reader_toc),
        confirmAction = CouiDialogAction(stringResource(R.string.action_cancel), onClick = onDismiss),
    ) {
        Column(
            Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            chapters.forEachIndexed { index, (blockIdx, title) ->
                Item(onClick = { onSelectBlock(blockIdx) }) {
                    Text(
                        text = title,
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (index < chapters.lastIndex) Divider()
            }
        }
    }
}

private sealed interface PageSlice {
    data class Heading(val title: String, val author: String) : PageSlice
    data class Chapter(val title: String) : PageSlice
    data class Paragraph(
        val text: AnnotatedString,
        val inlineContent: Map<String, InlineTextContent>,
    ) : PageSlice
    data class Image(val blockIndex: Int, val image: NovelImage?) : PageSlice
    data object PageBreak : PageSlice
    data object SeriesFooter : PageSlice
}

private data class ReaderPage(
    val firstBlockIndex: Int,
    val slices: List<PageSlice>,
)

private fun paginateNovelBlocks(
    blocks: List<NovelBlock>,
    title: String,
    author: String,
    fontSize: Int,
    baseWeight: Int,
    indent: Boolean,
    hasExplicitAuthorIndent: Boolean,
    bodyStyle: TextStyle,
    accent: Color,
    jumpPageFormatter: (Int) -> String,
    hasSeriesFooter: Boolean,
    widthPx: Int,
    heightPx: Int,
    density: androidx.compose.ui.unit.Density,
    measurer: TextMeasurer,
    onJumpPage: (Int) -> Unit,
    onJumpUri: (String) -> Unit,
): List<ReaderPage> {
    if (widthPx <= 0 || heightPx <= 0) return emptyList()
    val maxWidth = widthPx.coerceAtLeast(1)
    val gapPx = with(density) { 12.dp.roundToPx() }
    val footerReservePx = with(density) { 26.dp.roundToPx() }
    val pageLimit = (heightPx - footerReservePx).coerceAtLeast(120)
    val pages = mutableListOf<ReaderPage>()
    var currentSlices = mutableListOf<PageSlice>()
    var currentHeight = 0
    var currentFirstBlock = 0

    fun flushPage(nextBlockIndex: Int) {
        if (currentSlices.isNotEmpty()) {
            pages.add(ReaderPage(currentFirstBlock, currentSlices))
            currentSlices = mutableListOf()
            currentHeight = 0
            currentFirstBlock = nextBlockIndex
        }
    }

    fun appendSlice(slice: PageSlice, sliceHeight: Int, blockIndex: Int) {
        val add = if (currentSlices.isEmpty()) sliceHeight else sliceHeight + gapPx
        if (currentSlices.isNotEmpty() && currentHeight + add > pageLimit) {
            flushPage(blockIndex)
        }
        if (currentSlices.isEmpty()) currentFirstBlock = blockIndex
        currentSlices.add(slice)
        currentHeight += if (currentSlices.size == 1) sliceHeight else sliceHeight + gapPx
    }

    val headingResult = measurer.measure(
        text = title,
        style = TextStyle(
            fontSize = (fontSize + 6).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (fontSize + 14).sp,
        ),
        constraints = Constraints(maxWidth = maxWidth),
    )
    val headingHeight = headingResult.size.height + with(density) { 36.dp.roundToPx() }
    appendSlice(PageSlice.Heading(title, author), headingHeight, 0)

    blocks.forEachIndexed { index, block ->
        when (block) {
            is NovelBlock.PageBreak -> {
                if (currentSlices.isNotEmpty()) flushPage(index + 1)
            }

            is NovelBlock.Chapter -> {
                val res = measurer.measure(
                    text = block.title,
                    style = TextStyle(
                        fontSize = (fontSize + 4).sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = ((fontSize + 4) * 1.4f).sp,
                    ),
                    constraints = Constraints(maxWidth = (maxWidth - with(density) { 14.dp.roundToPx() }).coerceAtLeast(1)),
                )
                val h = res.size.height + with(density) { 20.dp.roundToPx() }
                appendSlice(PageSlice.Chapter(block.title), h, index)
            }

            is NovelBlock.Image -> {
                val h = with(density) { 220.dp.roundToPx() }
                appendSlice(PageSlice.Image(index, block.image), h, index)
            }

            is NovelBlock.Paragraph -> {
                val indentPrefix = NovelBlocks.resolveIndentPrefix(
                    paragraph = block,
                    indentSetting = indent,
                    hasExplicitAuthorIndent = hasExplicitAuthorIndent,
                )
                val rendered = buildRenderedParagraph(
                    paragraph = block,
                    indentPrefix = indentPrefix,
                    fontSizeSp = fontSize,
                    baseWeight = baseWeight,
                    bodyStyle = bodyStyle,
                    accent = accent,
                    jumpPageFormatter = jumpPageFormatter,
                    density = density,
                    measurer = measurer,
                    onJumpPage = onJumpPage,
                    onJumpUri = onJumpUri,
                )
                if (rendered.text.isEmpty()) return@forEachIndexed
                val layout = measurer.measure(
                    text = rendered.text,
                    style = bodyStyle,
                    placeholders = rendered.placeholders,
                    constraints = Constraints(maxWidth = maxWidth),
                )
                var lineStart = 0
                while (lineStart < layout.lineCount) {
                    val available = pageLimit - (if (currentSlices.isEmpty()) 0 else currentHeight + gapPx)
                    if (available < bodyStyle.lineHeight.value * density.density && currentSlices.isNotEmpty()) {
                        flushPage(index)
                        continue
                    }
                    val startTop = layout.getLineTop(lineStart)
                    var lineEnd = lineStart
                    while (lineEnd + 1 < layout.lineCount &&
                        layout.getLineBottom(lineEnd + 1) - startTop <= available
                    ) {
                        lineEnd++
                    }
                    val charStart = layout.getLineStart(lineStart)
                    val charEnd = layout.getLineEnd(lineEnd, visibleEnd = false).coerceAtLeast(charStart)
                    val chunk = rendered.text.subSequence(charStart, charEnd)
                    val chunkHeight = (layout.getLineBottom(lineEnd) - startTop).roundToInt().coerceAtLeast(1)
                    appendSlice(PageSlice.Paragraph(chunk, rendered.inlineContent), chunkHeight, index)
                    lineStart = lineEnd + 1
                    if (lineStart < layout.lineCount) flushPage(index)
                }
            }
        }
    }

    if (hasSeriesFooter) {
        val footerHeight = with(density) { 180.dp.roundToPx() }
        appendSlice(PageSlice.SeriesFooter, footerHeight, blocks.lastIndex.coerceAtLeast(0))
    }
    flushPage(blocks.size)
    return pages
}

private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
