package moe.huiguang.pixiv.design.components

import moe.huiguang.pixiv.data.store.ImageQuality
import org.junit.Assert.assertEquals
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
}
