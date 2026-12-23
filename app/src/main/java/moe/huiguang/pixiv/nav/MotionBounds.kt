/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.nav

import androidx.compose.ui.unit.IntRect

internal fun motionBounds(
    whole: IntRect, visible: IntRect, safe: IntRect, bars: List<Pair<Boolean, IntRect>>,
    crop: Boolean, minHeight: Int, maxPixels: Int,
): IntRect? {
    var area = whole.intersect(visible).intersect(safe)
    for ((top, bar) in bars) {
        if (!area.overlaps(bar)) continue
        area = if (top) area.copy(top = bar.bottom) else area.copy(bottom = bar.top)
    }
    if (area.isEmpty) return null
    if (!crop) return whole.takeIf { it == area && it.width.toLong() * it.height <= maxPixels }
    val height = minOf(area.height, maxPixels / area.width)
    if (height < minHeight) return null
    val y = area.top + (area.height - height) / 2
    return area.copy(top = y, bottom = y + height)
}

/** Map a window crop back into the original image, without stretching or recentering. */
internal fun localImageCrop(whole: IntRect, area: IntRect): IntRect =
    IntRect(area.left - whole.left, area.top - whole.top, area.right - whole.left, area.bottom - whole.top)
