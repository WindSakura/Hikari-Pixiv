/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.common

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs

/**
 * 连续帧驱动的瀑布流平滑回顶。
 *
 * 替代 `scrollToItem(10) + animateScrollToItem(0)` 的组合，避免先瞬移截断再由
 * Compose 内置估算高度二次减速补正造成的两段停顿。
 */
suspend fun smoothScrollStaggeredGridToTop(
    gridState: LazyStaggeredGridState,
    densityPx: Float,
    columns: Int,
    firstGridItemIndex: Int = 0,
    headerItemKey: String? = null,
    knownHeaderHeightPx: Float = 0f,
    jumpAboveIndex: Int = 45,
    jumpToIndex: Int = 32,
    extraOffsetPx: (() -> Float)? = null,
    consumeExtraOffsetPx: ((Float) -> Unit)? = null,
    customRemainingPx: (() -> Float?)? = null,
) {
    if (gridState.firstVisibleItemIndex > jumpAboveIndex) {
        gridState.scrollToItem(jumpToIndex)
    }
    val initialExtra = extraOffsetPx?.invoke()?.coerceAtLeast(0f) ?: 0f
    if (!gridState.canScrollBackward && initialExtra <= 0.5f) return

    val safeCols = columns.coerceAtLeast(1)
    val minSpeedPx = 950f * densityPx
    val maxSpeedPx = 14500f * densityPx
    val defaultCardHeightPx = 220f * densityPx

    fun estimateGridRemainingPx(): Float {
        if (!gridState.canScrollBackward) return 0f
        if (gridState.firstVisibleItemIndex == 0) {
            return gridState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
        }
        customRemainingPx?.invoke()?.let { return it.coerceAtLeast(0f) }

        val info = gridState.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return defaultCardHeightPx

        if (headerItemKey != null) {
            val headerItem = visible.firstOrNull { it.key == headerItemKey }
            if (headerItem != null) {
                return (-(headerItem.offset.y - info.viewportStartOffset)).toFloat().coerceAtLeast(0f)
            }
        }

        val gridItems = if (firstGridItemIndex > 0) {
            visible.filter { it.index >= firstGridItemIndex }
        } else {
            visible
        }
        val avgCardH = if (gridItems.isNotEmpty()) {
            gridItems.sumOf { it.size.height }.toFloat() / gridItems.size
        } else {
            defaultCardHeightPx
        }
        val topItem = (gridItems.ifEmpty { visible }).minByOrNull { it.offset.y } ?: return 0f
        val rowsAbove = (topItem.index - firstGridItemIndex).coerceAtLeast(0) / safeCols
        val partialAbove = (-(topItem.offset.y - info.viewportStartOffset)).toFloat().coerceAtLeast(0f)
        val headerAbovePx = if (firstGridItemIndex > 0 && topItem.index >= firstGridItemIndex) {
            knownHeaderHeightPx.coerceAtLeast(0f)
        } else {
            0f
        }
        return headerAbovePx + rowsAbove * avgCardH + partialAbove
    }

    gridState.scroll {
        var velocityPx = 0f
        var startNanos = 0L
        var lastNanos = 0L
        while (gridState.canScrollBackward || (extraOffsetPx?.invoke() ?: 0f) > 0.5f) {
            val shouldStop = withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    lastNanos = frameNanos
                    return@withFrameNanos false
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos
                val extra = extraOffsetPx?.invoke()?.coerceAtLeast(0f) ?: 0f
                val atIndexZero = gridState.firstVisibleItemIndex == 0
                val rawRemaining = estimateGridRemainingPx() + extra
                val canGridScroll = gridState.canScrollBackward
                if (!canGridScroll && extra <= 0.5f) {
                    true
                } else if (atIndexZero && rawRemaining <= 0.5f) {
                    true
                } else {
                    val remaining = if (!atIndexZero && canGridScroll) {
                        maxOf(rawRemaining, minSpeedPx * 0.16f)
                    } else {
                        rawRemaining
                    }
                    val ramp = ((frameNanos - startNanos) / 90_000_000f).coerceIn(0.2f, 1f)
                    val desiredSpeed = (remaining / 0.16f).coerceIn(minSpeedPx, maxSpeedPx) * ramp
                    val blend = (dt * 20f).coerceAtMost(1f)
                    velocityPx += (desiredSpeed - velocityPx) * blend
                    val rawStep = velocityPx * dt
                    val step = if (atIndexZero && extra <= 0.5f) {
                        rawStep.coerceAtMost(rawRemaining)
                    } else {
                        rawStep
                    }
                    val gridConsumed = if (canGridScroll) {
                        abs(scrollBy(-step))
                    } else {
                        0f
                    }
                    val leftover = (step - gridConsumed).coerceAtLeast(0f)
                    if (leftover > 0f && consumeExtraOffsetPx != null) {
                        consumeExtraOffsetPx(leftover)
                    }
                    val stillExtra = extraOffsetPx?.invoke()?.coerceAtLeast(0f) ?: 0f
                    gridConsumed < 0.1f && !gridState.canScrollBackward && stillExtra <= 0.5f
                }
            }
            if (shouldStop) break
        }
    }
    if (gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset > 0) {
        gridState.scrollToItem(0)
    }
    consumeExtraOffsetPx?.invoke(Float.POSITIVE_INFINITY)
}

