package moe.huiguang.pixiv.nav

import org.junit.Assert.*
import org.junit.Test

class ReturnGateTest {
    private var now = 0L
    private val events = mutableListOf<Pair<Long, Runnable>>()
    private val tabs = mutableListOf<Int>()
    private var accepted = false
    private val gate = ReturnGate(
        schedule = { task, delay -> events.add(now + delay to task) },
        remove = { task -> events.removeAll { it.second === task } },
        interrupt = { accepted },
        nextFrame = { events.add(now + 16L to Runnable(it)) },
    )

    private fun advance(ms: Long) {
        now += ms
        while (true) {
            val event = events.minByOrNull { it.first }?.takeIf { it.first <= now } ?: return
            events.remove(event)
            event.second.run()
        }
    }

    @Test fun rejectedInterruptAndMissingCallbackApplyLatestTapOnly() {
        gate.begin(1)
        gate.select { tabs.add(1) }
        advance(100)
        gate.select { tabs.add(2) }
        advance(19)
        assertTrue(tabs.isEmpty())
        advance(1)
        gate.end(1)
        assertEquals(listOf(2), tabs)
        assertTrue(events.isEmpty())
    }

    @Test fun staleCallbackCannotReleaseNextReturn() {
        accepted = true
        gate.begin(1)
        gate.select { tabs.add(1) }
        advance(16)
        gate.begin(2)
        gate.end(1)
        gate.select { tabs.add(2) }
        assertEquals(listOf(1), tabs)
        gate.end(2)
        advance(1000)
        assertEquals(listOf(1, 2), tabs)
        assertTrue(events.isEmpty())
    }
}
