/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import com.itos.coui.layout.CouiPageDefaults
import moe.huiguang.pixiv.HikariActivity
import moe.huiguang.pixiv.nav.ArtworkWindowTransition

internal class ArtworkAnchor(val host: HikariActivity, val motion: ArtworkWindowTransition, val radiusPx: Float) {
    var ready = false
    var layout: LayoutCoordinates? = null
    var color = 0
    var allowCrop = false
    var cardCapture: CardCapture? = null
    var coverContainer: ArtworkAnchor? = null
    var showCoverPage: ((Int) -> Boolean)? = null
    var coverImage: ((Int) -> CoverImage?)? = null
}

internal data class CoverImage(val url: String, val background: Int, val decodeSize: Int, val rgb565: Boolean)

internal enum class BarRole { Fixed, Surface, Capsule }

internal class MotionBar(
    val top: Boolean, val layout: LayoutCoordinates, val role: BarRole, val visible: () -> Boolean,
)

@Composable
internal fun Modifier.motionBar(
    top: Boolean, role: BarRole, visible: () -> Boolean = { true },
): Modifier {
    val host = LocalActivity.current as? HikariActivity ?: return this
    if (LocalView.current.rootView !== host.window.decorView || !host.artworkMotion.supported) return this
    val bars = host.motionBars
    val key = remember(bars) { Any() }
    DisposableEffect(key) { onDispose { bars.remove(key) } }
    return onGloballyPositioned { node ->
        val old = bars[key]
        if (old?.layout !== node || old.visible !== visible || old.role != role || old.top != top) {
            bars[key] = MotionBar(top, node, role, visible)
        }
    }
}

@Composable
internal fun rememberArtworkAnchor(identity: Any, radius: Dp, enabled: Boolean = true): ArtworkAnchor? {
    if (!enabled) return null
    val host = LocalActivity.current as? HikariActivity ?: return null
    val motion = host.artworkMotion
    if (!motion.supported || LocalView.current.rootView !== host.window.decorView) return null
    val density = LocalDensity.current
    val source = remember(motion, identity, radius, density) {
        ArtworkAnchor(host, motion, with(density) { radius.toPx() })
    }
    source.color = CouiPageDefaults.themeColors().background.toArgb()
    DisposableEffect(source) { onDispose { source.layout = null } }
    return source
}

@Composable
internal fun rememberControlAnchor(identity: Any, radius: Dp) =
    rememberArtworkAnchor(identity, radius)?.apply { ready = true }

internal fun Modifier.artworkSource(anchor: ArtworkAnchor?): Modifier =
    if (anchor == null) this else onGloballyPositioned { anchor.layout = it }

// Only a synchronous navigation request from this click may consume the image.
internal fun ArtworkAnchor?.withMotion(onClick: () -> Unit) {
    if (this == null || !ready) return onClick()
    motion.source = this
    try {
        onClick()
    } finally {
        motion.source = null
    }
}
