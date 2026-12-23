/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.huiguang.pixiv.data.store.ContentBadgeKind

/** Record one draw of the clipped image and its overlays, never the enclosing window. */
internal class CardCapture(
    private val context: GraphicsContext,
    private val density: Density,
    private val direction: LayoutDirection,
) {
    class Request(val layer: GraphicsLayer) {
        val drawn = CompletableDeferred<Unit>()
    }
    var request by mutableStateOf<Request?>(null)
        private set

    suspend fun capture(crop: IntRect): Bitmap? {
        if (request != null) return null
        val frame = Request(context.createGraphicsLayer())
        var region: GraphicsLayer? = null
        try {
            request = frame
            frame.drawn.await()
            val size = IntSize(crop.width, crop.height)
            if (crop.right > frame.layer.size.width || crop.bottom > frame.layer.size.height) return null
            val output = if (frame.layer.size == size) frame.layer else {
                // Keep the on-screen draw intact. Only the exported layer is cropped.
                context.createGraphicsLayer().also { slice ->
                    region = slice
                    slice.record(density, direction, size) {
                        translate(-crop.left.toFloat(), -crop.top.toFloat()) { drawLayer(frame.layer) }
                    }
                }
            }
            val bitmap = output.toImageBitmap().asAndroidBitmap()
            if (bitmap.config == Bitmap.Config.ARGB_8888 && !bitmap.isMutable) return bitmap
            return withContext(Dispatchers.Default) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
        } finally {
            request = null
            region?.let(context::releaseGraphicsLayer)
            context.releaseGraphicsLayer(frame.layer)
        }
    }
}

@Composable
internal fun Modifier.cardCapture(
    anchor: ArtworkAnchor?, blurred: Boolean, badges: List<ContentBadgeKind>, dark: Boolean,
): Modifier {
    if (anchor == null) return this
    val graphics = LocalGraphicsContext.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val capture = remember(anchor, graphics, density, direction, blurred, badges, dark) {
        CardCapture(graphics, density, direction)
    }
    DisposableEffect(anchor, capture) {
        anchor.cardCapture = capture
        onDispose { anchor.cardCapture = null }
    }
    return drawWithContent {
        // The export layer can be released before the render thread presents this frame.
        // Keep the visible card independent of it, even if capture is cancelled mid-press.
        drawContent()
        val frame = capture.request ?: return@drawWithContent
        if (!frame.drawn.isCompleted) {
            frame.layer.record { this@drawWithContent.drawContent() }
            frame.drawn.complete(Unit)
        }
    }
}
