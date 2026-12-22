/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max

private fun pressStops(tint: Color) = listOf(tint, tint.copy(alpha = tint.alpha * 0.64f), tint.copy(alpha = 0f))
private val LightPressStops = pressStops(Color(0x18000000))
private val DarkPressStops = pressStops(Color(0x24FFFFFF))

/**
 * Lightweight [IndicationNodeFactory] for scrolling waterfall/list cards.
 *
 * Avoids per-card `collectIsPressedAsState` / `animateFloatAsState` /
 * `ViewTreeObserver` allocations during fast flings and paints the press
 * overlay via cached `drawOutline` directly inside `DrawModifierNode` (zero
 * `Outline.Generic` CPU clip masks and zero recompositions).
 */
@Composable
fun rememberCardPressIndication(
    shape: Shape,
    dark: Boolean,
): IndicationNodeFactory = remember(shape, dark) {
    CardPressIndicationFactory(shape, dark)
}

private data class CardPressIndicationFactory(
    private val shape: Shape,
    private val dark: Boolean,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        CardPressIndicationNode(interactionSource, shape, dark)
}

private class CardPressIndicationNode(
    private val interactionSource: InteractionSource,
    private val shape: Shape,
    private val dark: Boolean,
) : androidx.compose.ui.Modifier.Node(), DrawModifierNode {

    private var pressAlpha = Animatable(0f)
    private val spread = Animatable(0f)
    private var origin = Offset.Unspecified
    private var spreadJob: Job? = null
    private val active = mutableSetOf<PressInteraction.Press>()
    private var animJob: Job? = null
    private var cachedSize: androidx.compose.ui.geometry.Size = androidx.compose.ui.geometry.Size.Unspecified
    private var cachedDirection: LayoutDirection? = null
    private var cachedOutline: Outline? = null

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> if (active.add(interaction) && active.size == 1) {
                        origin = interaction.pressPosition
                        // The light keeps spreading during a quick release, but not on scroll.
                        spreadJob?.cancel()
                        spreadJob = coroutineScope.launch {
                            spread.snapTo(0f)
                            spread.animateTo(1f, tween(330, easing = LinearEasing))
                        }
                        animate {
                            animateTo(1f, tween(115, easing = LinearOutSlowInEasing))
                            // Settle once; a held finger must not keep the list drawing.
                            animateTo(0.85f, tween(315, easing = FastOutSlowInEasing))
                        }
                    }
                    is PressInteraction.Release -> if (active.remove(interaction.press) && active.isEmpty()) {
                        animate {
                            // Scroll containers can deliver Press and Release in the same frame.
                            if (value < 0.55f) animateTo(0.55f, tween(45, easing = LinearOutSlowInEasing))
                            animateTo(0f, tween(265, easing = LinearOutSlowInEasing))
                        }
                    }
                    is PressInteraction.Cancel -> if (active.remove(interaction.press) && active.isEmpty()) {
                        spreadJob?.cancel()
                        animate { animateTo(0f, tween(100, easing = LinearOutSlowInEasing)) }
                    }
                }
            }
        }
    }

    private fun animate(block: suspend Animatable<Float, AnimationVector1D>.() -> Unit) {
        animJob?.cancel()
        animJob = coroutineScope.launch { pressAlpha.block() }
    }

    override fun onDetach() {
        active.clear()
        spreadJob?.cancel()
        spreadJob = null
        origin = Offset.Unspecified
        animJob?.cancel()
        animJob = null
        if (pressAlpha.value != 0f || pressAlpha.isRunning) pressAlpha = Animatable(0f)
        cachedOutline = null
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        val a = pressAlpha.value
        if (a > 0.001f && !size.isEmpty()) {
            // Expanded hit targets can report a point outside the visible bounds.
            val point = if (origin.isSpecified && origin.x.isFinite() && origin.y.isFinite()) {
                Offset(origin.x.coerceIn(0f, size.width), origin.y.coerceIn(0f, size.height))
            } else center
            val outline = if (cachedSize == size && cachedDirection == layoutDirection && cachedOutline != null) {
                cachedOutline!!
            } else {
                shape.createOutline(size, layoutDirection, this).also {
                    cachedSize = size
                    cachedDirection = layoutDirection
                    cachedOutline = it
                }
            }
            val reach = hypot(max(point.x, size.width - point.x), max(point.y, size.height - point.y))
            val start = minOf(18.dp.toPx(), reach * 0.32f)
            val radius = start + (reach * 1.45f - start) * spread.value
            val light = Brush.radialGradient(if (dark) DarkPressStops else LightPressStops, point, radius)
            drawOutline(outline, light, alpha = a)
        }
    }
}
