/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.settings

import android.animation.ValueAnimator
import android.graphics.Rect
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.huiguang.pixiv.HikariActivity
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.data.store.ThemeMode
import kotlin.math.hypot
import kotlin.math.max

// site/motion.css: daylight. Reveal the live page by erasing stacked previous frames.
private val Daylight = CubicBezierEasing(0.32f, 0.08f, 0.17f, 1f)
private const val MAX_ACTIVE_WAVES = 6
private const val WAVE_DURATION_MS = 740
private const val MAX_CAPTURE_PIXELS = 8_000_000L

private class ThemeTap(
    val mode: ThemeMode,
    val button: Offset,
    val prevDark: Boolean,
    val targetDark: Boolean,
)

private class CleanCaptureRequest(val layer: GraphicsLayer) {
    val done = CompletableDeferred<Unit>()
}

private class ActiveWave(
    val oldBrush: ShaderBrush,
    val oldDark: Boolean,
    val targetDark: Boolean,
    val origin: Offset,
    val rect: Rect,
    val edge: Float,
    val travel: Float,
    val statusDistance: Float,
    val navigationDistance: Float,
    val progress: Animatable<Float, AnimationVector1D> = Animatable(0f),
) {
    var job: Job? = null
    var finished = false

    fun radiusAt(t: Float): Float = travel * Daylight.transform(t) - edge

    fun radialMask(): Brush {
        val t = progress.value
        val radius = radiusAt(t)
        val outer = (radius + edge).coerceAtLeast(1f)
        val inner = (radius - edge).coerceAtLeast(0f)
        val opacity = Daylight.transform((t / 0.23f).coerceAtMost(1f))
        return Brush.radialGradient(
            inner / outer to Color.White.copy(alpha = opacity),
            1f to Color.Transparent,
            center = origin,
            radius = outer,
        )
    }
}

private class ThemeWaveState(
    private val activity: HikariActivity?,
    initialDark: Boolean,
) {
    var bounds = Rect()
    var renderedDark = initialDark
    var logicalDark = initialDark
    var latestPendingMode: ThemeMode? = null
    var captureRequest by mutableStateOf<CleanCaptureRequest?>(null)
    val waves = mutableStateListOf<ActiveWave>()
    val cachedBrushes = HashMap<Boolean, Pair<Rect, ShaderBrush>>(2)
    val taps = Channel<ThemeTap>(capacity = 8)
    var inFlightTaps = 0

    fun updateSystemBars() {
        if (waves.isEmpty()) {
            activity?.themeWaveStatusDark = null
            activity?.themeWaveNavigationDark = null
            return
        }
        var statusDark = waves.first().oldDark
        var navDark = waves.first().oldDark
        for (w in waves) {
            val r = w.radiusAt(w.progress.value)
            if (r >= w.statusDistance) statusDark = w.targetDark
            if (r >= w.navigationDistance) navDark = w.targetDark
        }
        val newestTarget = waves.last().targetDark
        activity?.themeWaveStatusDark = statusDark.takeIf { it != newestTarget }
        activity?.themeWaveNavigationDark = navDark.takeIf { it != newestTarget }
    }

    fun pruneFinishedFromFront() {
        while (waves.isNotEmpty() && waves.first().finished) {
            waves.removeAt(0)
        }
        updateSystemBars()
    }

    fun clearWaves() {
        waves.forEach { it.job?.cancel() }
        waves.clear()
        activity?.themeWaveStatusDark = null
        activity?.themeWaveNavigationDark = null
    }

    fun handleResize(next: Rect) {
        if (!bounds.isEmpty && bounds != next) {
            clearWaves()
            cachedBrushes.clear()
        }
        bounds = next
    }
}

