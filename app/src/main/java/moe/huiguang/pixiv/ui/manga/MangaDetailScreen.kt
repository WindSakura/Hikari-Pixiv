/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.manga

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.itos.coui.icons.CouiIcons
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.media.DownloadManager
import moe.huiguang.pixiv.data.media.ImageDownloader
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.TranslationService
import moe.huiguang.pixiv.data.repo.EngagementRepository
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.icons.LucideThin
import moe.huiguang.pixiv.ui.detail.ArtworkCache
import moe.huiguang.pixiv.ui.detail.ArtworkDetailController
import moe.huiguang.pixiv.ui.detail.ArtworkDetailKind
import moe.huiguang.pixiv.ui.detail.ArtworkDetailScaffold
import moe.huiguang.pixiv.ui.detail.rememberArtworkDetailController

/**
 * Dedicated Manga work detail screen, independent from illustration detail so
 * chapter/reading-direction/multi-page manga UX can evolve independently.
 */
@Composable
fun MangaDetailScreen(
    workId: String,
    api: PixivApi,
    cache: ArtworkCache,
    downloads: ImageDownloader,
    downloadManager: DownloadManager? = null,
    engagement: EngagementRepository,
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenViewer: (Int) -> Unit,
    onOpenComments: (replyId: String?, focus: Boolean, authorId: String?, commentsDisabled: Boolean) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenSeries: (String, String) -> Unit,
    onOpenLinked: (String, String) -> Unit,
    onSearchTag: (String) -> Unit,
    onOpenAsNovel: (String) -> Unit,
    translation: TranslationService? = null,
) {
    val controller = rememberArtworkDetailController(
        workId = workId,
        api = api,
        cache = cache,
        downloads = downloads,
        downloadManager = downloadManager,
        engagement = engagement,
        settings = settings,
    )
    MangaDetailContent(
        controller = controller,
        api = api,
        onBack = onBack,
        onOpenViewer = onOpenViewer,
        onOpenComments = onOpenComments,
        onOpenAuthor = onOpenAuthor,
        onOpenSeries = onOpenSeries,
        onOpenLinked = onOpenLinked,
        onSearchTag = onSearchTag,
        onOpenAsNovel = onOpenAsNovel,
        translation = translation,
    )
}

/**
 * Renders manga-specific detail behavior over an already initialized
 * [ArtworkDetailController], allowing seamless handoff from URL-resolved routes.
 */
@Composable
fun MangaDetailContent(
    controller: ArtworkDetailController,
    api: PixivApi,
    onBack: () -> Unit,
    onOpenViewer: (Int) -> Unit,
    onOpenComments: (replyId: String?, focus: Boolean, authorId: String?, commentsDisabled: Boolean) -> Unit,
    onOpenAuthor: (String) -> Unit,
    onOpenSeries: (String, String) -> Unit,
    onOpenLinked: (String, String) -> Unit,
    onSearchTag: (String) -> Unit,
    onOpenAsNovel: (String) -> Unit,
    translation: TranslationService? = null,
) {
    ArtworkDetailScaffold(
        controller = controller,
        kind = ArtworkDetailKind.MANGA,
        api = api,
        onBack = onBack,
        onOpenViewer = onOpenViewer,
        onOpenComments = onOpenComments,
        onOpenAuthor = onOpenAuthor,
        onOpenSeries = onOpenSeries,
        onOpenLinked = onOpenLinked,
        onSearchTag = onSearchTag,
        onOpenAsNovel = onOpenAsNovel,
        primaryViewIcon = { detail, pages ->
            val multiPage = maxOf(pages.size, detail.pageCount) > 1
            if (multiPage) CouiIcons.Filled.BookOpen else LucideThin.Maximize2
        },
        primaryViewDescription = { detail, pages ->
            val multiPage = maxOf(pages.size, detail.pageCount) > 1
            stringResource(
                if (multiPage) R.string.detail_action_read_manga else R.string.detail_action_view_image,
            )
        },
        translation = translation,
    )
}
