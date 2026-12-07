package moe.huiguang.pixiv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.store.HomeDisplayLayout
import moe.huiguang.pixiv.data.store.SettingsStore

/**
 * Secondary settings page for configuring each Home single-category page
 * (插画 / 漫画 / 小说) independently between waterfall and list views.
 */
@Composable
fun HomeLayoutSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val state by settings.state.collectAsState()
    val layoutOptions = listOf(
        HomeDisplayLayout.WATERFALL to stringResource(R.string.bookmarks_layout_waterfall),
        HomeDisplayLayout.LIST to stringResource(R.string.bookmarks_layout_list),
    )

    SettingsSubpageScaffold(
        title = stringResource(R.string.settings_home_layout),
        onBack = onBack,
    ) {
        OptionRadioGroup(
            title = stringResource(R.string.filter_illust),
            options = layoutOptions,
            selected = state.homeIllustLayout,
            onSelect = { settings.setHomeLayout(SearchCategory.ILLUST, it) },
        )
        OptionRadioGroup(
            title = stringResource(R.string.filter_manga),
            options = layoutOptions,
            selected = state.homeMangaLayout,
            onSelect = { settings.setHomeLayout(SearchCategory.MANGA, it) },
        )
        OptionRadioGroup(
            title = stringResource(R.string.filter_novel),
            summary = stringResource(R.string.settings_home_layout_novel_summary),
            options = layoutOptions,
            selected = state.homeNovelLayout,
            onSelect = { settings.setHomeLayout(SearchCategory.NOVEL, it) },
        )
    }
}
