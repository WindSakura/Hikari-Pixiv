package moe.huiguang.pixiv.ui.dev

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.components.NextChevron
import moe.huiguang.pixiv.ui.settings.SettingsSubpageScaffold

private data class DevMockPageSpec(
    val key: String,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descRes: Int,
)

private val DEV_MOCK_PAGES = listOf(
    DevMockPageSpec("onboarding", R.string.dev_page_onboarding, R.string.dev_page_onboarding_desc),
    DevMockPageSpec("home", R.string.dev_page_home, R.string.dev_page_home_desc),
    DevMockPageSpec("search", R.string.dev_page_search, R.string.dev_page_search_desc),
    DevMockPageSpec("profile", R.string.dev_page_profile, R.string.dev_page_profile_desc),
    DevMockPageSpec("following", R.string.dev_page_following, R.string.dev_page_following_desc),
    DevMockPageSpec("history", R.string.dev_page_history, R.string.dev_page_history_desc),
    DevMockPageSpec("bookmarks", R.string.dev_page_bookmarks, R.string.dev_page_bookmarks_desc),
    DevMockPageSpec("author", R.string.dev_page_author, R.string.dev_page_author_desc),
    DevMockPageSpec("detail", R.string.dev_page_detail, R.string.dev_page_detail_desc),
    DevMockPageSpec("search_results", R.string.dev_page_search_results, R.string.dev_page_search_results_desc),
    DevMockPageSpec("tag", R.string.dev_page_tag, R.string.dev_page_tag_desc),
)

/**
 * Developer options screen unlocked by tapping the About version row 5 times.
 * Lists completely offline simulated UI previews powered by procedural vector artwork.
 */
@Composable
fun DeveloperOptionsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
    onOpenMockPage: (String) -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val state by settings.state.collectAsState()

    SettingsSubpageScaffold(
        title = stringResource(R.string.dev_options_title),
        onBack = onBack,
    ) {
        Group(title = stringResource(R.string.dev_group_simulation)) {
            DEV_MOCK_PAGES.forEachIndexed { index, spec ->
                if (index > 0) Divider()
                Item(
                    onClick = { onOpenMockPage(spec.key) },
                    trailing = { NextChevron() },
                    summary = {
                        Text(
                            text = stringResource(spec.descRes),
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(spec.titleRes),
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                    )
                }
            }
        }

        if (state.developerModeEnabled) {
            Spacer(Modifier.height(4.dp))
            Group {
                Item(
                    onClick = {
                        settings.setDeveloperModeEnabled(false)
                        onBack()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.dev_exit_mode),
                        kind = CouiTextKind.ItemTitle,
                        color = colors.accent,
                    )
                }
            }
        }
    }
}
