package moe.huiguang.pixiv.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.media.DownloadManager
import moe.huiguang.pixiv.data.media.DownloadTaskStatus
import moe.huiguang.pixiv.data.store.AppLanguage
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.data.store.ThemeMode
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.components.NextChevron
import moe.huiguang.pixiv.design.components.RadioSettingItem
import moe.huiguang.pixiv.design.components.SwitchSettingItem
import moe.huiguang.pixiv.nav.ExternalLinkIntegration
import moe.huiguang.pixiv.ui.common.SecondaryTopBar

/** Settings: account summary, content filter, language, appearance, visual effects, interaction, storage and about. */
@Composable
fun SettingsScreen(
    settings: SettingsStore,
    downloadManager: DownloadManager? = null,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onClearCaches: () -> Unit,
    onOpenLogin: () -> Unit = {},
    onOpenAccountManagement: () -> Unit = {},
    onOpenAccountInfo: () -> Unit = {},
    onOpenContentFilter: () -> Unit = {},
    onOpenQualitySettings: () -> Unit = {},
    onOpenHomeLayoutSettings: () -> Unit = {},
    onOpenShareFormat: () -> Unit = {},
    onOpenDownloadSettings: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenLanguageSettings: () -> Unit = {},
    onOpenAutomationSettings: () -> Unit = {},
    onLoggedOut: () -> Unit = { settings.logout() },
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors()
    val backdrop = rememberCouiBackdrop()
    val windowBackdrop = rememberCouiWindowBackdrop()
    val overscroll = rememberCouiOverscrollEffect()
    val scroll = rememberScrollState()
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by settings.state.collectAsState()
    val activeDownload = downloadManager?.currentTask?.collectAsState()?.value
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var awaitingOpenByDefaultReturn by remember { mutableStateOf(false) }
    var externalLinksApproved by remember(state.externalAppLinksEnabled) {
        mutableStateOf(
            state.externalAppLinksEnabled && ExternalLinkIntegration.hasApprovedExternalLinks(context),
        )
    }

    fun refreshExternalLinksApproval(warnIfUnselected: Boolean = false) {
        val approved = state.externalAppLinksEnabled &&
            ExternalLinkIntegration.hasApprovedExternalLinks(context)
        externalLinksApproved = approved
        if (warnIfUnselected && state.externalAppLinksEnabled && !approved) {
            Toast.makeText(
                context,
                resources.getString(R.string.settings_open_by_default_unselected_toast),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    DisposableEffect(lifecycleOwner, state.externalAppLinksEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val warn = awaitingOpenByDefaultReturn
                awaitingOpenByDefaultReturn = false
                refreshExternalLinksApproval(warnIfUnselected = warn)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentLanguageLabel = when (state.language) {
        AppLanguage.SYSTEM -> stringResource(R.string.settings_language_system)
        AppLanguage.SIMPLIFIED_CHINESE -> stringResource(R.string.settings_language_zh)
        AppLanguage.TRADITIONAL_CHINESE_HK -> stringResource(R.string.settings_language_hk)
        AppLanguage.ENGLISH -> stringResource(R.string.settings_language_en)
        AppLanguage.JAPANESE -> stringResource(R.string.settings_language_ja)
    }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var cleared by remember { mutableStateOf(false) }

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
                    Group(title = stringResource(R.string.settings_account)) {
                    val activeAccount = state.activeAccount
                    val hasAccounts = state.session != null || state.accounts.isNotEmpty()
                    val accountManageSummary = when {
                        state.session != null -> {
                            val label = activeAccount?.name?.takeIf { it.isNotBlank() }
                                ?: state.sessionUserName.takeIf { it.isNotBlank() }
                                ?: "UID ${state.session!!.userId}"
                            if (state.accounts.size > 1) {
                                stringResource(
                                    R.string.settings_account_multi_summary,
                                    label,
                                    state.accounts.size,
                                )
                            } else {
                                "$label · UID ${state.session!!.userId}"
                            }
                        }
                        else -> stringResource(R.string.settings_not_logged_in)
                    }
                    Item(
                        onClick = if (hasAccounts) onOpenAccountManagement else onOpenLogin,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = accountManageSummary,
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = if (hasAccounts) {
                                stringResource(R.string.account_manage_title)
                            } else {
                                stringResource(R.string.login_title)
                            },
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                    if (state.session != null) {
                        Divider()
                        Item(
                            onClick = onOpenAccountInfo,
                            trailing = { NextChevron() },
                            summary = {
                                Text(
                                    text = stringResource(R.string.account_info_entry_summary),
                                    kind = CouiTextKind.ItemSummary,
                                    color = colors.summary,
                                )
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.account_info_title),
                                kind = CouiTextKind.ItemTitle,
                                color = colors.title,
                            )
                        }
                        Divider()
                        Item(onClick = { confirmLogout = true }) {
                            Text(
                                text = stringResource(R.string.profile_logout),
                                kind = CouiTextKind.ItemTitle,
                                color = colors.title,
                            )
                        }
                    }
                }

                Group(title = stringResource(R.string.profile_group_content)) {
                    Item(
                        onClick = onOpenContentFilter,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_content_filter_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_content_filter),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Group(title = stringResource(R.string.settings_app_language_group)) {
                    Item(
                        onClick = onOpenLanguageSettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = currentLanguageLabel,
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_app_language),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Group(title = stringResource(R.string.settings_appearance)) {
                    Column(Modifier.selectableGroup()) {
                        RadioSettingItem(
                            title = stringResource(R.string.settings_theme_system),
                            selected = state.themeMode == ThemeMode.SYSTEM,
                            onSelect = { settings.setThemeMode(ThemeMode.SYSTEM) },
                        )
                        Divider()
                        RadioSettingItem(
                            title = stringResource(R.string.settings_theme_light),
                            selected = state.themeMode == ThemeMode.LIGHT,
                            onSelect = { settings.setThemeMode(ThemeMode.LIGHT) },
                        )
                        Divider()
                        RadioSettingItem(
                            title = stringResource(R.string.settings_theme_dark),
                            selected = state.themeMode == ThemeMode.DARK,
                            onSelect = { settings.setThemeMode(ThemeMode.DARK) },
                        )
                    }
                    Divider()
                    Item(
                        onClick = onOpenHomeLayoutSettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_home_layout_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_home_layout),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Group(title = stringResource(R.string.settings_visual_effects)) {
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_contour_glow),
                        summary = stringResource(R.string.settings_contour_glow_summary),
                        checked = state.contourGlow,
                        onCheckedChange = { settings.setContourGlow(it) },
                    )
                }

                Group(title = stringResource(R.string.settings_interaction)) {
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_scroll_to_top),
                        summary = stringResource(R.string.settings_scroll_to_top_summary),
                        checked = state.bottomBarScrollToTop,
                        onCheckedChange = { settings.setBottomBarScrollToTop(it) },
                    )
                    Divider()
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_left_handed),
                        summary = stringResource(R.string.settings_left_handed_summary),
                        checked = state.leftHanded,
                        onCheckedChange = { settings.setLeftHanded(it) },
                    )
                    Divider()
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_following_author_works),
                        summary = stringResource(R.string.settings_following_author_works_summary),
                        checked = state.showFollowingAuthorWorks,
                        onCheckedChange = { settings.setShowFollowingAuthorWorks(it) },
                    )
                    Divider()
                    Item(
                        onClick = onOpenAutomationSettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_automation_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_automation),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                    Divider()
                    Item(
                        onClick = onOpenShareFormat,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_share_format_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_share_format),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Group(title = stringResource(R.string.settings_external_links)) {
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_process_text_enabled),
                        summary = stringResource(R.string.settings_process_text_enabled_summary),
                        checked = state.processTextEnabled,
                        onCheckedChange = { enabled ->
                            settings.setProcessTextEnabled(enabled)
                            ExternalLinkIntegration.sync(
                                context = context,
                                processTextEnabled = enabled,
                                externalAppLinksEnabled = state.externalAppLinksEnabled,
                            )
                        },
                    )
                    Divider()
                    SwitchSettingItem(
                        title = stringResource(R.string.settings_external_links_enabled),
                        summary = stringResource(R.string.settings_external_links_enabled_summary),
                        checked = state.externalAppLinksEnabled,
                        onCheckedChange = { enabled ->
                            settings.setExternalAppLinksEnabled(enabled)
                            ExternalLinkIntegration.sync(
                                context = context,
                                processTextEnabled = state.processTextEnabled,
                                externalAppLinksEnabled = enabled,
                            )
                            val approved = enabled && ExternalLinkIntegration.hasApprovedExternalLinks(context)
                            externalLinksApproved = approved
                            if (enabled && !approved) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.settings_open_by_default_unselected_toast),
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                    )
                    if (state.externalAppLinksEnabled) {
                        Divider()
                        Item(
                            onClick = {
                                awaitingOpenByDefaultReturn = true
                                val pkgUri = Uri.parse("package:${context.packageName}")
                                val opened = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkgUri),
                                        )
                                    }.isSuccess
                                } else {
                                    false
                                }
                                if (!opened) {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri),
                                        )
                                    }
                                }
                            },
                            trailing = { NextChevron() },
                            summary = {
                                Text(
                                    text = stringResource(
                                        if (externalLinksApproved) {
                                            R.string.settings_open_by_default_approved_summary
                                        } else {
                                            R.string.settings_open_by_default_summary
                                        },
                                    ),
                                    kind = CouiTextKind.ItemSummary,
                                    color = if (externalLinksApproved) colors.summary else colors.accent,
                                )
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.settings_open_by_default),
                                kind = CouiTextKind.ItemTitle,
                                color = colors.title,
                            )
                        }
                    }
                }

                Group(title = stringResource(R.string.settings_storage)) {
                    Item(
                        onClick = onOpenQualitySettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_quality_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_quality),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                    Divider()
                    val downloadSummary = when (activeDownload?.status) {
                        DownloadTaskStatus.DOWNLOADING -> stringResource(
                            R.string.settings_download_feature_active,
                            activeDownload.completedCount,
                            activeDownload.totalCount,
                        )
                        else -> stringResource(R.string.settings_download_feature_summary)
                    }
                    Item(
                        onClick = onOpenDownloadSettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = downloadSummary,
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_download_feature),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                    Divider()
                    Item(
                        onClick = onOpenNotificationSettings,
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(R.string.settings_notifications_summary),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_notifications),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                    Divider()
                    Item(
                        onClick = { confirmClear = true },
                        trailing = { NextChevron() },
                        summary = {
                            Text(
                                text = stringResource(
                                    if (cleared) R.string.settings_clear_done else R.string.settings_clear_summary,
                                ),
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.settings_clear_cache),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Group {
                    Item(
                        onClick = onOpenAbout,
                        trailing = { NextChevron() },
                    ) {
                        Text(
                            text = stringResource(R.string.about_title),
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
                }
            }
        }

        SecondaryTopBar(
            title = stringResource(R.string.settings_title),
            backdrop = backdrop,
            onBack = onBack,
        )
    }

    val dialogMaterial = if (windowBackdrop != null) CouiDialogDefaults.material(dark) else null
    val destructiveColors = CouiDialogDefaults.primaryActionColors(CouiDialogDefaults.colors(dark).destructive)
    Dialog(
        visible = confirmLogout,
        onDismissRequest = { confirmLogout = false },
        title = if (state.accounts.size > 1) {
            stringResource(R.string.account_logout_all_confirm)
        } else {
            stringResource(R.string.profile_logout_confirm)
        },
        message = if (state.accounts.size > 1) {
            stringResource(R.string.account_logout_all_message)
        } else {
            stringResource(R.string.profile_logout_message)
        },
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_confirm),
            onClick = {
                onLoggedOut()
                confirmLogout = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = destructiveColors,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { confirmLogout = false },
        ),
    )

    Dialog(
        visible = confirmClear,
        onDismissRequest = { confirmClear = false },
        title = stringResource(R.string.settings_clear_cache),
        message = stringResource(R.string.settings_clear_message),
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_confirm),
            onClick = {
                onClearCaches()
                cleared = true
                confirmClear = false
            },
            style = CouiDialogActionStyle.Primary,
            colors = destructiveColors,
        ),
        dismissAction = CouiDialogAction(
            text = stringResource(R.string.action_cancel),
            onClick = { confirmClear = false },
        ),
    )
}
