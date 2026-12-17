package moe.huiguang.pixiv.nav

import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionAvoidanceTest {
    private val menu = IntRect(100, 800, 340, 856)
    private val action = IntRect(352, 800, 408, 856)

    @Test fun landingKeepsTheSamePixelsBetweenBothMovingEdges() {
        val image = IntRect(66, 141, 601, 2771)
        val (plan, exposed) = motionFrame(
            image, listOf(IntRect(0, 0, 1272, 320)),
            listOf(IntRect(50, 180, 1050, 331), IntRect(1090, 170, 1230, 350)),
            listOf(IntRect(265, 2510, 1005, 2676)), minSide = 72,
        )!!
        assertEquals(AvoidancePlan.Both, plan)
        assertEquals(IntRect(66, 331, 601, 2510), exposed)
        assertEquals(IntRect(0, 190, 535, 2369), localImageCrop(image, exposed))
    }

    @Test fun interruptedOpenAlreadyHasTheExposedPixelsEvenWhenTheCardStartsOffscreen() {
        val whole = IntRect(66, -200, 601, 761)
        val visible = whole.copy(top = 141)
        val (plan, shared) = motionFrame(visible, emptyList(),
            listOf(IntRect(50, 180, 1050, 331)), emptyList(), minSide = 72)!!
        assertEquals(AvoidancePlan.Top, plan)
        assertEquals(IntRect(66, 331, 601, 761), shared)
        assertEquals(IntRect(0, 531, 535, 961), localImageCrop(whole, shared))
    }

    @Test fun landingDoesNotCutEmptyCornersOrProduceTinyTargets() {
        fun frame(image: IntRect) = motionFrame(image, emptyList(), emptyList(), listOf(menu, action), 24)
        val corner = IntRect(0, 500, 104, 804)
        val small = IntRect(140, 777, 250, 848)
        val touching = IntRect(140, 300, 250, 800)
        assertEquals(MotionFrame(AvoidancePlan.None, corner), frame(corner))
        assertEquals(MotionFrame(AvoidancePlan.Bottom, small), frame(small))
        assertEquals(MotionFrame(AvoidancePlan.None, touching), frame(touching))
        assertEquals(MotionFrame(AvoidancePlan.Bottom, IntRect(140, 776, 250, 800)),
            frame(IntRect(140, 776, 250, 848)))
    }

    @Test fun windowCopyCannotIncludeButtonsEvenWhenOnlyASliverRemains() {
        val tiny = IntRect(140, 777, 250, 848)
        assertEquals(null, motionFrame(tiny, emptyList(), emptyList(), listOf(menu), 24, isolated = false))
        val topOnly = motionFrame(IntRect(0, 24, 220, 170), listOf(IntRect(0, 0, 420, 90)),
            emptyList(), emptyList(), 24, isolated = false)
        assertEquals(MotionFrame(AvoidancePlan.Top, IntRect(0, 90, 220, 170)), topOnly)
        val rightPane = IntRect(420, 650, 720, 890)
        assertEquals(MotionFrame(AvoidancePlan.None, rightPane),
            motionFrame(rightPane, emptyList(), emptyList(), listOf(menu, action), 24, isolated = false))
    }

    @Test fun onlyPaintedHeaderAndBottomRegionsParticipate() {
        val header = IntRect(0, 24, 420, 88)
        val tabs = IntRect(16, 94, 404, 134)
        fun plan(image: IntRect, collapsed: Boolean = false) = motionFrame(
            image, if (collapsed) listOf(header) else emptyList(),
            listOf(if (collapsed) IntRect(16, 36, 344, 76) else tabs), listOf(menu, action), 24,
        )!!.plan
        assertEquals(AvoidancePlan.None, plan(IntRect(0, 90, 17, 96)))
        assertEquals(AvoidancePlan.Top, plan(IntRect(140, 133, 320, 800)))
        assertEquals(AvoidancePlan.None, plan(IntRect(140, 133, 320, 800), collapsed = true))
        assertEquals(AvoidancePlan.Bottom, plan(IntRect(140, 134, 320, 801)))
        assertEquals(AvoidancePlan.Both, plan(IntRect(140, 87, 320, 801), collapsed = true))
    }

    @Test fun hardLimitsApplyBeforeSelectingParticipants() {
        val full = IntRect(100, -50, 300, 950)
        val safe = IntRect(0, 24, 420, 875)
        val visible = motionBounds(full, full, safe, listOf(true to IntRect(0, 24, 420, 140)),
            crop = true, minHeight = 24, maxPixels = 200000)!!
        assertEquals(IntRect(100, 140, 300, 875), visible)
        assertEquals(AvoidancePlan.Bottom, motionFrame(
            visible, listOf(IntRect(0, 24, 420, 88)), emptyList(), listOf(menu), 24,
        )!!.plan)
        assertEquals(IntRect(0, 190, 200, 925), localImageCrop(full, visible))
    }

    private fun needsBarAvoidance(image: IntRect, bars: List<IntRect>) =
        motionFrame(image, emptyList(), emptyList(), bars, 24)!!.plan.bottom

    @Test fun anyVisibleOverlapTriggersTheSameExit() {
        val bars = listOf(menu, action)
        assertFalse(needsBarAvoidance(IntRect(120, 650, 290, 800), bars))
        assertTrue(needsBarAvoidance(IntRect(120, 650, 290, 801), bars))
        assertTrue(needsBarAvoidance(IntRect(80, 650, 104, 815), bars))
        assertTrue(needsBarAvoidance(IntRect(120, 650, 408, 900), bars))
    }

    @Test fun springOverlapsTheReturnAndLeavesTimeForDeceleration() {
        // Recorded OPEN/BACK pair. A 260 stiffness spring needs about 300 ms
        // to cover 95% of its travel at critical damping.
        val lead = returnLeadInMs(563)
        assertTrue(lead in 299L..366L)
        assertTrue(665 - lead >= 300)
        assertTrue(returnLeadInMs(200) < returnLeadInMs(550))
        assertTrue(returnLeadInMs(4000) < 450L)
    }

    @Test fun onlyVisibleChromeDisplacesTheBar() {
        val bars = listOf(menu, action)
        assertTrue(needsBarAvoidance(IntRect(80, 500, 200, 801), bars))
        assertFalse(needsBarAvoidance(IntRect(0, 500, 104, 804), bars))
        assertFalse(needsBarAvoidance(IntRect(340, 500, 352, 851), bars))
        assertFalse(needsBarAvoidance(IntRect(420, 500, 720, 890), bars))
        val edge = IntRect(360, 600, 520, 838)
        assertTrue(needsBarAvoidance(edge, bars))
        assertFalse(needsBarAvoidance(edge, listOf(menu)))
    }

    @Test fun successfulReturnsCalibrateBothEdgesAndDampenOutliers() {
        val bar = MotionAvoidance()
        fun begin(key: Long, opening: Long = 563L): Long {
            bar.arm(key, if (key % 2 == 0L) AvoidancePlan.Top else AvoidancePlan.Bottom)
            bar.start(key)
            return bar.beginReturn(key, 1000L, opening)!!
        }
        assertEquals(returnLeadInMs(563), begin(1))
        bar.restore(1)
        bar.endReturn(1, 1664L, completed = true)
        assertEquals(332L, begin(2))
        bar.endReturn(2, 1500L, completed = true)
        val smoothed = begin(3)
        assertTrue(smoothed in 300L..329L)
        bar.endReturn(3, 1590L, completed = false)
        assertEquals(smoothed, begin(4))
        bar.endReturn(4, 1100L, completed = true)
        assertEquals(smoothed, begin(5))
        bar.endReturn(5, 3900L, completed = true)
        assertEquals(smoothed, begin(6))
        assertTrue(begin(7, opening = 250) < 180L)
    }

    @Test fun barMovesOnlyWhenTheMatchingWindowStarts() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Bottom)
        assertFalse(bar.displaced)
        bar.finish(1)
        bar.start(1)
        assertFalse(bar.displaced)
        bar.arm(2, AvoidancePlan.Bottom)
        bar.start(1)
        assertFalse(bar.displaced)
        bar.start(2)
        assertTrue(bar.displaced)
    }

    @Test fun staleCancelOrTimeoutCannotRestoreNewerTransition() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Top)
        bar.start(1)
        bar.arm(2, AvoidancePlan.Both)
        bar.start(2)
        bar.restore(1)
        bar.finish(1)
        assertTrue(bar.displaced)
        assertEquals(AvoidancePlan.Both, bar.plan)
        bar.restore(2)
        assertFalse(bar.displaced)
        assertEquals(2L, bar.currentKey())
        bar.finish(2)
        bar.finish(2)
        assertFalse(bar.displaced)
        assertEquals(AvoidancePlan.Both, bar.plan)
    }

    @Test fun returningBeforeOpenCannotDisplaceEitherBarLater() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Both)
        bar.restore(1)
        bar.start(1)
        assertFalse(bar.displaced)
        bar.arm(2, AvoidancePlan.Top)
        bar.start(2)
        bar.restore(2)
        bar.start(2)
        assertFalse(bar.displaced)
        assertEquals(AvoidancePlan.Top, bar.plan)
    }

    @Test fun interruptedOpenAndMissingBackNeverLeaveChromeHidden() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Both)
        bar.start(1)
        assertEquals(null, bar.beginReturn(1, 100, openDuration = null))
        assertFalse(bar.displaced)
        bar.endReturn(1, 620, completed = true)
        bar.arm(2, AvoidancePlan.Top)
        bar.start(2)
        bar.recoverMissingReturn(2)
        assertFalse(bar.displaced)
        bar.arm(3, AvoidancePlan.Bottom)
        bar.start(3)
        assertEquals(returnLeadInMs(560), bar.beginReturn(3, 1000, 560))
        bar.recoverMissingReturn(3)
        assertTrue(bar.displaced)
        assertEquals(null, bar.beginReturn(3, 1100, 560))
        bar.endReturn(3, 1150, completed = false)
        assertFalse(bar.displaced)
    }

    @Test fun anotherTapSupersedesCallbacksEvenIfItNeedsNoAvoidance() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Top)
        bar.start(1)
        bar.beginReturn(1, 0, 500)
        bar.arm(2, AvoidancePlan.None)
        assertFalse(bar.displaced)
        assertEquals(null, bar.currentKey())
        bar.arm(3, AvoidancePlan.Bottom)
        bar.start(3)
        bar.endReturn(1, 700, completed = true)
        bar.recoverMissingReturn(1)
        assertTrue(bar.displaced)
        assertEquals(returnLeadInMs(500), bar.beginReturn(3, 800, 500))
    }

    @Test fun uncroppedReturnDelaysOnlyItsOwnBarsAndStillStartsBeforeLanding() {
        val bar = MotionAvoidance()
        bar.arm(1, AvoidancePlan.Both)
        bar.start(1)
        bar.markUncroppedReturn(1)
        val delay = bar.beginReturn(1, 0, 563)!!
        assertTrue(delay in 400L..480L)
        bar.endReturn(1, 664, completed = true)
        bar.arm(2, AvoidancePlan.Top)
        bar.start(2)
        bar.markUncroppedReturn(1)
        assertEquals(332L, bar.beginReturn(2, 900, 563))
    }
}
