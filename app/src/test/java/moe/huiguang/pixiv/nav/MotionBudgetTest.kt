package moe.huiguang.pixiv.nav

import org.junit.Assert.*
import org.junit.Test

class MotionBudgetTest {
    @Test fun fullOpaqueCoverSharesTheSameByteLimitWithArgbCaptures() {
        val budget = MotionBudget(512L shl 20)
        assertNull(budget.reserve(1536, 2048, 0))
        assertNull(budget.reserve(1536, 2049, 0, rgb565 = true))
        val cover = checkNotNull(budget.reserve(1536, 2048, 0, rgb565 = true))
        assertEquals(6L shl 20, cover.bytes)
        assertNull(budget.reserve(1024, 513, 0))
        assertNotNull(budget.reserve(1024, 512, 0))
    }

    @Test fun simultaneousCopiesAndLostRomCallbacks() {
        val budget = MotionBudget(512L shl 20)
        val first = checkNotNull(budget.reserve(1536, 1024, 0))
        assertNull(budget.reserve(1024, 1024, 5000))
        first.submitted(5000)
        assertNull(budget.reserve(1024, 1024, 6499))
        val next = checkNotNull(budget.reserve(1024, 1024, 6500))
        first.release()
        assertNull(budget.reserve(1536, 1024, 6501))
        next.release()
        assertNotNull(budget.reserve(1536, 1024, 6502))
    }

    @Test fun smallHeapAndInvalidDimensions() {
        val budget = MotionBudget(128L shl 20)
        assertNull(budget.reserve(Int.MAX_VALUE, Int.MAX_VALUE, 0))
        assertNull(budget.reserve(0, 512, 0))
        assertNull(budget.reserve(1024, 1024, 0))
        assertNotNull(budget.reserve(768, 1024, 0))
    }
}
