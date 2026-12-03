package moe.huiguang.pixiv.ui.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerGeometryTest {

    @Test
    fun `fittedImageSize respects ContentScale Fit for landscape and portrait`() {
        val container = IntSize(1000, 2000)

        // Wide landscape image fits width, leaves vertical letterbox
        val wide = fittedImageSize(container, IntSize(2000, 1000))
        assertEquals(1000f, wide.width, 0.5f)
        assertEquals(500f, wide.height, 0.5f)

        // Ultra-tall portrait image fits height, leaves horizontal pillarbox
        val tall = fittedImageSize(container, IntSize(500, 2000))
        assertEquals(500f, tall.width, 0.5f)
        assertEquals(2000f, tall.height, 0.5f)
    }

    @Test
    fun `clampZoomOffset prevents panning into letterbox void`() {
        val container = IntSize(1000, 2000)
        val wide = IntSize(2000, 1000) // fitted is 1000 x 500

        // At 2.5x zoom: fitted * 2.5 = 2500 x 1250 -> height still < 2000, so maxY must stay 0
        val clamped = clampZoomOffset(
            offset = Offset(2000f, 500f),
            scale = 2.5f,
            container = container,
            image = wide,
        )
        assertEquals(750f, clamped.x, 0.5f)
        assertEquals(0f, clamped.y, 0.5f)
    }

    @Test
    fun `doubleTapTargetOffset shifts toward tapped corner within bounds`() {
        val container = IntSize(1000, 2000)
        val image = IntSize(1000, 2000)

        val topLeftOffset = doubleTapTargetOffset(
            tap = Offset(100f, 200f),
            targetScale = 2.5f,
            container = container,
            image = image,
        )
        // Tapping top-left should shift image down-right (positive X, positive Y), clamped to max (750, 1500)
        assertEquals(600f, topLeftOffset.x, 0.5f)
        assertEquals(1200f, topLeftOffset.y, 0.5f)
    }

    @Test
    fun `nextDoubleTapZoomScale cycles normal to mid to max then back to normal`() {
        val stage1 = nextDoubleTapZoomScale(1f)
        assertEquals(2.0f, stage1, 0.01f)

        val stage2 = nextDoubleTapZoomScale(stage1)
        assertEquals(3.5f, stage2, 0.01f)

        val reset = nextDoubleTapZoomScale(stage2)
        assertEquals(1f, reset, 0.01f)
    }

    @Test
    fun `doubleTapTargetOffset refines focus from stage1 to stage2`() {
        val container = IntSize(1000, 2000)
        val image = IntSize(1000, 2000)

        val stage1Offset = doubleTapTargetOffset(
            tap = Offset(500f, 1000f),
            targetScale = 2.0f,
            container = container,
            image = image,
        )
        assertEquals(0f, stage1Offset.x, 0.5f)
        assertEquals(0f, stage1Offset.y, 0.5f)

        val stage2Offset = doubleTapTargetOffset(
            tap = Offset(350f, 700f),
            targetScale = 3.5f,
            container = container,
            image = image,
            currentScale = 2.0f,
            currentOffset = stage1Offset,
        )
        assertEquals(112.5f, stage2Offset.x, 0.5f)
        assertEquals(225f, stage2Offset.y, 0.5f)
    }

    @Test
    fun `pickCenteredVerticalPage picks item closest to viewport center`() {
        val selected = pickCenteredVerticalPage(
            viewportStart = 0,
            viewportEnd = 1600,
            items = listOf(
                0 to (-900 to 1000), // center -400 -> distance 1200
                1 to (100 to 1200),  // center 700  -> distance 100
                2 to (1300 to 1000), // center 1800 -> distance 1000
            ),
            fallback = 0,
        )
        assertEquals(1, selected)
    }

    @Test
    fun `computeVerticalJumpTarget jumps to requested tall page instead of resetting to page 0`() {
        // Tall portrait comic pages where (viewportH - targetH) / 2 < topPaddingPx
        val step = computeVerticalJumpTarget(
            target = 5,
            viewportHeightPx = 1600,
            topPaddingPx = 180,
            gapPx = 16,
        ) { 1400 }
        assertEquals(VerticalJumpTarget(index = 5, scrollOffsetPx = 0), step)
    }

    @Test
    fun `computeVerticalJumpTarget centers shorter landscape pages using previous anchor`() {
        val step = computeVerticalJumpTarget(
            target = 3,
            viewportHeightPx = 1600,
            topPaddingPx = 180,
            gapPx = 16,
        ) { 500 }
        // desiredTargetTop = (1600 - 500) / 2 = 550; extra = 550 - 180 = 370; span(2) = 516
        assertEquals(VerticalJumpTarget(index = 2, scrollOffsetPx = 516 - 370), step)
    }

    @Test
    fun `viewerSpinnerArc wraps seamlessly at cycle boundaries without angle jump`() {
        val (start0, sweep0) = viewerSpinnerArc(0f)
        val (startMidBefore, sweepMidBefore) = viewerSpinnerArc(0.4999f)
        val (startMidAfter, sweepMidAfter) = viewerSpinnerArc(0.5001f)
        val (start1, sweep1) = viewerSpinnerArc(1f)

        val wrapDelta = ((start1 - start0) % 360f + 360f) % 360f
        assertEquals(0f, wrapDelta, 0.01f)
        assertEquals(sweep0, sweep1, 0.01f)
        assertEquals(startMidBefore, startMidAfter, 0.25f)
        assertEquals(sweepMidBefore, sweepMidAfter, 0.25f)
    }
}
