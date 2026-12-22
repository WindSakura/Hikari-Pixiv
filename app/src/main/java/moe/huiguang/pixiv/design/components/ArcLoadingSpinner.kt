/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults

private val ArcSpinnerEasing = CubicBezierEasing(0.35f, 0f, 0.25f, 1f)

/**
 * Computes (startAngle, sweepAngle) over a normalized [0f, 1f] cycle so that both
 * angle (modulo 360) and arc length wrap smoothly with zero end-of-cycle jump.
 */
fun computeArcSpinnerAngles(phase: Float): Pair<Float, Float> {
    val p = phase.coerceIn(0f, 1f)
    val minSweep = 48f
    val sweepDelta = 216f
    val headAdvance: Float
    val tailAdvance: Float
    if (p < 0.5f) {
        headAdvance = ArcSpinnerEasing.transform(p * 2f) * sweepDelta
        tailAdvance = 0f
    } else {
        headAdvance = sweepDelta
        tailAdvance = ArcSpinnerEasing.transform((p - 0.5f) * 2f) * sweepDelta
    }
    // 720 - sweepDelta ensures total start-angle travel across one full cycle is exact 720 deg.
    val baseRotation = p * (720f - sweepDelta)
    val startAngle = -90f + baseRotation + tailAdvance
    val sweepAngle = minSweep + (headAdvance - tailAdvance)
    return startAngle to sweepAngle
}

/**
 * Bare rotating circular arc progress indicator reusing the image viewer spinner animation.
 */
@Composable
fun ArcLoadingSpinner(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
    strokeWidth: Dp = 2.2.dp,
) {
    val transition = rememberInfiniteTransition(label = "arcSpinner")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 1332, easing = LinearEasing)),
        label = "arcSpinnerPhase",
    )
    Canvas(modifier.size(size)) {
        val (startAngle, sweepAngle) = computeArcSpinnerAngles(phase)
        val strokePx = strokeWidth.toPx()
        val inset = strokePx / 2f
        drawArc(
            color = color,
            startAngle = startAngle,
            sweepAngle = sweepAngle,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(this.size.width - strokePx, this.size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
        )
    }
}

/**
 * Floating COUI-glow circular progress indicator matching the large-image viewer spinner.
 */
@Composable
fun FloatingArcLoadingSpinner(
    backdrop: CouiBackdrop,
    dark: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    containerSize: Dp = 44.dp,
    spinnerSize: Dp = 26.dp,
    strokeWidth: Dp = 2.2.dp,
) {
    val strokeColor = if (dark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f)
    GlowSurface(
        backdrop = backdrop,
        dark = dark,
        modifier = modifier
            .size(containerSize)
            .semantics {
                if (!contentDescription.isNullOrBlank()) {
                    this.contentDescription = contentDescription
                }
                progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
        shape = CouiTopAppBarButtonDefaults.circleShape,
        cornerWeight = 2f,
        preset = SpotlightPreset.OpaqueSmall2,
        blurRadius = 20f,
        whiteMaterial = !dark,
        toolbarMaterial = dark,
        interactive = false,
        foregroundComposition = true,
    ) {
        ArcLoadingSpinner(
            color = strokeColor,
            size = spinnerSize,
            strokeWidth = strokeWidth,
        )
    }
}
