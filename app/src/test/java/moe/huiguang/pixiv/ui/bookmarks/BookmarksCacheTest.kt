package moe.huiguang.pixiv.ui.bookmarks

import moe.huiguang.pixiv.data.model.BookmarkItem
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SearchCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarksCacheTest {

    private fun bookmark(id: String, kind: String = HistoryEntry.KIND_ILLUST) = BookmarkItem(
        id = id,
        kind = kind,
        title = "Title $id",
        thumbUrl = "https://i.pximg.net/$id.jpg",
        userName = "Author",
        pageCount = 1,
        textCount = if (kind == HistoryEntry.KIND_NOVEL) 1000 else 0,
        isAdult = false,
        bookmarkId = "bm-$id",
    )

    @Test
    fun `cache preserves paginated items across re-entry and prunes unbookmarked items`() {
        val cache = BookmarksCache(capacity = 4)
        val initial = (1..3).map { bookmark("i$it") } + bookmark("n1", HistoryEntry.KIND_NOVEL)
        cache.put(
            sessionUserId = "u1",
            targetUserId = "u1",
            privateOnly = false,
            entry = BookmarksCache.Entry(
                items = initial,
                offset = 48,
                ended = false,
                syncedAddRevision = 2L,
            ),
        )

        val restored = cache.get(sessionUserId = "u1", targetUserId = "u1", privateOnly = false)
        assertNotNull(restored)
        assertEquals(4, restored!!.items.size)
        assertEquals(48, restored.offset)

        cache.removeWork(sessionUserId = "u1", kind = HistoryEntry.KIND_ILLUST, workId = "i2")
        val afterRemove = cache.get(sessionUserId = "u1", targetUserId = "u1", privateOnly = false)!!
        assertEquals(listOf("i1", "i3", "n1"), afterRemove.items.map { it.id })
        assertEquals(48, afterRemove.offset)

        cache.clear()
        assertNull(cache.get(sessionUserId = "u1", targetUserId = "u1", privateOnly = false))
    }

    @Test
    fun `mergeHead prepends new items without duplicating existing tail pages`() {
        val existing = listOf(bookmark("3"), bookmark("2"), bookmark("1"))
        val freshHead = listOf(bookmark("5"), bookmark("4"), bookmark("3"), bookmark("2"))
        val (merged, addedCount) = BookmarksCache.mergeHead(existing, freshHead)
        assertEquals(2, addedCount)
        assertEquals(listOf("5", "4", "3", "2", "1"), merged.map { it.id })
    }

    @Test
    fun `cache isolates illust, manga, and novel buckets per visibility`() {
        val cache = BookmarksCache(capacity = 8)
        cache.put(
            sessionUserId = "u1",
            targetUserId = "u1",
            privateOnly = false,
            category = SearchCategory.ILLUST,
            entry = BookmarksCache.Entry(listOf(bookmark("i1")), offset = 48, ended = false),
        )
        cache.put(
            sessionUserId = "u1",
            targetUserId = "u1",
            privateOnly = false,
            category = SearchCategory.MANGA,
            entry = BookmarksCache.Entry(listOf(bookmark("m1")), offset = 48, ended = false),
        )
        cache.put(
            sessionUserId = "u1",
            targetUserId = "u1",
            privateOnly = true,
            category = SearchCategory.NOVEL,
            entry = BookmarksCache.Entry(listOf(bookmark("n1", HistoryEntry.KIND_NOVEL)), offset = 48, ended = true),
        )

        assertEquals(listOf("i1"), cache.get("u1", "u1", false, SearchCategory.ILLUST)?.items?.map { it.id })
        assertEquals(listOf("m1"), cache.get("u1", "u1", false, SearchCategory.MANGA)?.items?.map { it.id })
        assertNull(cache.get("u1", "u1", false, SearchCategory.NOVEL))
        assertEquals(listOf("n1"), cache.get("u1", "u1", true, SearchCategory.NOVEL)?.items?.map { it.id })
    }

    @Test
    fun `pruneUnbookmarked removes only entries marked false for session user`() {
        val cache = BookmarksCache(capacity = 4)
        val pub = listOf(bookmark("i1"), bookmark("i2"), bookmark("n1", HistoryEntry.KIND_NOVEL))
        val priv = listOf(bookmark("p1"), bookmark("n2", HistoryEntry.KIND_NOVEL))
        val otherUser = listOf(bookmark("i2"))
        cache.put("u1", "u1", false, BookmarksCache.Entry(items = pub, offset = 48, ended = false))
        cache.put("u1", "u1", true, BookmarksCache.Entry(items = priv, offset = 48, ended = true))
        cache.put("u1", "other", false, BookmarksCache.Entry(items = otherUser, offset = 48, ended = false))

        cache.pruneUnbookmarked(
            sessionUserId = "u1",
            bookmarkedIllusts = mapOf("i1" to true, "i2" to false, "p1" to false),
            bookmarkedNovels = mapOf("n1" to false, "n2" to true),
        )

        assertEquals(listOf("i1"), cache.get("u1", "u1", false)!!.items.map { it.id })
        assertEquals(listOf("n2"), cache.get("u1", "u1", true)!!.items.map { it.id })
        assertEquals(listOf("i2"), cache.get("u1", "other", false)!!.items.map { it.id })
    }
}
