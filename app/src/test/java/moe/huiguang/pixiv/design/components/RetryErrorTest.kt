package moe.huiguang.pixiv.design.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class RetryErrorTest {

    @Test
    fun `isTimeoutError detects explicit markers and timeout messages`() {
        assertTrue(isTimeoutError(TIMEOUT_ERROR_MARKER))
        assertTrue(isTimeoutError("request timed out"))
        assertTrue(isTimeoutError("HTTP 408 Request Timeout"))
        assertFalse(isTimeoutError("HTTP 403 Forbidden"))
        assertFalse(isTimeoutError(null))
    }

    @Test
    fun `isRateLimitError detects rate limit status codes`() {
        assertTrue(isRateLimitError("429 Too Many Requests"))
        assertTrue(isRateLimitError("HTTP 429"))
        assertFalse(isRateLimitError(TIMEOUT_ERROR_MARKER))
    }

    @Test
    fun `formatThrowableMarker classifies timeout and non-timeout errors`() {
        assertEquals(
            TIMEOUT_ERROR_MARKER,
            formatThrowableMarker(SocketTimeoutException("connect timed out")),
        )
        assertEquals(
            "403 Forbidden",
            formatThrowableMarker(IllegalStateException("403 Forbidden")),
        )
    }
}
