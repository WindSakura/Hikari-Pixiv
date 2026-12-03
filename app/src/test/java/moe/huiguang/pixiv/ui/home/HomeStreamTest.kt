package moe.huiguang.pixiv.ui.home

import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import org.junit.Assert.assertEquals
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
}
