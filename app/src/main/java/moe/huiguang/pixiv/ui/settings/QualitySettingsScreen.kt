package moe.huiguang.pixiv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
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
        OptionRadioGroup(
            title = stringResource(R.string.quality_waterfall),
            summary = stringResource(R.string.quality_waterfall_summary),
            options = cardQualityOptions,
            selected = state.waterfallQuality,
            onSelect = settings::setWaterfallQuality,
        )
        OptionRadioGroup(
            title = stringResource(R.string.quality_list),
            summary = stringResource(R.string.quality_list_summary),
            options = cardQualityOptions,
            selected = state.listQuality,
            onSelect = settings::setListQuality,
        )
        OptionRadioGroup(
            title = stringResource(R.string.quality_detail),
            summary = stringResource(R.string.quality_detail_summary),
            options = detailQualityOptions,
            selected = state.detailQuality,
            onSelect = settings::setDetailQuality,
        )
    }
}