@Composable
internal fun ThemeWaveHost(
    settings: SettingsStore,
    content: @Composable ((ThemeMode, Offset) -> Unit) -> Unit,
) {
    val activity = LocalActivity.current as? HikariActivity
    val density = LocalDensity.current
    val graphicsContext = LocalGraphicsContext.current
    val systemDark = isSystemInDarkTheme()
    val dark = CouiTheme.isDark
    val scope = rememberCoroutineScope()
    val state = remember(activity) { ThemeWaveState(activity, dark) }
    val layerPaint = remember { Paint() }

    SideEffect {
        state.renderedDark = dark
    }
    LaunchedEffect(dark) {
        if (state.waves.isEmpty() && state.inFlightTaps == 0) {
            state.logicalDark = dark
        }
    }

    LaunchedEffect(state, graphicsContext, density, settings) {
        for (tap in state.taps) {
            try {
                val rect = Rect(state.bounds)
                if (rect.isEmpty) {
                    state.clearWaves()
                    settings.setThemeMode(tap.mode)
                    if (state.latestPendingMode == tap.mode) state.latestPendingMode = null
                    continue
                }
                // Wait briefly for the previous theme switch to finish drawing before capturing it cleanly.
                var waits = 0
                while (state.renderedDark != tap.prevDark && waits < 3) {
                    withFrameNanos {}
                    waits++
                }
                val captured = if (state.renderedDark == tap.prevDark) {
                    captureCleanBrush(state, graphicsContext, rect)
                } else {
                    null
                }
                val oldBrush = if (captured != null) {
                    state.cachedBrushes[tap.prevDark] = rect to captured
                    captured
                } else {
                    state.cachedBrushes[tap.prevDark]?.takeIf { it.first == rect }?.second
                }

                settings.setThemeMode(tap.mode)
                if (state.latestPendingMode == tap.mode) state.latestPendingMode = null

                if (oldBrush == null || state.bounds != rect) continue

                val origin = tap.button - Offset(rect.left.toFloat(), rect.top.toFloat())
                val width = rect.width().toFloat()
                val height = rect.height().toFloat()
                val edge = with(density) { 54.dp.toPx() }
                val reach = hypot(max(origin.x, width - origin.x), max(origin.y, height - origin.y))
                val travel = reach + with(density) { 60.dp.toPx() } + edge
                val statusDistance = hypot(origin.x - width / 2f, origin.y)
                val navigationDistance = hypot(origin.x - width / 2f, height - origin.y)

                val wave = ActiveWave(
                    oldBrush = oldBrush,
                    oldDark = tap.prevDark,
                    targetDark = tap.targetDark,
                    origin = origin,
                    rect = rect,
                    edge = edge,
                    travel = travel,
                    statusDistance = statusDistance,
                    navigationDistance = navigationDistance,
                )
                while (state.waves.size >= MAX_ACTIVE_WAVES) {
                    val oldest = state.waves.removeAt(0)
                    oldest.job?.cancel()
                }
                state.waves.add(wave)
                state.updateSystemBars()

                wave.job = scope.launch {
                    try {
                        wave.progress.animateTo(1f, tween(WAVE_DURATION_MS, easing = LinearEasing)) {
                            state.updateSystemBars()
                        }
                        wave.finished = true
                        state.pruneFinishedFromFront()
                    } finally {
                        if (!wave.finished && wave in state.waves) {
                            wave.finished = true
                            state.pruneFinishedFromFront()
                        }
                    }
                }
            } finally {
                state.inFlightTaps = (state.inFlightTaps - 1).coerceAtLeast(0)
            }
        }
    }

    DisposableEffect(state, settings) {
        onDispose {
            state.taps.close()
            state.clearWaves()
            state.cachedBrushes.clear()
            // The coroutine running captureCleanBrush releases its GraphicsLayer in finally.
            state.captureRequest = null
            // Leaving mid-capture must not discard the latest user choice.
            state.latestPendingMode?.let(settings::setThemeMode)
            state.latestPendingMode = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val pos = it.positionInWindow().round()
                state.handleResize(Rect(pos.x, pos.y, pos.x + it.size.width, pos.y + it.size.height))
            }
            .drawWithContent {
                val req = state.captureRequest
                if (req != null && !req.done.isCompleted) {
                    // Capture ONLY the live theme tree, never active wave overlays.
                    req.layer.record { this@drawWithContent.drawContent() }
                    drawLayer(req.layer)
                    req.done.complete(Unit)
                } else {
                    drawContent()
                }
                val activeWaves = state.waves
                if (activeWaves.isEmpty() || activeWaves.any { it.rect != state.bounds }) {
                    return@drawWithContent
                }
                if (activeWaves.size == 1) {
                    val only = activeWaves[0]
                    drawRect(Brush.composite(only.oldBrush, only.radialMask(), BlendMode.DstOut))
                } else {
                    // Composite oldest -> newest in one offscreen layer, then erase the newest hole to reveal live content.
                    val layerRect = androidx.compose.ui.geometry.Rect(Offset.Zero, size)
                    drawContext.canvas.saveLayer(layerRect, layerPaint)
                    try {
                        drawRect(activeWaves[0].oldBrush)
                        for (i in 0 until activeWaves.lastIndex) {
                            val nextOld = activeWaves[i + 1].oldBrush
                            val mask = activeWaves[i].radialMask()
                            drawRect(Brush.composite(nextOld, mask, BlendMode.DstIn))
                        }
                        drawRect(activeWaves.last().radialMask(), blendMode = BlendMode.DstOut)
                    } finally {
                        drawContext.canvas.restore()
                    }
                }
            },
    ) {
        content { mode, button ->
            val targetDark = mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && systemDark)
            val prevDark = state.logicalDark
            val rect = state.bounds
            if (targetDark == prevDark || !button.isSpecified || rect.isEmpty ||
                !ValueAnimator.areAnimatorsEnabled()
            ) {
                if (!ValueAnimator.areAnimatorsEnabled() || rect.isEmpty) {
                    state.clearWaves()
                }
                state.logicalDark = targetDark
                state.latestPendingMode = null
                settings.setThemeMode(mode)
            } else {
                state.logicalDark = targetDark
                state.latestPendingMode = mode
                state.inFlightTaps++
                val sent = state.taps.trySend(ThemeTap(mode, button, prevDark, targetDark))
                if (!sent.isSuccess) {
                    state.inFlightTaps = (state.inFlightTaps - 1).coerceAtLeast(0)
                    state.latestPendingMode = null
                    settings.setThemeMode(mode)
                }
            }
        }
    }
}

private suspend fun captureCleanBrush(
    state: ThemeWaveState,
    graphicsContext: GraphicsContext,
    rect: Rect,
): ShaderBrush? {
    if (rect.width().toLong() * rect.height() > MAX_CAPTURE_PIXELS) return null
    val layer = graphicsContext.createGraphicsLayer()
    val request = CleanCaptureRequest(layer)
    try {
        state.captureRequest = request
        val ready = withTimeoutOrNull(100L) { request.done.await() } != null
        if (!ready || state.bounds != rect) return null
        val image = layer.toImageBitmap()
        return ShaderBrush(ImageShader(image))
    } catch (_: IllegalArgumentException) {
        return null
    } catch (_: OutOfMemoryError) {
        return null
    } finally {
        if (state.captureRequest === request) {
            state.captureRequest = null
        }
        graphicsContext.releaseGraphicsLayer(layer)
    }
}
