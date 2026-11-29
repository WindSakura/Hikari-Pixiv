package moe.huiguang.pixiv.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderProgressTest {

    @Test
    fun `stepped scroll advances at least one block on short novels`() {
        assertEquals(6, computeSteppedScrollBlock(blockCount = 20, currentBlock = 5, currentPercent = 26, deltaSteps = 1))
        assertEquals(4, computeSteppedScrollBlock(blockCount = 20, currentBlock = 5, currentPercent = 26, deltaSteps = -1))
    }

    @Test
    fun `stepped scroll uses percent granularity on long novels and escapes 100 percent`() {
        assertEquals(2, computeSteppedScrollBlock(blockCount = 200, currentBlock = 0, currentPercent = 0, deltaSteps = 1))
        // When near bottom at 100% (!canScrollForward), -1 must step above currentBlock
        assertEquals(194, computeSteppedScrollBlock(blockCount = 200, currentBlock = 195, currentPercent = 100, deltaSteps = -1))
    }

    @Test
    fun `stepped scroll clamps cleanly at start and end`() {
        assertEquals(0, computeSteppedScrollBlock(blockCount = 20, currentBlock = 0, currentPercent = 0, deltaSteps = -1))
        assertEquals(19, computeSteppedScrollBlock(blockCount = 20, currentBlock = 19, currentPercent = 100, deltaSteps = 1))
        assertEquals(0, computeSteppedScrollBlock(blockCount = 1, currentBlock = 0, currentPercent = 0, deltaSteps = 1))
    }

    @Test
    fun `relative slider step accumulates drag delta from anchor fraction without jumping`() {
        // Thumb starts at 20%; finger moves +15% of track -> lands on step 35 (not press position)
        assertEquals(35, computeRelativeSliderStep(anchorFraction = 0.20f, deltaXPx = 30f, usableWidthPx = 200f))
        // Dragging slightly left from 50% moves proportionally backward
        assertEquals(40, computeRelativeSliderStep(anchorFraction = 0.50f, deltaXPx = -20f, usableWidthPx = 200f))
        // Clamped cleanly at 0 and 100 endpoints
        assertEquals(0, computeRelativeSliderStep(anchorFraction = 0.05f, deltaXPx = -50f, usableWidthPx = 200f))
        assertEquals(100, computeRelativeSliderStep(anchorFraction = 0.90f, deltaXPx = 50f, usableWidthPx = 200f))
    }
}
