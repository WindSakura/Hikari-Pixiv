package moe.huiguang.pixiv.ui.home

import moe.huiguang.pixiv.data.model.FollowingRestrict
import moe.huiguang.pixiv.data.model.HomeFeed
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.RankingMode
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun `single category recommend streams stay strictly isolated`() {
        val feed = HomeFeed(
            recommended = listOf(item("i1", SearchCategory.ILLUST), item("m_mixed", SearchCategory.MANGA)),
            mangaRecommended = listOf(item("m1", SearchCategory.MANGA), item("m2", SearchCategory.MANGA)),
            novelRecommended = listOf(item("n1", SearchCategory.NOVEL)),
        )

        val illusts = resolveHomeBucketItems(HomeBucketKey.Recommend(SearchCategory.ILLUST), feed, emptyMap())
        val manga = resolveHomeBucketItems(HomeBucketKey.Recommend(SearchCategory.MANGA), feed, emptyMap())
        val novels = resolveHomeBucketItems(HomeBucketKey.Recommend(SearchCategory.NOVEL), feed, emptyMap())

        assertEquals(listOf("i1"), illusts.map { it.id })
        assertEquals(listOf("m1", "m2"), manga.map { it.id })
        assertEquals(listOf("n1"), novels.map { it.id })
    }

    @Test
    fun `single category ranking and dynamics streams isolate categories and respect bucket overrides`() {
        val feed = HomeFeed(
            ranking = listOf(item("ir1", SearchCategory.ILLUST), item("mr_leak", SearchCategory.MANGA)),
            mangaRanking = listOf(item("mr1", SearchCategory.MANGA)),
            novelRanking = listOf(item("nr1", SearchCategory.NOVEL)),
            following = listOf(item("if1", SearchCategory.ILLUST), item("mf1", SearchCategory.MANGA)),
            novelFollowing = listOf(item("nf1", SearchCategory.NOVEL)),
        )

        assertEquals(
            listOf("ir1"),
            resolveHomeBucketItems(HomeBucketKey.Ranking(SearchCategory.ILLUST, RankingMode.DAILY), feed, emptyMap()).map { it.id },
        )
        assertEquals(
            listOf("mr1"),
            resolveHomeBucketItems(HomeBucketKey.Ranking(SearchCategory.MANGA, RankingMode.DAILY), feed, emptyMap()).map { it.id },
        )
        assertEquals(
            listOf("nr1"),
            resolveHomeBucketItems(HomeBucketKey.Ranking(SearchCategory.NOVEL, RankingMode.DAILY), feed, emptyMap()).map { it.id },
        )
        assertEquals(
            listOf("if1"),
            resolveHomeBucketItems(HomeBucketKey.Following(SearchCategory.ILLUST, FollowingRestrict.ALL), feed, emptyMap()).map { it.id },
        )
        assertEquals(
            listOf("mf1"),
            resolveHomeBucketItems(HomeBucketKey.Following(SearchCategory.MANGA, FollowingRestrict.ALL), feed, emptyMap()).map { it.id },
        )
        assertEquals(
            listOf("nf1"),
            resolveHomeBucketItems(HomeBucketKey.Following(SearchCategory.NOVEL, FollowingRestrict.ALL), feed, emptyMap()).map { it.id },
        )

        val bookmarkKey: HomeBucketKey = HomeBucketKey.Bookmarks(SearchCategory.NOVEL, privateOnly = false)
        val overrides = mapOf<HomeBucketKey, List<SearchItem>>(bookmarkKey to listOf(item("nb1", SearchCategory.NOVEL)))
        assertEquals(
            listOf("nb1"),
            resolveHomeBucketItems(bookmarkKey, feed, overrides).map { it.id },
        )
    }

    @Test
    fun `ranking modes per category exclude R18 when disabled`() {
        val illustSafe = RankingMode.modesFor(SearchCategory.ILLUST, includeR18 = false)
        assertTrue(RankingMode.MALE in illustSafe)
        assertTrue(RankingMode.ORIGINAL in illustSafe)
        assertFalse(illustSafe.any { it.isR18 })

        val mangaR18 = RankingMode.modesFor(SearchCategory.MANGA, includeR18 = true)
        assertTrue(RankingMode.DAILY_R18 in mangaR18)
        assertFalse(RankingMode.ORIGINAL in mangaR18)

        val novelSafe = RankingMode.modesFor(SearchCategory.NOVEL, includeR18 = false)
        assertTrue(RankingMode.MALE in novelSafe)
        assertTrue(RankingMode.AI in novelSafe)
        assertFalse(RankingMode.MONTHLY in novelSafe)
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
