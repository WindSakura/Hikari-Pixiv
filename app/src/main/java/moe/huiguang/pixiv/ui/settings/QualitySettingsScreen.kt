/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.menu.CouiMenuItem
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.data.store.SettingsStore

/** Secondary settings page for waterfall thumbnail, list thumbnail, and detail cover image quality. */
@Composable
fun QualitySettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val state by settings.state.collectAsState()
    val cardQualityOptions = listOf(
        ImageQuality.LOW to stringResource(R.string.quality_tier_low),
        ImageQuality.MEDIUM to stringResource(R.string.quality_tier_medium),
        ImageQuality.HIGH to stringResource(R.string.quality_tier_high),
    )
    val detailQualityOptions = cardQualityOptions + (
        ImageQuality.ORIGINAL to stringResource(R.string.quality_tier_original)
    )

    SettingsSubpageScaffold(
        title = stringResource(R.string.settings_quality),
        onBack = onBack,
    ) {
        @Composable
        fun qualityRow(
            title: Int,
            summary: Int,
            selected: ImageQuality,
            onSelect: (ImageQuality) -> Unit,
            options: List<Pair<ImageQuality, String>> = cardQualityOptions,
            first: Boolean = false,
            last: Boolean = false,
        ) {
            MenuSettingItem(
                title = stringResource(title),
                summary = stringResource(summary),
                valueText = options.first { it.first == selected }.second,
                items = options.map { (tier, label) ->
                    CouiMenuItem(value = tier, text = label, selected = tier == selected)
                },
                first = first,
                last = last,
                onSelect = onSelect,
            )
        }
        Group {
            qualityRow(R.string.quality_waterfall, R.string.quality_waterfall_summary,
                state.waterfallQuality, settings::setWaterfallQuality, first = true)
            Divider()
            qualityRow(R.string.quality_list, R.string.quality_list_summary,
                state.listQuality, settings::setListQuality)
            Divider()
            qualityRow(R.string.quality_detail, R.string.quality_detail_summary,
                state.detailQuality, settings::setDetailQuality, detailQualityOptions)
            Divider()
            qualityRow(R.string.quality_viewer, R.string.quality_viewer_summary,
                state.viewerQuality, settings::setViewerQuality, detailQualityOptions, last = true)
        }
    }
}
