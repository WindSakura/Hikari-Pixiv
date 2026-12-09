package moe.huiguang.pixiv.design.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiColor
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.store.ContentBadgeKind
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.design.shape.CachedCouiShape

private val CardInnerShape = CachedCouiShape(14.dp, 3f)
private val BadgeShape = CachedCouiShape(8.dp, 3f)
private val LikeChipShape = CachedCouiShape(10.dp, 3f)
private val BadgeTextStyle = TextStyle(color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)

@Composable
internal fun CardLikeButton(
    liked: Boolean,
    count: Int,
    dark: Boolean,
    colors: CouiPageColors,
    summaryStyle: TextStyle,
    onClick: (() -> Unit)?,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val favoriteColor = if (dark) CouiColor.Night.RED else CouiColor.Day.RED
    val tint = if (liked) favoriteColor else colors.summary
    val chipBg = if (liked) favoriteColor.copy(alpha = if (dark) 0.16f else 0.10f) else Color.Transparent
    val likeLabel = stringResource(if (liked) R.string.detail_favorited_short else R.string.detail_favorite)

    Row(
        modifier = Modifier
            .clip(LikeChipShape)
            .background(chipBg, LikeChipShape)
            .then(
                if (onClick != null) {
                    Modifier
                        .couiButtonFeedback(dark, interaction, enabled = true)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onClick()
                            },
                        )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            imageVector = if (liked) CouiIcons.Filled.Favorite else CouiIcons.Outlined.Favorite,
            contentDescription = likeLabel,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(14.dp),
        )
        if (count >= 0) {
            Spacer(Modifier.width(3.dp))
            BasicText(
                text = formatCharCount(count),
                style = summaryStyle.copy(
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = if (liked) FontWeight.Medium else FontWeight.Normal,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Full-width horizontal list card counterpart to [ArtworkCard], used when a Home
 * category (插画 / 漫画 / 小说) is switched to List View in Settings.
 */
@Composable
fun ArtworkListCard(
    item: SearchItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showAuthor: Boolean = true,
    contentFilter: ContentFilter = ContentFilter(),
    maskBlockedTags: Boolean = false,
    listQuality: ImageQuality = ImageQuality.MEDIUM,
    colors: CouiPageColors = CouiPageDefaults.themeColors(),
    dark: Boolean = CouiTheme.isDark,
    cardIndication: IndicationNodeFactory = rememberCardPressIndication(WorkRowCardShape, dark),
    titleStyle: TextStyle = rememberCouiTextStyle(CouiTextKind.ItemTitle).copy(
        color = colors.title,
        textAlign = TextAlign.Start,
    ),
    summaryStyle: TextStyle = rememberCouiTextStyle(CouiTextKind.ItemSummary).copy(
        color = colors.summary,
        textAlign = TextAlign.Start,
    ),
    accentSummaryStyle: TextStyle = summaryStyle.copy(color = colors.accent),
    isLiked: Boolean = item.isBookmarked,
    likeCount: Int = item.bookmarkCount,
    showLikeAction: Boolean = true,
    onToggleLike: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val isNovel = item.category == SearchCategory.NOVEL
    val isManga = item.category == SearchCategory.MANGA
    val maskBlur = contentFilter.shouldBlur(item.xRestrict, item.aiType, item.tags, maskBlockedTags)
    val contentBadges = contentFilter.activeBadges(item.xRestrict, item.aiType, item.tags, maskBlockedTags)
    val imageUrl = resolveListThumbUrl(item.thumbUrl.ifBlank { item.fullUrl }, listQuality)
    val description = remember(item.title, item.userName) {
        when {
            item.title.isNotBlank() && item.userName.isNotBlank() -> "${item.title} · ${item.userName}"
            item.title.isNotBlank() -> item.title
            else -> item.userName
        }
    }
    val thumbModifier = if (isNovel) {
        Modifier.width(72.dp).height(100.dp)
    } else {
        Modifier.size(84.dp)
    }
    val metaSuffix = when {
        isNovel && item.textCount > 0 -> stringResource(R.string.card_novel_words, formatCharCount(item.textCount))
        isNovel -> stringResource(R.string.filter_novel)
        isManga && item.pageCount > 1 -> "${stringResource(R.string.filter_manga)} · P·${item.pageCount}"
        isManga -> stringResource(R.string.filter_manga)
        item.pageCount > 1 -> "${stringResource(R.string.filter_illust)} · P·${item.pageCount}"
        else -> stringResource(R.string.filter_illust)
    }
    val metaLine = remember(showAuthor, item.userName, metaSuffix) {
        if (showAuthor && item.userName.isNotBlank()) "${item.userName} · $metaSuffix" else metaSuffix
    }
    val tagLine = remember(item.tags) {
        item.tags.take(3).joinToString(" ") { "#$it" }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card, WorkRowCardShape)
            .clickable(
                interactionSource = interaction,
                indication = cardIndication,
                role = Role.Button,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(10.dp),
        verticalAlignment = if (isNovel) Alignment.Top else Alignment.CenterVertically,
    ) {
        Box(
            modifier = thumbModifier
                .clip(CardInnerShape)
                .background(colors.background),
        ) {
            RetryableImage(
                url = imageUrl,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                placeholderColor = colors.background.copy(alpha = 0.5f),
                allowRgb565 = listQuality != ImageQuality.ORIGINAL,
                maxDecodeSizePx = if (maskBlur) 64 else listMaxDecodeSizePx(listQuality),
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maskBlur) Modifier.blur(6.dp) else Modifier),
            )
            if (maskBlur) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0x55000000)),
                    contentAlignment = Alignment.Center,
                ) {
                    val badgesToShow = contentBadges.ifEmpty { listOf(ContentBadgeKind.R18) }.take(1)
                    ContentBadgeRow(badges = badgesToShow, dark = dark, compact = true)
                }
            } else if (contentBadges.isNotEmpty()) {
                ContentBadgeRow(
                    badges = contentBadges,
                    dark = dark,
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                )
            }
            if (!isNovel && item.pageCount > 1) {
                CornerBadge(
                    text = "P·${item.pageCount}",
                    compact = true,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            BasicText(
                text = item.title.ifBlank { stringResource(R.string.untitled_work) },
                style = titleStyle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (isNovel && !item.seriesTitle.isNullOrBlank()) {
                BasicText(
                    text = item.seriesTitle.orEmpty(),
                    style = accentSummaryStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isNovel && item.description.isNotBlank()) {
                BasicText(
                    text = item.description,
                    style = summaryStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val showFooterLike = showLikeAction && (onToggleLike != null || likeCount >= 0)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = metaLine,
                    style = summaryStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = if (showFooterLike) 6.dp else 0.dp),
                )
                if (showFooterLike) {
                    CardLikeButton(
                        liked = isLiked,
                        count = likeCount,
                        dark = dark,
                        colors = colors,
                        summaryStyle = summaryStyle,
                        onClick = onToggleLike,
                    )
                }
            }
            if (!isNovel && tagLine.isNotEmpty()) {
                BasicText(
                    text = tagLine,
                    style = summaryStyle.copy(color = colors.summary.copy(alpha = 0.8f)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun formatCharCount(count: Int): String {
    val useMyriad = booleanResource(R.bool.use_myriad_unit)
    return when {
        useMyriad && count >= 10_000 -> stringResource(R.string.count_unit_myriad, count / 10_000f)
        count >= 1_000 -> stringResource(R.string.count_unit_thousand, count / 1_000f)
        else -> count.toString()
    }
}

@Composable
private fun CornerBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = Color(0xB8000000),
    borderColor: Color? = Color(0x2EFFFFFF),
    compact: Boolean = false,
) {
    Box(
        modifier
            .background(background, BadgeShape)
            .then(if (borderColor != null) Modifier.border(0.5.dp, borderColor, BadgeShape) else Modifier)
            .padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 1.dp else 2.dp,
            ),
    ) {
        BasicText(
            text = text,
            style = if (compact) BadgeTextStyle.copy(fontSize = 8.sp) else BadgeTextStyle,
        )
    }
}
