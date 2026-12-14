package moe.huiguang.pixiv.design.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.doOnPreDraw
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Item

@Composable
internal fun NavigationItem(
    onClick: () -> Unit,
    identity: Any = Unit,
    radius: Dp = 0.dp,
    trailing: @Composable () -> Unit = {},
    summary: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
) {
    val anchor = rememberControlAnchor(identity, radius)
    Item(
        modifier = Modifier.controlSource(anchor, CouiPageDefaults.themeColors().card),
        onClick = { anchor.withMotion(onClick) },
        trailing = trailing,
        summary = summary,
        title = title,
    )
}

internal fun Modifier.controlSource(
    anchor: ArtworkAnchor?, color: Color, afterChildren: Boolean = false, artwork: RowArtworkSource? = null,
): Modifier {
    if (anchor == null) return this
    anchor.color = color.toArgb()
    anchor.allowCrop = true
    return artworkSource(anchor).captureBeforePress(anchor, afterChildren, artwork)
}

// Inside a clickable account card, let nested images and the UID chip claim DOWN first.
internal fun Modifier.captureBeforePress(
    anchor: ArtworkAnchor?, afterChildren: Boolean = false, artwork: RowArtworkSource? = null,
): Modifier {
    if (anchor == null) return this
    return pointerInput(anchor, afterChildren, artwork) {
        awaitEachGesture {
            val down = awaitFirstDown(
                requireUnconsumed = afterChildren,
                pass = if (afterChildren) PointerEventPass.Main else PointerEventPass.Initial,
            )
            val source = artwork?.select(anchor, down.position) ?: anchor
            // Wait until the last clean frame. A drag can cancel before we allocate a bitmap.
            var release: (() -> Unit)? = null
            val beforeDraw = anchor.host.window.decorView.doOnPreDraw {
                release = source.motion.prepare(source.host, source)
            }
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (change.id != down.id || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    if (!change.pressed) {
                        if (release == null) release = source.motion.prepare(source.host, source)
                        break
                    }
                    val final = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull() ?: break
                    if (final.isConsumed && final.position != final.previousPosition) break
                }
            } finally {
                beforeDraw.removeListener()
                release?.invoke()
                // The row's clickable consumes UP in the Main pass of this event.
                if (artwork != null) anchor.host.window.decorView.post { artwork.clear(source) }
            }
        }
    }
}
