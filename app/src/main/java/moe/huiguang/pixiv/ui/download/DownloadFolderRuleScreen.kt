/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.media.DownloadFolderRule
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.components.RadioSettingItem
import moe.huiguang.pixiv.ui.common.SecondaryTopBar

private data class FolderRulePresetSpec(
    val rule: DownloadFolderRule,
    val titleRes: Int,
    val summaryRes: Int,
)

private val PRESET_FOLDER_RULES = listOf(
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_ARTIST,
        titleRes = R.string.download_rule_artist_title,
        summaryRes = R.string.download_rule_artist_summary,
    ),
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_ARTIST_ID,
        titleRes = R.string.download_rule_artist_id_title,
        summaryRes = R.string.download_rule_artist_id_summary,
    ),
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_WORK,
        titleRes = R.string.download_rule_work_title,
        summaryRes = R.string.download_rule_work_summary,
    ),
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_ARTIST_WORK,
        titleRes = R.string.download_rule_artist_work_title,
        summaryRes = R.string.download_rule_artist_work_summary,
    ),
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_TYPE,
        titleRes = R.string.download_rule_type_title,
        summaryRes = R.string.download_rule_type_summary,
    ),
    FolderRulePresetSpec(
        rule = DownloadFolderRule.BY_MONTH,
        titleRes = R.string.download_rule_month_title,
        summaryRes = R.string.download_rule_month_summary,
    ),
)

/** Secondary settings page for choosing the automatic archive subfolder rule. */
@Composable
fun DownloadFolderRuleScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val overscroll = rememberCouiOverscrollEffect()
    val scroll = rememberScrollState()
    val state by settings.state.collectAsState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .couiBackdrop(backdrop)
                .background(colors.background),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .couiVerticalScroll(scroll, overscrollEffect = overscroll)
                    .padding(top = statusTop + 56.dp + 8.dp, bottom = navBottom + 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier
                        .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                        .fillMaxWidth(),
                ) {
                    Group(title = stringResource(R.string.download_folder_rule_page_title)) {
                        Column(Modifier.selectableGroup()) {
                            PRESET_FOLDER_RULES.forEachIndexed { index, spec ->
                                if (index > 0) Divider()
                                RadioSettingItem(
                                    title = stringResource(spec.titleRes),
                                    summary = stringResource(spec.summaryRes),
                                    selected = state.downloadFolderRule == spec.rule,
                                    onSelect = { settings.setDownloadFolderRule(spec.rule) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        SecondaryTopBar(
            title = stringResource(R.string.download_folder_rule_page_title),
            backdrop = backdrop,
            onBack = onBack,
        )
    }
}
