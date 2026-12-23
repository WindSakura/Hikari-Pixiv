/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SeriesLink
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.TranslationService
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.CenteredReadableBox
import moe.huiguang.pixiv.design.components.RetryErrorState
import moe.huiguang.pixiv.design.components.SecondaryButton
import moe.huiguang.pixiv.design.components.WorkRow
import moe.huiguang.pixiv.design.components.formatUiError
import moe.huiguang.pixiv.ui.common.SecondaryTopBar
import moe.huiguang.pixiv.ui.common.rememberTranslatedNovelTitle
import moe.huiguang.pixiv.ui.common.workMeta

/**
 * Series listing. Pixiv has no list endpoint, so [PixivApi.seriesEpisodes]
 * rebuilds it by walking prev/next — the list fills in progressively.
 */
@Composable
fun SeriesScreen(
    kind: String,
    seriesId: String,
    startId: String,
    api: PixivApi,
    onBack: () -> Unit,
    onOpen: (SeriesLink) -> Unit,
    settings: SettingsStore? = null,
    translation: TranslationService? = null,
) {
    val colors = CouiPageDefaults.themeColors()
    val resources = LocalResources.current
    val backdrop = rememberCouiBackdrop()
    val errorBackdrop = rememberCouiBackdrop()
    val overscroll = com.itos.coui.scroll.rememberCouiOverscrollEffect()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isNovel = kind == "novel"
    val translationConfig = settings?.state?.collectAsState()?.value?.translationConfig
    var title by remember(seriesId) { mutableStateOf<String?>(null) }
    var episodes by remember(seriesId) { mutableStateOf<List<SeriesLink>>(emptyList()) }
    var loading by remember(seriesId) { mutableStateOf(true) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }
    var loadingMore by remember(seriesId) { mutableStateOf(false) }
    var loadMoreError by remember(seriesId) { mutableStateOf<String?>(null) }
    var ended by remember(seriesId) { mutableStateOf(false) }
    var reloadKey by remember(seriesId) { mutableIntStateOf(0) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(seriesId, startId, reloadKey) {
        loading = true
        error = null
        try {
            if (isNovel) {
                runCatching { api.novelSeries(seriesId)?.title }.getOrNull()?.let { title = it }
                val content = api.novelSeriesContent(seriesId)
                if (!content?.episodes.isNullOrEmpty()) {
                    episodes = content.episodes
                } else if (startId.isNotBlank()) {
                    // If the batch endpoint refuses (limit/region), fall back to the
                    // prev/next walk so the list still opens when a starting work ID is known.
                    episodes = api.seriesEpisodes(
                        seriesId = seriesId,
                        startId = startId,
                        isNovel = true,
                        cap = 20,
                    )
                }
            } else {
                if (startId.isNotBlank()) {
                    runCatching { api.illust(startId)?.series?.title }.getOrNull()?.let { title = it }
                }
                val loaded = api.seriesEpisodes(
                    seriesId = seriesId,
                    startId = startId,
                    isNovel = false,
                    onProgress = { partial -> episodes = partial },
                )
                episodes = loaded
                if (title.isNullOrBlank() && loaded.isNotEmpty()) {
                    runCatching { api.illust(loaded.first().id)?.series?.title }.getOrNull()?.let { title = it }
                }
            }
        } catch (c: CancellationException) {
            throw c
        } catch (err: Throwable) {
            if (episodes.isEmpty()) {
                error = formatUiError(err, resources)
            }
        }
        loading = false
    }

    fun triggerLoadMore() {
        if (loadingMore || episodes.isEmpty()) return
        loadingMore = true
        loadMoreError = null
        scope.launch {
            val last = episodes.last()
            try {
                val more = if (isNovel) {
                    val contentMore = api.novelSeriesContent(
                        seriesId = seriesId,
                        limit = 30,
                        lastOrder = last.order,
                    )?.episodes.orEmpty().filter { ep -> episodes.none { it.id == ep.id } }
                    contentMore.ifEmpty { api.seriesMore(last.id, true, 10) }
                } else {
                    api.seriesMore(last.id, false, 10)
                }
                if (more.isEmpty()) {
                    ended = true
                } else {
                    episodes = (episodes + more)
                        .distinctBy { it.id }
                        .sortedWith(compareBy { if (it.order > 0) it.order else Int.MAX_VALUE })
                }
            } catch (c: CancellationException) {
                throw c
            } catch (err: Throwable) {
                loadMoreError = formatUiError(err, resources)
            }
            loadingMore = false
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(errorBackdrop)
                .background(colors.background),
        )
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(backdrop)
                .background(colors.background),
        ) {
            if (episodes.isEmpty()) {
                when {
                    loading -> {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.search_loading),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        }
                    }

                    error != null -> {
                        RetryErrorState(
                            error = error,
                            onRetry = { reloadKey++ },
                            backdrop = errorBackdrop,
                        )
                    }

                    else -> {
                        RetryErrorState(
                            error = stringResource(R.string.series_empty),
                            onRetry = { reloadKey++ },
                            backdrop = errorBackdrop,
                        )
                    }
                }
            } else {
                val rowKind = if (isNovel) HistoryEntry.KIND_NOVEL else HistoryEntry.KIND_ILLUST
                LazyColumn(
                    Modifier
                        .fillMaxSize()
                        .overscroll(overscroll),
                    contentPadding = PaddingValues(
                        top = statusTop + 56.dp + 8.dp,
                        bottom = navBottom + 24.dp,
                    ),
                ) {
                    item(key = "count") {
                        CenteredReadableBox {
                            Text(
                                text = stringResource(R.string.series_count, episodes.size),
                                kind = CouiTextKind.GroupTitle,
                                color = colors.summary,
                                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp),
                            )
                        }
                    }

                    items(episodes, key = { it.id }) { link ->
                        val rawItemTitle = link.title.ifBlank { link.id }
                        val displayTitle = if (
                            isNovel &&
                            link.title.isNotBlank() &&
                            translation != null &&
                            translationConfig != null
                        ) {
                            rememberTranslatedNovelTitle(
                                title = link.title,
                                service = translation,
                                config = translationConfig,
                            ).ifBlank { rawItemTitle }
                        } else {
                            rawItemTitle
                        }
                        CenteredReadableBox {
                            WorkRow(
                                thumbUrl = link.thumbUrl,
                                title = displayTitle,
                                author = link.userName,
                                meta = stringResource(R.string.detail_series_order, link.order) +
                                    " · " + workMeta(rowKind, link.illustType, link.id),
                                highlighted = link.id == startId,
                                onClick = { onOpen(link) },
                            )
                        }
                    }

                    if (episodes.size >= 20) {
                        item(key = "more") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (ended) {
                                    Text(
                                        text = stringResource(R.string.series_end),
                                        kind = CouiTextKind.ItemSummary,
                                        color = colors.summary,
                                    )
                                } else if (loadMoreError != null) {
                                    RetryErrorState(
                                        error = loadMoreError,
                                        onRetry = ::triggerLoadMore,
                                        backdrop = errorBackdrop,
                                        fillScreen = false,
                                    )
                                } else {
                                    SecondaryButton(
                                        text = stringResource(
                                            if (loadingMore) R.string.search_loading else R.string.series_load_more,
                                        ),
                                        onClick = ::triggerLoadMore,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val rawSeriesTitle = title?.takeIf { it.isNotBlank() }
        val displaySeriesTitle = if (rawSeriesTitle != null) {
            if (isNovel && translation != null && translationConfig != null) {
                rememberTranslatedNovelTitle(
                    title = rawSeriesTitle,
                    service = translation,
                    config = translationConfig,
                ).ifBlank { rawSeriesTitle }
            } else {
                rawSeriesTitle
            }
        } else {
            stringResource(R.string.series_title)
        }
        SecondaryTopBar(
            title = displaySeriesTitle,
            backdrop = backdrop,
            onBack = onBack,
        )
    }
}
