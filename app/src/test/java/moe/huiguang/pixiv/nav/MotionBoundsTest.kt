package moe.huiguang.pixiv.nav

import androidx.compose.ui.unit.IntRect
import org.junit.Assert.*
import org.junit.Test

class MotionBoundsTest {
    private val whole = IntRect(20, 100, 420, 1000)
    private val bars = listOf(true to IntRect(0, 0, 900, 160), false to IntRect(0, 900, 450, 1100))

    @Test fun homeSliceUsesOriginalPixelsAtBothViewportEdges() {
        val safe = IntRect(0, 150, 500, 900)
        val lower = IntRect(40, 660, 340, 1220)
        val upper = IntRect(40, -250, 340, 310)
        fun slice(image: IntRect) = motionBounds(image, image, safe, emptyList(), true, 24, 300000)
            ?.let { localImageCrop(image, it) }
        assertEquals(IntRect(0, 0, 300, 240), slice(lower))
        assertEquals(IntRect(0, 400, 300, 560), slice(upper))
        assertNull(slice(lower.copy(top = 880)))
    }

    @Test fun cropOnlyVisibleContentAndCenterLongImage() {
        assertEquals(IntRect(20, 330, 420, 730), motionBounds(whole, whole, whole, bars, true, 48, 160000))
        assertNull(motionBounds(whole, whole, whole, bars, false, 48, 400000))
        assertNull(motionBounds(whole, whole.copy(left = 420), whole, bars, true, 48, 400000))
        assertNull(motionBounds(whole, whole.copy(top = 880), whole, bars, true, 48, 400000))
    }

    @Test fun unobstructedPaneDoesNotInheritOtherPaneBar() {
        val right = IntRect(470, 200, 850, 1000)
        assertEquals(right, motionBounds(right, right, right, bars, false, 48, 400000))
        assertNull(motionBounds(right, right.copy(left = 500), right, bars, false, 48, 400000))
    }
}