/**
 * 连续帧驱动的纵向列表平滑回顶。
 */
suspend fun smoothScrollListToTop(
    listState: LazyListState,
    densityPx: Float,
    jumpAboveIndex: Int = 45,
    jumpToIndex: Int = 32,
) {
    if (listState.firstVisibleItemIndex > jumpAboveIndex) {
        listState.scrollToItem(jumpToIndex)
    }
    if (!listState.canScrollBackward) return

    val minSpeedPx = 950f * densityPx
    val maxSpeedPx = 14500f * densityPx
    val defaultRowHeightPx = 84f * densityPx

    fun estimateRemainingPx(): Float {
        if (!listState.canScrollBackward) return 0f
        if (listState.firstVisibleItemIndex == 0) {
            return listState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
        }
        val info = listState.layoutInfo
        val visible = info.visibleItemsInfo
        if (visible.isEmpty()) return defaultRowHeightPx
        val avgHeight = (visible.sumOf { it.size }.toFloat() / visible.size).coerceAtLeast(1f)
        val first = visible.first()
        val partialAbove = (-(first.offset - info.viewportStartOffset)).toFloat().coerceAtLeast(0f)
        return first.index * avgHeight + partialAbove
    }

    listState.scroll {
        var velocityPx = 0f
        var startNanos = 0L
        var lastNanos = 0L
        while (listState.canScrollBackward) {
            val shouldStop = withFrameNanos { frameNanos ->
                if (startNanos == 0L) {
                    startNanos = frameNanos
                    lastNanos = frameNanos
                    return@withFrameNanos false
                }
                val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = frameNanos
                val atIndexZero = listState.firstVisibleItemIndex == 0
                val rawRemaining = estimateRemainingPx()
                val canScroll = listState.canScrollBackward
                if (!canScroll) {
                    true
                } else if (atIndexZero && rawRemaining <= 0.5f) {
                    true
                } else {
                    val remaining = if (!atIndexZero) {
                        maxOf(rawRemaining, minSpeedPx * 0.16f)
                    } else {
                        rawRemaining
                    }
                    val ramp = ((frameNanos - startNanos) / 90_000_000f).coerceIn(0.2f, 1f)
                    val desiredSpeed = (remaining / 0.16f).coerceIn(minSpeedPx, maxSpeedPx) * ramp
                    val blend = (dt * 20f).coerceAtMost(1f)
                    velocityPx += (desiredSpeed - velocityPx) * blend
                    val rawStep = velocityPx * dt
                    val step = if (atIndexZero) rawStep.coerceAtMost(rawRemaining) else rawStep
                    val consumed = scrollBy(-step)
                    abs(consumed) < 0.1f && !listState.canScrollBackward
                }
            }
            if (shouldStop) break
        }
    }
    if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset > 0) {
        listState.scrollToItem(0)
    }
}
