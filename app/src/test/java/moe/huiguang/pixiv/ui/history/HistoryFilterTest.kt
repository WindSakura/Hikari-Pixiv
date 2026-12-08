package moe.huiguang.pixiv.ui.history

import moe.huiguang.pixiv.data.model.HistoryEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFilterTest {

    private val illustEntry = HistoryEntry(
        pid = "139151877",
        kind = HistoryEntry.KIND_ILLUST,
        title = "Christmas Eve Starlight",
        thumbUrl = "https://i.pximg.net/1.jpg",
        at = 1_000L,
        userName = "TaiTai",
        illustType = 0,
        tags = listOf("オリジナル", "白髪", "星空"),
        isBookmarked = true,
        bookmarkCount = 320,
    )

    private val authorEntry = HistoryEntry(
        pid = "12345",
        kind = HistoryEntry.KIND_AUTHOR,
        title = "TaiTai",
        thumbUrl = "https://i.pximg.net/u.jpg",
        at = 900L,
    )

    @Test
    fun `matchesHistorySearch matches title, tags with optional hash, and multi-token queries`() {
        assertTrue(matchesHistorySearch(illustEntry, ""))
        assertTrue(matchesHistorySearch(illustEntry, "christmas"))
        assertTrue(matchesHistorySearch(illustEntry, "白髪"))
        assertTrue(matchesHistorySearch(illustEntry, "#オリジナル"))
        assertTrue(matchesHistorySearch(illustEntry, "starlight #星空"))
        assertTrue(matchesHistorySearch(illustEntry, "139151877"))
        assertFalse(matchesHistorySearch(illustEntry, "starlight 漫画"))
        assertFalse(matchesHistorySearch(illustEntry, "unrelated"))
    }

    @Test
    fun `matchesHistoryLikeFilter separates liked and unliked works while keeping authors in all`() {
        assertTrue(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_ALL, isLiked = true))
        assertTrue(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_ONLY, isLiked = true))
        assertFalse(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_NONE, isLiked = true))

        assertTrue(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_ALL, isLiked = false))
        assertFalse(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_ONLY, isLiked = false))
        assertTrue(matchesHistoryLikeFilter(illustEntry, HISTORY_LIKE_NONE, isLiked = false))

        assertTrue(matchesHistoryLikeFilter(authorEntry, HISTORY_LIKE_ALL, isLiked = false))
        assertFalse(matchesHistoryLikeFilter(authorEntry, HISTORY_LIKE_ONLY, isLiked = false))
        assertFalse(matchesHistoryLikeFilter(authorEntry, HISTORY_LIKE_NONE, isLiked = false))
    }
}
