package moe.huiguang.pixiv.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationFormattingTest {

    @Test
    fun `formatWorkNotificationTitle returns trimmed author name only`() {
        assertEquals("望月", formatWorkNotificationTitle("望月"))
        assertEquals("acloudyskye", formatWorkNotificationTitle("  acloudyskye  "))
        assertEquals("", formatWorkNotificationTitle("   "))
    }
}
