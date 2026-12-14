package moe.huiguang.pixiv.ui.profile

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import com.itos.coui.scroll.couiVerticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Group
import com.itos.coui.layout.Item
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.UserProfile
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.design.AdaptiveTokens
import moe.huiguang.pixiv.design.components.TabTopBar
import moe.huiguang.pixiv.design.components.NextChevron
import moe.huiguang.pixiv.design.components.RetryableImage
import moe.huiguang.pixiv.design.components.artworkSource
import moe.huiguang.pixiv.design.components.captureBeforePress
import moe.huiguang.pixiv.design.components.controlSource
import moe.huiguang.pixiv.design.components.rememberArtworkAnchor
import moe.huiguang.pixiv.design.components.rememberControlAnchor
import moe.huiguang.pixiv.design.components.withMotion
import moe.huiguang.pixiv.design.components.StatValue
import moe.huiguang.pixiv.ui.author.AuthorAvatar
import moe.huiguang.pixiv.ui.author.UidCopyChip
import moe.huiguang.pixiv.ui.common.copyPlainText

@Composable
fun ProfileTopBar(
    scroll: ScrollState,
    backdrop: CouiBackdrop,
    statusTop: Dp,
) {
    val collapsed by remember(scroll) { derivedStateOf { scroll.value > 24 } }
    TabTopBar(
        title = stringResource(R.string.tab_me),
        backdrop = backdrop,
        collapsed = collapsed,
        statusTop = statusTop,
    )
}

/**
 * "我的" tab: account card (avatar / name / UID), a read-only statistics
 * capsule, then the browse, settings and about entries. Signing out lives in
 * Settings, not here.
 */
@Composable
fun ProfileTab(
    padding: PaddingValues,
    settings: SettingsStore,
    api: PixivApi,
    profileCache: SelfProfileCache,
    scroll: ScrollState = rememberScrollState(),
    staticBackdrop: CouiBackdrop,
    scrollToTopTick: Int = 0,
    onLogin: () -> Unit,
    onOpenAccountManagement: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenTagBookmarks: () -> Unit = {},
    onOpenContentFilter: () -> Unit = {},
    onOpenProfileList: (uid: String, kind: String) -> Unit = { _, _ -> },
    onOpenImagePreview: (imageUrl: String, tag: String) -> Unit = { _, _ -> },
) {
    val colors = CouiPageDefaults.themeColors()
    val state by settings.state.collectAsState()
    val session = state.session

    var profile by remember(session?.userId) { mutableStateOf<UserProfile?>(null) }
    var worksCount by remember(session?.userId) { mutableStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(session?.userId, resumeTick) {
        val uid = session?.userId ?: return@LaunchedEffect
        profileCache.get(uid)?.let {
            profile = it.profile
            worksCount = it.worksCount
        }
        val loaded = runCatching { api.user(uid) }.getOrNull() ?: return@LaunchedEffect
        val works = runCatching { api.userWorkCount(uid) }.getOrDefault(0)
        profile = loaded
        worksCount = works
        profileCache.put(uid, SelfProfileCache.Entry(loaded, works))
        settings.updateAccountProfile(
            userId = uid,
            name = loaded.name,
            avatarUrl = loaded.avatarUrl,
        )
    }

    @Suppress("UNUSED_VARIABLE")
    val unusedBackdrop = staticBackdrop
    var handledScrollToTopTick by rememberSaveable { mutableIntStateOf(scrollToTopTick) }
    LaunchedEffect(scrollToTopTick) {
        if (scrollToTopTick > handledScrollToTopTick) {
            handledScrollToTopTick = scrollToTopTick
            scroll.animateScrollTo(0)
        }
    }
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
        .asPaddingValues().calculateTopPadding()

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .consumeWindowInsets(padding),
    ) {
        val minScrollHeight = maxHeight + 96.dp
        Column(
            Modifier
                .fillMaxSize()
                .couiVerticalScroll(scroll)
                .heightIn(min = minScrollHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .widthIn(max = AdaptiveTokens.ReadableMaxWidth)
                    .fillMaxWidth(),
            ) {
                Spacer(Modifier.height(statusTop + 64.dp))
        if (session == null) {
            Group(title = stringResource(R.string.profile_group_account)) {
                val login = rememberControlAnchor(R.string.login_title, 20.dp)
                Item(
                    modifier = Modifier.controlSource(login, colors.card),
                    summary = {
                        Text(
                            text = stringResource(R.string.profile_login_summary),
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                    },
                    trailing = { NextChevron() },
                    onClick = { login.withMotion(onLogin) },
                ) {
                    Text(
                        text = stringResource(R.string.login_title),
                        kind = CouiTextKind.ItemTitle,
                        color = colors.title,
                    )
                }
            }
        } else {
            val activeAccount = state.activeAccount
            val coverUrl = profile?.backgroundUrl.orEmpty()
            val stats = listOf(
                StatValue("${profile?.following ?: 0}", stringResource(R.string.profile_following)) {
                    onOpenProfileList(session.userId, "following")
                },
                StatValue("${profile?.mypixivCount ?: 0}", stringResource(R.string.profile_mypixiv)) {
                    onOpenProfileList(session.userId, "mypixiv")
                },
                StatValue("$worksCount", stringResource(R.string.profile_works)) {
                    onOpenProfileList(session.userId, "works")
                },
            )
            if (coverUrl.isNotBlank()) {
                AccountCoverCard(
                    coverUrl = coverUrl,
                    profile = profile,
                    fallbackName = activeAccount?.name.orEmpty().ifBlank { state.sessionUserName },
                    fallbackAvatarUrl = activeAccount?.avatarUrl.orEmpty(),
                    handle = activeAccount?.account.orEmpty(),
                    uid = session.userId,
                    accountCount = state.accounts.size,
                    stats = stats,
                    dark = CouiTheme.isDark,
                    colors = colors,
                    onClick = onOpenAccountManagement,
                    onOpenImagePreview = onOpenImagePreview,
                )
            } else {
                Group {
                    AccountHeader(
                        profile = profile,
                        fallbackName = activeAccount?.name.orEmpty().ifBlank { state.sessionUserName },
                        fallbackAvatarUrl = activeAccount?.avatarUrl.orEmpty(),
                        handle = activeAccount?.account.orEmpty(),
                        uid = session.userId,
                        accountCount = state.accounts.size,
                        dark = CouiTheme.isDark,
                        colors = colors,
                        onClick = onOpenAccountManagement,
                        onOpenImagePreview = onOpenImagePreview,
                    )
                    AccountStatsRow(stats = stats, colors = colors)
                }
            }
        }

        Group(title = stringResource(R.string.profile_group_browse)) {
            val history = rememberControlAnchor(R.string.profile_history, 0.dp)
            Item(
                modifier = Modifier.controlSource(history, colors.card),
                onClick = { history.withMotion(onOpenHistory) },
                trailing = { NextChevron() },
            ) {
                Text(
                    text = stringResource(R.string.profile_history),
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                )
            }
            Divider()
            val bookmarks = rememberControlAnchor(R.string.profile_bookmarks, 0.dp)
            Item(
                modifier = Modifier.controlSource(bookmarks, colors.card),
                onClick = { bookmarks.withMotion(onOpenBookmarks) },
                trailing = { NextChevron() },
            ) {
                Text(
                    text = stringResource(R.string.profile_bookmarks),
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                )
            }
            Divider()
            val tags = rememberControlAnchor(R.string.tag_manager_tab_favorite, 0.dp)
            Item(
                modifier = Modifier.controlSource(tags, colors.card),
                onClick = { tags.withMotion(onOpenTagBookmarks) },
                trailing = { NextChevron() },
            ) {
                Text(
                    text = stringResource(R.string.tag_manager_tab_favorite),
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                )
            }
        }

        Group {
            val settingsRow = rememberControlAnchor(R.string.settings_title, 20.dp)
            Item(
                modifier = Modifier.controlSource(settingsRow, colors.card),
                onClick = { settingsRow.withMotion(onOpenSettings) },
                trailing = { NextChevron() },
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                )
            }
        }

        // Clear the floating navigation capsule, including at large font scales.
        Spacer(Modifier.height(padding.calculateBottomPadding() + 24.dp))
            }
        }
    }
}

