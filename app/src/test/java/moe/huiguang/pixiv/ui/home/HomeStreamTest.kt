package moe.huiguang.pixiv.ui.home

import moe.huiguang.pixiv.data.model.HomeFeed
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HomeStreamTest {

    private fun item(id: String, category: SearchCategory = SearchCategory.ILLUST) = SearchItem(
        id = id,
        category = category,
        title = "Title $id",
        thumbUrl = "https://i.pximg.net/$id.jpg",
        fullUrl = "https://i.pximg.net/$id.jpg",
        userId = "1",
        userName = "Author",
        xRestrict = 0,
        width = 800,
        height = 1000,
        pageCount = 1,
        textCount = if (category == SearchCategory.NOVEL) 1000 else 0,
        tags = emptyList(),
        seriesTitle = null,
    )

    @Test
    fun `loadMore batches with novels strictly append without shifting prior artwork items`() {
        val initialArt = (1..6).map { item("a$it") }
        val initialNovels = listOf(item("n1", SearchCategory.NOVEL), item("n2", SearchCategory.NOVEL))
        val batch1 = filterHomeWorkStream(
            artworks = initialArt,
            novels = initialNovels,
            filter = HOME_FILTER_ILLUST or HOME_FILTER_MANGA or HOME_FILTER_NOVEL,
            batches = listOf(6 to 2),
        )

        val page2Art = initialArt + (7..9).map { item("a$it") }
        val page2Novels = initialNovels + listOf(item("n3", SearchCategory.NOVEL))
        val batch2 = filterHomeWorkStream(
            artworks = page2Art,
            novels = page2Novels,
            filter = HOME_FILTER_ILLUST or HOME_FILTER_MANGA or HOME_FILTER_NOVEL,
            batches = listOf(6 to 2, 3 to 1),
        )
        assertEquals(batch1, batch2.take(batch1.size))

        val page3Art = page2Art + (10..12).map { item("a$it") }
        val page3Novels = page2Novels + listOf(
            item("n4", SearchCategory.NOVEL),
            item("n5", SearchCategory.NOVEL),
        )
        val batch3 = filterHomeWorkStream(
            artworks = page3Art,
            novels = page3Novels,
            filter = HOME_FILTER_ILLUST or HOME_FILTER_MANGA or HOME_FILTER_NOVEL,
            batches = listOf(6 to 2, 3 to 1, 3 to 2),
        )
        assertEquals(batch2, batch3.take(batch2.size))
    }

    @Test
    fun `bookmark multi-select filter handles public-private mixed batches cleanly`() {
        val artworks = listOf(item("i1", SearchCategory.ILLUST), item("m1", SearchCategory.MANGA), item("i2", SearchCategory.ILLUST))
        val novels = listOf(item("n1", SearchCategory.NOVEL))

        assertEquals(
            listOf("i1", "m1", "i2"),
            filterHomeWorkStream(artworks, novels, HOME_FILTER_ILLUST or HOME_FILTER_MANGA, batches = listOf(3 to 1)).map { it.id },
        )
        assertEquals(
            listOf("m1"),
            filterHomeWorkStream(artworks, novels, HOME_FILTER_MANGA, batches = listOf(3 to 1)).map { it.id },
        )
        assertEquals(
            listOf("n1"),
            filterHomeWorkStream(artworks, novels, HOME_FILTER_NOVEL, batches = listOf(3 to 1)).map { it.id },
        )
        assertEquals(
            listOf("i1", "m1", "i2", "n1"),
            filterHomeWorkStream(
                artworks,
                novels,
                HOME_FILTER_ILLUST or HOME_FILTER_MANGA or HOME_FILTER_NOVEL,
                batches = listOf(3 to 1),
            ).map { it.id },
        )
    }

    @Test
    fun `pruneBookmarkFeed updates artworks novels and batch counts after deferred removal`() {
        val feed = HomeBookmarkFeed(
            artworks = listOf(item("a1"), item("a2"), item("a3")),
            novels = listOf(item("n1", SearchCategory.NOVEL), item("n2", SearchCategory.NOVEL)),
            batches = listOf(2 to 1, 1 to 1),
            nextOffset = 48,
        )
        assertNull(pruneBookmarkFeed(feed, mapOf("a1" to true), emptyMap()))

        val pruned = pruneBookmarkFeed(
            feed = feed,
            bookmarkedIllusts = mapOf("a2" to false, "a1" to true),
            bookmarkedNovels = mapOf("n1" to false),
        )
        assertNotNull(pruned)
        assertEquals(listOf("a1", "a3"), pruned!!.artworks.map { it.id })
        assertEquals(listOf("n2"), pruned.novels.map { it.id })
        assertEquals(listOf(1 to 0, 1 to 1), pruned.batches)
        assertEquals(48, pruned.nextOffset)
    }

    @Test
    fun `preservePixivisionIfEmpty retains existing features when fresh feed omits them`() {
        val existing = listOf(
            PixivisionSummary(
                id = "p1",
                title = "Feature",
                category = "Spotlight",
                categorySlug = "spotlight",
                coverUrl = "https://img/p1.jpg",
                date = "2026-12-01",
            ),
        )
        val emptyFresh = HomeFeed(recommended = listOf(item("r1")), pixivision = emptyList())
        assertEquals(existing, preservePixivisionIfEmpty(emptyFresh, existing).pixivision)

        val freshWithItems = listOf(
            PixivisionSummary(
                id = "p2",
                title = "New",
                category = "Spotlight",
                categorySlug = "spotlight",
                coverUrl = "https://img/p2.jpg",
                date = "2026-12-08",
            ),
        )
        assertEquals(
            freshWithItems,
            preservePixivisionIfEmpty(emptyFresh.copy(pixivision = freshWithItems), existing).pixivision,
        )
    }

    @Test
    fun `clampRankingDate enforces JST yesterday upper bound and Pixiv launch lower bound`() {
        val maxDate = java.time.LocalDate.of(2026, 12, 18)
        assertEquals(java.time.LocalDate.of(2026, 12, 1), clampRankingDate("2026-12-01", maxDate))
        assertEquals(maxDate, clampRankingDate(null, maxDate))
        assertEquals(maxDate, clampRankingDate("2099-01-01", maxDate))
        assertEquals(java.time.LocalDate.of(2007, 9, 13), clampRankingDate("1999-01-01", maxDate))
        assertEquals(maxDate, clampRankingDate("not-a-date", maxDate))
        // 2026-12-19 01:00 JST (2026-12-18 16:00 UTC) -> latest ranking date is 2026-12-18.
        val jstMillis = java.time.Instant.parse("2026-12-18T16:00:00Z").toEpochMilli()
        assertEquals(java.time.LocalDate.of(2026, 12, 18), latestRankingDateJst(jstMillis))
    }
}
