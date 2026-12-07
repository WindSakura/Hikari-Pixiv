package moe.huiguang.pixiv.design.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.R

/**
 * 32dp capsule chip with the full 凝光 effect set.
 *
 * Restores `GlowSurface` (coloured FAB material, caustic shadow, contour edge,
 * touch-follow spotlight and press rebound, plus `whiteMaterial` when unselected
 * over flat surfaces) and caches static chrome via [staticSurface] when seated
 * on flat backgrounds.
 */
@Composable
fun GlowChip(
    text: String,
    onClick: () -> Unit,
    backdrop: CouiBackdrop,
    dark: Boolean,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    whiteMaterial: Boolean = false,
    blurRadius: Float = 0f,
    chipTabShadow: Boolean = false,
    staticSurface: Boolean = true,
    colored: Color? = null,
    textColor: Color? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = CouiPageDefaults.themeColors()
    val haptics = LocalHapticFeedback.current
    val resolvedColored = colored ?: if (selected) CouiTheme.colorSchemeFor(dark).controlAccent else null
    val resolvedTextColor = textColor ?: if (resolvedColored != null) Color.White else colors.title
    val resolvedContourColor = if (!dark && resolvedColored != null && textColor != null && textColor != Color.White) textColor else null
    GlowSurface(
        backdrop = backdrop,
        dark = dark,
        modifier = modifier.height(32.dp),
        shape = CouiCapsuleShape,
        cornerWeight = 1f,
        preset = SpotlightPreset.ChipTab,
        blurRadius = blurRadius,
        whiteMaterial = whiteMaterial && resolvedColored == null && !selected,
        colored = resolvedColored,
        contourColor = resolvedContourColor,
        chipTabShadow = chipTabShadow && resolvedColored == null && !selected,
        cancelSpotlightOnScroll = true,
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        // combinedClickable inside GlowSurface already performs platform LongPress haptics once.
        onLongClick = onLongClick,
        foregroundComposition = true,
        staticSurface = staticSurface,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = resolvedTextColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
}

/**
 * Shared follow button matching AuthorScreen's visual contract:
 * blue CTA when unfollowed, luminous white capsule when publicly followed,
 * and purple capsule ("悄悄关注") when privately followed.
 */
@Composable
fun FollowChip(
    isFollowed: Boolean,
    onClick: () -> Unit,
    backdrop: CouiBackdrop,
    dark: Boolean,
    modifier: Modifier = Modifier,
    isPrivate: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val label = stringResource(
        when {
            !isFollowed -> R.string.author_following
            isPrivate -> R.string.author_followed_private
            else -> R.string.author_followed
        },
    )
    val privateColor = if (isFollowed && isPrivate) {
        if (dark) Color(0xFF9E66FF) else Color(0xFF8E44EC)
    } else {
        null
    }
    if (!isFollowed || privateColor != null || !dark) {
        GlowChip(
            text = label,
            selected = !isFollowed,
            whiteMaterial = isFollowed && privateColor == null,
            colored = privateColor,
            onClick = onClick,
            onLongClick = onLongClick,
            backdrop = backdrop,
            dark = dark,
            modifier = modifier,
        )
    } else {
        val haptics = LocalHapticFeedback.current
        GlowSurface(
            backdrop = backdrop,
            dark = true,
            modifier = modifier.height(32.dp),
            shape = CouiCapsuleShape,
            cornerWeight = 1f,
            preset = SpotlightPreset.ChipTab,
            colored = Color(0xEAEFF3F6),
            cancelSpotlightOnScroll = true,
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
            // combinedClickable inside GlowSurface already performs platform LongPress haptics once.
            onLongClick = onLongClick,
            foregroundComposition = true,
            staticSurface = true,
        ) {
            BasicText(
                text = label,
                style = TextStyle(
                    color = Color(0xFF14171A),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
    }
}
