/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SeriesLink
import moe.huiguang.pixiv.data.model.SeriesNav
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.TranslationConfig
import moe.huiguang.pixiv.data.net.TranslationService
import moe.huiguang.pixiv.design.components.NavigationItem
import moe.huiguang.pixiv.design.components.WorkRow

/**
 * Official series block: title, previous/next episode and the "view series"
 * entry. Neighbours use the same thumbnail row as history/bookmarks.
 */
@Composable
fun SeriesSection(
    series: SeriesNav,
    currentId: String,
    isNovel: Boolean,
    api: PixivApi,
    onOpenWork: (String) -> Unit,
    onOpenSeries: () -> Unit,
    insetInGrid: Boolean = false,
    translation: TranslationService? = null,
    translationConfig: TranslationConfig? = null,
) {
    val colors = CouiPageDefaults.themeColors()
    val kind = if (isNovel) HistoryEntry.KIND_NOVEL else HistoryEntry.KIND_ILLUST
    var currentOrder by remember(series.seriesId, currentId, series.order) { mutableIntStateOf(series.order) }
    var prevLink by remember(series.seriesId, currentId, series.prev?.id) { mutableStateOf(series.prev) }
    var nextLink by remember(series.seriesId, currentId, series.next?.id) { mutableStateOf(series.next) }

    LaunchedEffect(series.seriesId, currentId, series.prev?.id, series.next?.id, isNovel) {
        if (isNovel) {
            val needOrderOrNeighbors = currentOrder <= 0 || (prevLink == null && nextLink == null)
            val episodeList = if (needOrderOrNeighbors) {
                runCatching { api.novelSeriesAllEpisodes(series.seriesId) }.getOrDefault(emptyList())
            } else {
                val windowOffset = (currentOrder - 15).coerceAtLeast(0)
                val windowed = runCatching {
                    api.novelSeriesContent(series.seriesId, lastOrder = windowOffset)?.episodes
                }.getOrNull().orEmpty()
                if (windowed.isEmpty() && windowOffset > 0) {
                    runCatching { api.novelSeriesContent(series.seriesId)?.episodes }.getOrNull().orEmpty()
                } else {
                    windowed
                }
            }
            if (episodeList.isNotEmpty()) {
                val byId = episodeList.associateBy { it.id }
                val currentIdx = episodeList.indexOfFirst { it.id == currentId }
                if (currentIdx >= 0) {
                    if (currentOrder <= 0) currentOrder = episodeList[currentIdx].order
                    if (prevLink == null && nextLink == null) {
                        prevLink = episodeList.getOrNull(currentIdx - 1)
                        nextLink = episodeList.getOrNull(currentIdx + 1)
                    }
                }
                prevLink?.let { link -> byId[link.id]?.let { prevLink = it.copy(available = link.available) } }
                nextLink?.let { link -> byId[link.id]?.let { nextLink = it.copy(available = link.available) } }
            }
        } else {
            if (currentOrder <= 0 || (prevLink == null && nextLink == null)) {
                val episodes = runCatching {
                    api.seriesEpisodes(series.seriesId, currentId, isNovel = false)
                }.getOrDefault(emptyList())
                val currentIdx = episodes.indexOfFirst { it.id == currentId }
                if (currentIdx >= 0) {
                    if (currentOrder <= 0) currentOrder = episodes[currentIdx].order
                    if (prevLink == null && nextLink == null) {
                        prevLink = episodes.getOrNull(currentIdx - 1)
                        nextLink = episodes.getOrNull(currentIdx + 1)
                    }
                }
            }
            prevLink?.takeIf { it.thumbUrl.isBlank() || it.userName.isBlank() }?.let { link ->
                runCatching { api.illust(link.id) }.getOrNull()?.let { detail ->
                    prevLink = link.copy(
                        thumbUrl = detail.thumbUrl,
                        userName = detail.userName,
                        illustType = detail.illustType,
                    )
                }
            }
            nextLink?.takeIf { it.thumbUrl.isBlank() || it.userName.isBlank() }?.let { link ->
                runCatching { api.illust(link.id) }.getOrNull()?.let { detail ->
                    nextLink = link.copy(
                        thumbUrl = detail.thumbUrl,
                        userName = detail.userName,
                        illustType = detail.illustType,
                    )
                }
            }
        }
    }

    val seriesBody: @Composable ColumnScope.() -> Unit = {
        val rawTitle = series.title.ifBlank { series.seriesId }
        val displayTitle = if (
            isNovel &&
            series.title.isNotBlank() &&
            translation != null &&
            translationConfig != null
        ) {
            rememberTranslatedNovelTitle(
                title = series.title,
                service = translation,
                config = translationConfig,
            ).ifBlank { rawTitle }
        } else {
            rawTitle
        }
        Item(
            summary = {
                if (currentOrder > 0) {
                    Text(
                        text = stringResource(R.string.detail_series_order, currentOrder),
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                    )
                }
            },
        ) {
            Text(
                text = displayTitle,
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Divider()
        SeriesNeighbourRow(
            label = stringResource(R.string.series_prev),
            link = prevLink,
            fallback = stringResource(R.string.series_first),
            kind = kind,
            isNovel = isNovel,
            onOpen = onOpenWork,
            translation = translation,
            translationConfig = translationConfig,
        )
        Divider()
        SeriesNeighbourRow(
            label = stringResource(R.string.series_next),
            link = nextLink,
            fallback = stringResource(R.string.series_last),
            kind = kind,
            isNovel = isNovel,
            onOpen = onOpenWork,
            translation = translation,
            translationConfig = translationConfig,
        )
        Divider()
        NavigationItem(
            identity = series.seriesId,
            summary = {
                Text(
                    text = stringResource(R.string.series_view_summary),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                )
            },
            onClick = onOpenSeries,
        ) {
            Text(
                text = stringResource(R.string.series_view),
                kind = CouiTextKind.ItemTitle,
                color = colors.accent,
            )
        }
    }

    if (insetInGrid) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.detail_series),
                kind = CouiTextKind.GroupTitle,
                color = colors.summary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(CouiPageDefaults.shape)
                    .background(colors.card),
                content = seriesBody,
            )
        }
    } else {
        Group(title = stringResource(R.string.detail_series), content = seriesBody)
    }
}

@Composable
private fun SeriesNeighbourRow(
    label: String,
    link: SeriesLink?,
    fallback: String,
    kind: String,
    isNovel: Boolean,
    onOpen: (String) -> Unit,
    translation: TranslationService? = null,
    translationConfig: TranslationConfig? = null,
) {
    val usable = link?.takeIf { it.available }
    val rawTitle = usable?.let { it.title.ifBlank { it.id } } ?: fallback
    val displayTitle = if (
        isNovel &&
        usable != null &&
        usable.title.isNotBlank() &&
        translation != null &&
        translationConfig != null
    ) {
        rememberTranslatedNovelTitle(
            title = usable.title,
            service = translation,
            config = translationConfig,
        ).ifBlank { rawTitle }
    } else {
        rawTitle
    }
    WorkRow(
        thumbUrl = usable?.thumbUrl.orEmpty(),
        title = displayTitle,
        author = usable?.userName.orEmpty(),
        meta = if (usable != null) {
            "$label · ${workMeta(kind, if (isNovel) -1 else usable.illustType, usable.id)}"
        } else {
            label
        },
        onClick = { usable?.let { onOpen(it.id) } },
        enabled = usable != null,
        surface = false,
    )
}
