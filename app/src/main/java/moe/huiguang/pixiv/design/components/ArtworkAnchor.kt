package moe.huiguang.pixiv.design.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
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
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import moe.huiguang.pixiv.HikariActivity
import moe.huiguang.pixiv.nav.ArtworkWindowTransition

internal class ArtworkAnchor(val host: HikariActivity, val motion: ArtworkWindowTransition, val radiusPx: Float) {
    var ready = false
    var layout: LayoutCoordinates? = null
    var color = 0
    var top = 0
    var bottom = 0
    var allowCrop = false
    var coverContainer: ArtworkAnchor? = null
    var showCoverPage: ((Int) -> Boolean)? = null
    var coverImage: ((Int) -> CoverImage?)? = null
}

internal data class CoverImage(val url: String, val background: Int, val decodeSize: Int, val rgb565: Boolean)

@Composable
internal fun Modifier.motionBar(top: Boolean): Modifier {
    val host = LocalActivity.current as? HikariActivity ?: return this
    if (LocalView.current.rootView !== host.window.decorView || !host.artworkMotion.supported) return this
    val bars = host.motionBars
    val key = remember(bars) { Any() }
    DisposableEffect(key) { onDispose { bars.remove(key) } }
    return onGloballyPositioned { bars[key] = top to it }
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
    source.top = WindowInsets.systemBars.getTop(density) + with(density) { 52.dp.roundToPx() }
    source.bottom = WindowInsets.systemBars.getBottom(density)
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
