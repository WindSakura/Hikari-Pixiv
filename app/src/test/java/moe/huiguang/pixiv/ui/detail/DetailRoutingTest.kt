package moe.huiguang.pixiv.ui.detail

import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.nav.Route
import moe.huiguang.pixiv.nav.RouteCodec
import moe.huiguang.pixiv.ui.toRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailRoutingTest {

    @Test
    fun `detailKindFor distinguishes illust, manga, and novel`() {
        assertEquals("illust", detailKindFor(SearchCategory.ILLUST))
        assertEquals("manga", detailKindFor(SearchCategory.MANGA))
        assertEquals("novel", detailKindFor(SearchCategory.NOVEL))
    }

    @Test
    fun `history entries route manga illustType 1 separately from illust`() {
        val illustEntry = HistoryEntry(
            pid = "1001",
            kind = HistoryEntry.KIND_ILLUST,
            title = "Illust",
            thumbUrl = "",
            at = 1L,
            illustType = 0,
        )
        val mangaEntry = HistoryEntry(
            pid = "1002",
            kind = HistoryEntry.KIND_ILLUST,
            title = "Manga",
            thumbUrl = "",
            at = 2L,
            illustType = 1,
        )
        val novelEntry = HistoryEntry(
            pid = "1003",
            kind = HistoryEntry.KIND_NOVEL,
            title = "Novel",
            thumbUrl = "",
            at = 3L,
        )

        assertEquals(Route.Detail("illust", "1001"), illustEntry.toRoute())
        assertEquals(Route.Detail("manga", "1002"), mangaEntry.toRoute())
        assertEquals(Route.Detail("novel", "1003"), novelEntry.toRoute())
    }

    @Test
    fun `pixivision history entry routes to Pixivision screen`() {
        val entry = HistoryEntry(
            pid = "10888",
            kind = HistoryEntry.KIND_PIXIVISION,
            title = "Featured Art",
            thumbUrl = "https://i.pximg.net/feature.jpg",
            at = 4L,
            userName = "插画",
            illustType = -1,
        )
        assertEquals(Route.Pixivision("10888"), entry.toRoute())
    }

    @Test
    fun `manga detail and series routes survive codec round trip`() {
        val detail = Route.Detail("manga", "889900")
        val series = Route.Series("manga", "4455", "889900")
        assertEquals(detail, RouteCodec.decode(RouteCodec.encode(detail)))
        assertEquals(series, RouteCodec.decode(RouteCodec.encode(series)))
    }
}
