package moe.huiguang.pixiv.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFormattingTest {

    @Test
    fun `formatWorkNotificationTitle returns trimmed author name only`() {
        assertEquals("望月", formatWorkNotificationTitle("望月"))
        assertEquals("acloudyskye", formatWorkNotificationTitle("  acloudyskye  "))
        assertEquals("", formatWorkNotificationTitle("   "))
    }

    @Test
    fun `flexIntervalMinutes respects 15-minute minimum and quarter window`() {
        assertEquals(15L, NotificationPollPolicy.flexIntervalMinutes(30))
        assertEquals(15L, NotificationPollPolicy.flexIntervalMinutes(60))
        assertEquals(30L, NotificationPollPolicy.flexIntervalMinutes(120))
        assertEquals(60L, NotificationPollPolicy.flexIntervalMinutes(240))
    }

    @Test
    fun `isInQuietHours covers 23_00 through 06_59 only`() {
        assertTrue(NotificationPollPolicy.isInQuietHours(23))
        assertTrue(NotificationPollPolicy.isInQuietHours(0))
        assertTrue(NotificationPollPolicy.isInQuietHours(6))
        assertFalse(NotificationPollPolicy.isInQuietHours(7))
        assertFalse(NotificationPollPolicy.isInQuietHours(22))
    }

    @Test
    fun `shouldPollTier enforces cooldown window cleanly`() {
        val cooldown = NotificationPollPolicy.PIXIVISION_COOLDOWN_MS
        assertTrue(NotificationPollPolicy.shouldPollTier(0L, 1_000_000L, cooldown))
        assertFalse(NotificationPollPolicy.shouldPollTier(1_000_000L, 1_000_000L + cooldown - 1L, cooldown))
        assertTrue(NotificationPollPolicy.shouldPollTier(1_000_000L, 1_000_000L + cooldown, cooldown))
    }

    @Test
    fun `shouldSkipFollowingForForeground skips within current poll interval`() {
        val now = 10_000_000L
        assertFalse(NotificationPollPolicy.shouldSkipFollowingForForeground(0L, now, 120))
        assertTrue(NotificationPollPolicy.shouldSkipFollowingForForeground(now - 30 * 60_000L, now, 120))
        assertFalse(NotificationPollPolicy.shouldSkipFollowingForForeground(now - 120 * 60_000L, now, 120))
    }
}
