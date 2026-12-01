package moe.huiguang.pixiv.design.icons

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorNode
import androidx.compose.ui.graphics.vector.VectorPath
import com.composables.icons.lucide.ArrowUpToLine
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.FileOutput
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.X

/**
 * Lucide glyphs normalized to COUI's optical stroke weight.
 *
 * COUI system icons use ~1.4dp strokes at a 24dp box (`coui_back_filled` is
 * 1.4), while Lucide ships 2f. Rendering Lucide at its default weight next to
 * `CouiIcons` makes downloads / external links look heavier than the heart or
 * the bottom-bar icons. This object rebuilds the selected Lucide vectors with
 * a 1.4f stroke, keeping the Lucide path data and license.
 */
object LucideThin {
    private const val STROKE_WIDTH = 1.4f

    val ArrowUpToLine: ImageVector = Lucide.ArrowUpToLine.withStrokeWidth(STROKE_WIDTH)
    val Bookmark: ImageVector = Lucide.Bookmark.withStrokeWidth(STROKE_WIDTH)
    val BookmarkCheck: ImageVector = Lucide.BookmarkCheck.withStrokeWidth(STROKE_WIDTH)
    val Check: ImageVector = Lucide.Check.withStrokeWidth(STROKE_WIDTH)
    val Download: ImageVector = Lucide.Download.withStrokeWidth(STROKE_WIDTH)
    val ExternalLink: ImageVector = Lucide.ExternalLink.withStrokeWidth(STROKE_WIDTH)
    val Eye: ImageVector = Lucide.Eye.withStrokeWidth(STROKE_WIDTH)
    val EyeOff: ImageVector = Lucide.EyeOff.withStrokeWidth(STROKE_WIDTH)
    val FileOutput: ImageVector = Lucide.FileOutput.withStrokeWidth(STROKE_WIDTH)
    val Folder: ImageVector = Lucide.Folder.withStrokeWidth(STROKE_WIDTH)
    val Maximize2: ImageVector = Lucide.Maximize2.withStrokeWidth(STROKE_WIDTH)
    val Minus: ImageVector = Lucide.Minus.withStrokeWidth(STROKE_WIDTH)
    val Pause: ImageVector = Lucide.Pause.withStrokeWidth(STROKE_WIDTH)
    val Play: ImageVector = Lucide.Play.withStrokeWidth(STROKE_WIDTH)
    val Plus: ImageVector = Lucide.Plus.withStrokeWidth(STROKE_WIDTH)
    val RotateCcw: ImageVector = Lucide.RotateCcw.withStrokeWidth(STROKE_WIDTH)
    val X: ImageVector = Lucide.X.withStrokeWidth(STROKE_WIDTH)
}

private fun ImageVector.withStrokeWidth(width: Float): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )

    fun addNode(node: VectorNode) {
        when (node) {
            is VectorPath -> builder.addPath(
                pathData = node.pathData,
                pathFillType = node.pathFillType,
                name = node.name,
                fill = node.fill,
                fillAlpha = node.fillAlpha,
                stroke = node.stroke,
                strokeAlpha = node.strokeAlpha,
                strokeLineWidth = width,
                strokeLineCap = node.strokeLineCap,
                strokeLineJoin = node.strokeLineJoin,
                strokeLineMiter = node.strokeLineMiter,
                trimPathStart = node.trimPathStart,
                trimPathEnd = node.trimPathEnd,
                trimPathOffset = node.trimPathOffset,
            )

            is VectorGroup -> {
                builder.addGroup(
                    name = node.name,
                    rotate = node.rotation,
                    pivotX = node.pivotX,
                    pivotY = node.pivotY,
                    scaleX = node.scaleX,
                    scaleY = node.scaleY,
                    translationX = node.translationX,
                    translationY = node.translationY,
                    clipPathData = node.clipPathData,
                )
                node.forEach(::addNode)
                builder.clearGroup()
            }
        }
    }

    root.forEach(::addNode)
    return builder.build()
}