private val AccountCoverCardShape = RoundedCornerShape(20.dp)

@Composable
private fun AccountCoverCard(
    coverUrl: String,
    profile: UserProfile?,
    fallbackName: String,
    fallbackAvatarUrl: String,
    handle: String,
    uid: String,
    accountCount: Int,
    stats: List<StatValue>,
    dark: Boolean,
    colors: CouiPageColors,
    onClick: () -> Unit,
    onOpenImagePreview: (imageUrl: String, tag: String) -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pillSource = remember { MutableInteractionSource() }
    val avatarUrl = profile?.avatarUrl?.takeIf { it.isNotBlank() } ?: fallbackAvatarUrl
    val displayName = profile?.name?.takeIf { it.isNotBlank() }
        ?: fallbackName.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.search_loading)
    val trailingHint = if (accountCount > 1) {
        stringResource(R.string.account_switch_count, accountCount)
    } else {
        stringResource(R.string.account_manage_short)
    }
    val pillBg = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.055f)
    val account = rememberControlAnchor(uid, 20.dp)
    val manage = { account.withMotion(onClick) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(AccountCoverCardShape)
            .background(colors.card, AccountCoverCardShape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .couiButtonFeedback(dark, source, enabled = true, list = true)
                .clickable(
                    interactionSource = source,
                    indication = null,
                    role = Role.Button,
                    onClick = manage,
                )
                .controlSource(account, colors.card, afterChildren = true),
        ) {
            Box(Modifier.fillMaxWidth()) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 36.dp),
                ) {
                    // Compact banner ratio (~2.35:1, capped at 168.dp); outer card clips top
                    // corners while bottom edge stays flat (0.dp) so card background flows cleanly.
                    val coverHeight = (maxWidth / 2.35f).coerceIn(124.dp, 168.dp)
                    // The card already clips the upper corners; the lower corners stay square.
                    val coverAnchor = rememberArtworkAnchor(uid to coverUrl, 0.dp, coverUrl.isNotBlank())
                    coverAnchor?.top = 0
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(coverHeight)
                            .clickable(role = Role.Image) {
                                coverAnchor.withMotion { onOpenImagePreview(coverUrl, "user_cover_$uid") }
                            },
                    ) {
                        RetryableImage(
                            url = coverUrl,
                            contentDescription = displayName,
                            contentScale = ContentScale.Crop,
                            onReadyChanged = coverAnchor?.let { a -> { a.ready = it } },
                            modifier = Modifier.fillMaxSize().artworkSource(coverAnchor),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, colors.card.copy(alpha = 0.22f)),
                                    ),
                                ),
                        )
                    }
                }

                val avatarAnchor = rememberArtworkAnchor(uid to avatarUrl, 32.5.dp, avatarUrl.isNotBlank())
                AuthorAvatar(
                    anchor = avatarAnchor,
                    avatarUrl = avatarUrl,
                    size = 72.dp,
                    ringWidth = 3.5.dp,
                    ringColor = colors.card,
                    placeholderColor = colors.background,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp)
                        .then(
                            if (avatarUrl.isNotBlank()) {
                                Modifier
                                    .clip(CircleShape)
                                    .clickable(role = Role.Image) {
                                        avatarAnchor.withMotion { onOpenImagePreview(avatarUrl, "user_avatar_$uid") }
                                    }
                            } else {
                                Modifier
                            },
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = displayName,
                        style = TextStyle(
                            color = colors.title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 26.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (handle.isNotBlank()) {
                            Text(
                                text = "@$handle",
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Text(
                                text = " · ",
                                kind = CouiTextKind.ItemSummary,
                                color = colors.summary,
                            )
                        }
                        UidCopyChip(
                            uid = uid,
                            summaryColor = colors.summary,
                            onCopy = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copyPlainText(context, "uid", uid, resources.getString(R.string.author_uid_copied))
                            },
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Row(
                    modifier = Modifier
                        .clip(CouiCapsuleShape)
                        .background(pillBg, CouiCapsuleShape)
                        .couiButtonFeedback(dark, pillSource, enabled = true)
                        .clickable(
                            interactionSource = pillSource,
                            indication = null,
                            role = Role.Button,
                            onClick = manage,
                        )
                        .captureBeforePress(account, afterChildren = true)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = trailingHint,
                        kind = CouiTextKind.ItemValue,
                        color = colors.title.copy(alpha = 0.84f),
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(2.dp))
                    NextChevron()
                }
            }
        }
        AccountStatsRow(stats = stats, colors = colors)
    }
}

