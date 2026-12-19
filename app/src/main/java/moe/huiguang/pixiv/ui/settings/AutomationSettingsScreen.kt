package moe.huiguang.pixiv.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.net.TranslationProvider
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.components.SwitchSettingItem

/**
 * Secondary subpage (`设置 -> 互动 -> 自动化`) configuring linked automatic
 * actions triggered around bookmarking and downloading (all disabled by default).
 */
@Composable
fun AutomationSettingsScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val state by settings.state.collectAsState()

    SettingsSubpageScaffold(
        title = stringResource(R.string.settings_automation),
        onBack = onBack,
    ) {
        Group(title = stringResource(R.string.settings_automation_group)) {
            SwitchSettingItem(
                title = stringResource(R.string.settings_auto_follow_on_bookmark),
                summary = stringResource(R.string.settings_auto_follow_on_bookmark_summary),
                checked = state.autoFollowOnBookmark,
                onCheckedChange = { settings.setAutoFollowOnBookmark(it) },
            )
            Divider()
            SwitchSettingItem(
                title = stringResource(R.string.settings_auto_download_on_bookmark),
                summary = stringResource(R.string.settings_auto_download_on_bookmark_summary),
                checked = state.autoDownloadOnBookmark,
                onCheckedChange = { settings.setAutoDownloadOnBookmark(it) },
            )
            Divider()
            SwitchSettingItem(
                title = stringResource(R.string.settings_auto_bookmark_on_download),
                summary = stringResource(R.string.settings_auto_bookmark_on_download_summary),
                checked = state.autoBookmarkOnDownload,
                onCheckedChange = { settings.setAutoBookmarkOnDownload(it) },
            )
        }

        Group(title = stringResource(R.string.settings_automation_privacy_group)) {
            SwitchSettingItem(
                title = stringResource(R.string.settings_default_private_follow),
                summary = stringResource(R.string.settings_default_private_follow_summary),
                checked = state.defaultPrivateFollow,
                onCheckedChange = { settings.setDefaultPrivateFollow(it) },
            )
            Divider()
            SwitchSettingItem(
                title = stringResource(R.string.settings_default_private_bookmark),
                summary = stringResource(R.string.settings_default_private_bookmark_summary),
                checked = state.defaultPrivateBookmark,
                onCheckedChange = { settings.setDefaultPrivateBookmark(it) },
            )
        }

        Group(title = stringResource(R.string.settings_automation_translation_group)) {
            SwitchSettingItem(
                title = stringResource(R.string.settings_auto_translate),
                summary = stringResource(
                    if (state.translationProvider == TranslationProvider.OFF) {
                        R.string.settings_auto_translate_summary_disabled
                    } else {
                        R.string.settings_auto_translate_summary
                    },
                ),
                checked = state.autoTranslate,
                onCheckedChange = { settings.setAutoTranslate(it) },
            )
        }

        Group(title = stringResource(R.string.settings_automation_browsing_group)) {
            SwitchSettingItem(
                title = stringResource(R.string.settings_immersive_viewing),
                summary = stringResource(R.string.settings_immersive_viewing_summary),
                checked = state.immersiveViewing,
                onCheckedChange = { settings.setImmersiveViewing(it) },
            )
        }
    }
}
