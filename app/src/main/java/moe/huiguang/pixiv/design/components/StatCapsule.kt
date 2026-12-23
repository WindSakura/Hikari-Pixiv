/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import android.graphics.BlendMode
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiNavigationFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text

/** One value/label pair shown inside a [StatCapsule]. */
data class StatValue(
    val value: String,
    val label: String,
    val onClick: (() -> Unit)? = null,
)

/**
 * Data capsule rendered as a real COUI floating surface.
 *
 * Unlike a flat fill, this adds the 凝光 set — white frosted material, caustic
 * glow, contour edge and a soft projection — with a divider-free row. The
 * material samples an opaque sibling backdrop (the page colour), so it stays
 * level and avoids a render-graph cycle with the scrolling content.
 */
@Composable
fun StatCapsule(
    stats: List<StatValue>,
    backdrop: CouiBackdrop,
    dark: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 58.dp,
) {
    if (stats.isEmpty()) return
    val colors = CouiPageDefaults.themeColors()
    val hasAction = stats.any { it.onClick != null }
    GlowSurface(
        backdrop = backdrop,
        dark = dark,
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        shape = CouiCapsuleShape,
        cornerWeight = 1f,
        preset = SpotlightPreset.OpaqueSmall2,
        spotlightBlendMode = if (!dark && hasAction) BlendMode.EXCLUSION else null,
        spotlightIntensity = if (!dark && hasAction) 0.08f else null,
        interactive = hasAction,
        cancelSpotlightOnScroll = true,
        foregroundComposition = true,
        whiteMaterial = true,
        staticSurface = true,
    ) {
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            stats.forEach { stat ->
                val action = stat.onClick
                val interaction = if (action != null) {
                    val source = remember { MutableInteractionSource() }
                    Modifier
                        .couiNavigationFeedback(dark, source)
                        .clickable(
                            source,
                            indication = null,
                            role = Role.Button,
                            onClick = touchAction(action = action),
                        )
                } else {
                    Modifier
                }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CouiCapsuleShape)
                        .then(interaction)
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
                    )
                }
            }
        }
    }
}