@Composable
private fun AccountStatsRow(
    stats: List<StatValue>,
    colors: CouiPageColors,
) {
    if (stats.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stats.forEach { stat ->
            val tile = rememberControlAnchor(stat.label, 14.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .controlSource(tile, colors.card)
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (stat.onClick != null) Modifier.clickable(role = Role.Button) {
                            tile.withMotion(stat.onClick)
                        } else Modifier,
                    )
                    .padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = stat.value,
                    style = TextStyle(
                        color = colors.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stat.label,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AccountHeader(
    profile: UserProfile?,
    fallbackName: String,
    fallbackAvatarUrl: String,
    handle: String,
    uid: String,
    accountCount: Int,
    dark: Boolean,
    colors: CouiPageColors,
    onClick: () -> Unit,
    onOpenImagePreview: (imageUrl: String, tag: String) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val avatarUrl = profile?.avatarUrl?.takeIf { it.isNotBlank() } ?: fallbackAvatarUrl
    val displayName = profile?.name?.takeIf { it.isNotBlank() }
        ?: fallbackName.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.search_loading)
    val subtitle = if (handle.isNotBlank()) "UID $uid · @$handle" else "UID $uid"
    val trailingHint = if (accountCount > 1) {
        stringResource(R.string.account_switch_count, accountCount)
    } else {
        stringResource(R.string.account_manage_short)
    }
    val account = rememberControlAnchor(uid, 20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .couiButtonFeedback(dark, source, enabled = true, list = true)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = { account.withMotion(onClick) },
            )
            .controlSource(account, colors.card, afterChildren = true)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (avatarUrl.isNotBlank()) {
            val avatarAnchor = rememberArtworkAnchor(uid to avatarUrl, 32.dp)
            RetryableImage(
                onReadyChanged = avatarAnchor?.let { a -> { a.ready = it } },
                url = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .artworkSource(avatarAnchor)
                    .background(colors.background)
                    .clickable(role = Role.Image) {
                        avatarAnchor.withMotion { onOpenImagePreview(avatarUrl, "user_avatar_$uid") }
                    },
            )
        } else {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = displayName.take(1).ifEmpty { "?" },
                    style = TextStyle(color = colors.accent, fontSize = 22.sp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = displayName,
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = trailingHint,
            kind = CouiTextKind.ItemValue,
            color = colors.summary,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        NextChevron()
    }
}
