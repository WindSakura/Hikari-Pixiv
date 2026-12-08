package moe.huiguang.pixiv.design.components

import moe.huiguang.pixiv.data.model.BookmarkItem
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.store.ImageQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkCardTest {

    @Test
    fun `downgradeWaterfallThumbUrl lowers heavy CDN presets and keeps compact or original suffixes intact`() {
        assertEquals(
            "https://i.pximg.net/c/240x480/img-master/img/301_p0_master1200.jpg",
            downgradeWaterfallThumbUrl("https://i.pximg.net/c/480x960/img-master/img/301_p0_master1200.jpg"),
        )
        assertEquals(
            "https://i.pximg.net/c/360x360_70/img-master/img/tag.jpg",
            downgradeWaterfallThumbUrl("https://i.pximg.net/c/540x540_70/img-master/img/tag.jpg"),
        )
        assertEquals(
            "https://i.pximg.net/c/360x360_70/custom-thumb/img/401_p0_custom1200.jpg",
            downgradeWaterfallThumbUrl("https://i.pximg.net/c/600x600/custom-thumb/img/401_p0_custom1200.jpg"),
        )
        assertEquals(
            "https://i.pximg.net/c/250x250_80_a2/img-master/img/200_p0_square1200.jpg",
            downgradeWaterfallThumbUrl("https://i.pximg.net/c/250x250_80_a2/img-master/img/200_p0_square1200.jpg"),
        )
    }

    @Test
    fun `resolveWaterfallThumbUrl and resolveListThumbUrl select quality presets`() {
        val thumb = "https://i.pximg.net/c/540x540_70/img-master/img/10_p0_square1200.jpg"
        val full = "https://i.pximg.net/img-master/img/10_p0_master1200.jpg"
        assertEquals(
            "https://i.pximg.net/c/360x360_70/img-master/img/10_p0_square1200.jpg",
            resolveWaterfallThumbUrl(thumb, full, ImageQuality.LOW),
        )
        assertEquals(thumb, resolveWaterfallThumbUrl(thumb, full, ImageQuality.MEDIUM))
        assertEquals(full, resolveWaterfallThumbUrl(thumb, full, ImageQuality.HIGH))
        assertEquals(full, resolveWaterfallThumbUrl(thumb, full, ImageQuality.ORIGINAL))

        assertEquals(
            "https://i.pximg.net/c/360x360_70/img-master/img/10_p0_square1200.jpg",
            resolveListThumbUrl(thumb, ImageQuality.LOW),
        )
        assertEquals(thumb, resolveListThumbUrl(thumb, ImageQuality.MEDIUM))
        assertEquals(full, resolveListThumbUrl(thumb, ImageQuality.HIGH))
        assertEquals(1080, waterfallMaxDecodeSizePx(ImageQuality.ORIGINAL))
        assertEquals(720, listMaxDecodeSizePx(ImageQuality.ORIGINAL))
    }

    @Test
    fun `resolveDetailImageUrl maps low medium high and original presets with multi-page helper`() {
        val thumb = "https://i.pximg.net/c/250x250_80_a2/img-master/img/10_p0_square1200.jpg"
        val small = "https://i.pximg.net/c/540x540_70/img-master/img/10_p0_master1200.jpg"
        val regular = "https://i.pximg.net/img-master/img/10_p0_master1200.jpg"
        val original = "https://i.pximg.net/img-original/img/10_p0.png"
        assertEquals(
            "https://i.pximg.net/c/360x360_70/img-master/img/10_p0_master1200.jpg",
            resolveDetailImageUrl(small, regular, original, ImageQuality.LOW, thumb),
        )
        assertEquals(small, resolveDetailImageUrl(small, regular, original, ImageQuality.MEDIUM, thumb))
        assertEquals(small, resolveDetailImageUrl("", regular, original, ImageQuality.MEDIUM, thumb))
        assertEquals(regular, resolveDetailImageUrl(small, regular, original, ImageQuality.HIGH, thumb))
        assertEquals(original, resolveDetailImageUrl(small, regular, original, ImageQuality.ORIGINAL, thumb))
        assertEquals(
            "https://i.pximg.net/img-original/img/10_p2.png",
            deriveMultiPageUrl(original, 2),
        )
    }

    @Test
    fun `buildWorkTagChips prepends colored R-18G R-18 AI pills and deduplicates existing tags`() {
        val chips = buildWorkTagChips(
            xRestrict = 2,
            aiType = 2,
            tags = listOf("R-18G", "オリジナル", "AI生成", "女の子"),
        )
        assertEquals(listOf("R-18G", "AI生成", "オリジナル", "女の子"), chips.map { it.label })
        assertEquals(
            listOf(
                moe.huiguang.pixiv.data.store.ContentBadgeKind.R18G,
                moe.huiguang.pixiv.data.store.ContentBadgeKind.AI,
                null,
                null,
            ),
            chips.map { it.badgeKind },
        )

        val r18NoTags = buildWorkTagChips(xRestrict = 1, aiType = 0, tags = emptyList())
        assertEquals(listOf("R-18"), r18NoTags.map { it.label })
        assertEquals(listOf(moe.huiguang.pixiv.data.store.ContentBadgeKind.R18), r18NoTags.map { it.badgeKind })

        val procUri = proceduralArtworkUri(3)
        assertEquals(procUri, resolveWaterfallThumbUrl(procUri, procUri, ImageQuality.LOW))
        assertEquals(procUri, resolveListThumbUrl(procUri, ImageQuality.HIGH))
        assertEquals(procUri, resolveDetailImageUrl(procUri, procUri, procUri, ImageQuality.ORIGINAL))
    }

    @Test
    fun `buildWorkTagChips marks blocked tags orange using contentTagColors`() {
        val chips = buildWorkTagChips(
            xRestrict = 1,
            aiType = 0,
            tags = listOf("オリジナル", "女の子", "R-18"),
            blockedTags = setOf("女の子"),
        )
        assertEquals(listOf("R-18", "オリジナル", "女の子"), chips.map { it.label })
        assertEquals(
            listOf(
                moe.huiguang.pixiv.data.store.ContentBadgeKind.R18,
                null,
                moe.huiguang.pixiv.data.store.ContentBadgeKind.BLOCKED,
            ),
            chips.map { it.badgeKind },
        )

        val (lightBg, lightFg) = contentTagColors(moe.huiguang.pixiv.data.store.ContentBadgeKind.BLOCKED, dark = false)
        val (darkBg, darkFg) = contentTagColors(moe.huiguang.pixiv.data.store.ContentBadgeKind.BLOCKED, dark = true)
        assertTrue(lightBg.red > lightBg.blue && lightFg.red > lightFg.blue)
        assertTrue(darkBg.red > darkBg.blue && darkFg.red > darkFg.blue)
    }

    @Test
    fun `resolveCardLiked and toFavoriteEntry honor session overrides and bookmark mapping`() {
        val illust = SearchItem(
            id = "101",
            category = SearchCategory.ILLUST,
            title = "Illust",
            thumbUrl = "thumb",
            fullUrl = "full",
            userId = "u1",
            userName = "Author",
            xRestrict = 0,
            width = 100,
            height = 100,
            pageCount = 1,
            textCount = 0,
            tags = emptyList(),
            seriesTitle = null,
            isBookmarked = false,
        )
        assertFalse(resolveCardLiked(illust, emptyMap(), emptyMap()))
        assertTrue(resolveCardLiked(illust, mapOf("101" to true), emptyMap()))
        assertFalse(resolveCardLiked(illust.copy(isBookmarked = true), mapOf("101" to false), emptyMap()))

        val novel = illust.copy(id = "202", category = SearchCategory.NOVEL, isBookmarked = true)
        assertTrue(resolveCardLiked(novel, emptyMap(), emptyMap()))
        assertFalse(resolveCardLiked(novel, emptyMap(), mapOf("202" to false)))
        assertEquals(HistoryEntry.KIND_NOVEL, novel.toFavoriteEntry().kind)
        assertEquals(1, illust.copy(category = SearchCategory.MANGA).toFavoriteEntry().illustType)

        val bm = BookmarkItem(
            id = "303",
            kind = HistoryEntry.KIND_ILLUST,
            title = "BM",
            thumbUrl = "t",
            userName = "u",
            pageCount = 1,
            textCount = 0,
            isAdult = false,
            bookmarkId = "bm_303",
        )
        assertTrue(bm.toSearchItem().isBookmarked)
        assertFalse(bm.copy(bookmarkId = "").toSearchItem().isBookmarked)
    }

    @Test
    fun `computeFooterAvoidanceModes covers 1-line, 2-line, and 2D 3-plus-line Y overlap`() {
        val wAvoid = 200
        val btnClearance = 60
        val bottomPad = 4

        // 1 line fitting within wAvoid -> full width
        assertEquals(
            listOf(CardBlockAvoidMode.FULL_WIDTH),
            computeFooterAvoidanceModes(
                metrics = listOf(CardFullBlockMetric(lineCount = 1, heightPx = 40, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0)),
                lastLineWidthPx = 180f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
        // 1 line overflowing wAvoid -> wrap/avoid
        assertEquals(
            listOf(CardBlockAvoidMode.AVOID_WHOLE),
            computeFooterAvoidanceModes(
                metrics = listOf(CardFullBlockMetric(lineCount = 1, heightPx = 40, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0)),
                lastLineWidthPx = 240f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
        // 2 lines with room on line 2 -> keep both full width
        assertEquals(
            listOf(CardBlockAvoidMode.FULL_WIDTH, CardBlockAvoidMode.FULL_WIDTH),
            computeFooterAvoidanceModes(
                metrics = listOf(
                    CardFullBlockMetric(lineCount = 1, heightPx = 40, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0),
                    CardFullBlockMetric(lineCount = 1, heightPx = 32, line0BottomPx = 32, topPadPx = 4, bottomPadPx = 4),
                ),
                lastLineWidthPx = 150f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
        // 2 lines without room on line 2 -> keep line 1 full width, avoid block 2
        assertEquals(
            listOf(CardBlockAvoidMode.FULL_WIDTH, CardBlockAvoidMode.AVOID_WHOLE),
            computeFooterAvoidanceModes(
                metrics = listOf(
                    CardFullBlockMetric(lineCount = 1, heightPx = 40, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0),
                    CardFullBlockMetric(lineCount = 1, heightPx = 32, line0BottomPx = 32, topPadPx = 4, bottomPadPx = 4),
                ),
                lastLineWidthPx = 250f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
        // 2-line title alone overflowing wAvoid on line 2 -> split second line
        assertEquals(
            listOf(CardBlockAvoidMode.SPLIT_SECOND_LINE),
            computeFooterAvoidanceModes(
                metrics = listOf(CardFullBlockMetric(lineCount = 2, heightPx = 80, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0)),
                lastLineWidthPx = 240f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
        // 5-line novel card (Title 2 + Series 1 + Desc 2 + Author 1): upper blocks stay full width,
        // Desc line 1 straddles avoidStartY -> split, Author -> avoid whole
        assertEquals(
            listOf(
                CardBlockAvoidMode.FULL_WIDTH,
                CardBlockAvoidMode.FULL_WIDTH,
                CardBlockAvoidMode.SPLIT_SECOND_LINE,
                CardBlockAvoidMode.AVOID_WHOLE,
            ),
            computeFooterAvoidanceModes(
                metrics = listOf(
                    CardFullBlockMetric(lineCount = 2, heightPx = 80, line0BottomPx = 40, topPadPx = 0, bottomPadPx = 0),
                    CardFullBlockMetric(lineCount = 1, heightPx = 32, line0BottomPx = 32, topPadPx = 2, bottomPadPx = 2),
                    CardFullBlockMetric(lineCount = 2, heightPx = 64, line0BottomPx = 32, topPadPx = 4, bottomPadPx = 4),
                    CardFullBlockMetric(lineCount = 1, heightPx = 32, line0BottomPx = 32, topPadPx = 4, bottomPadPx = 4),
                ),
                lastLineWidthPx = 120f,
                wAvoidPx = wAvoid,
                btnClearancePx = btnClearance,
                bottomPadPx = bottomPad,
            ),
        )
    }
}
