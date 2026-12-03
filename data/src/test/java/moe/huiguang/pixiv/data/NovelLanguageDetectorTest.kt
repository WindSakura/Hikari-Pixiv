package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.text.NovelLanguage
import moe.huiguang.pixiv.data.text.NovelLanguageDetector
import org.junit.Assert.assertEquals
import org.junit.Test

class NovelLanguageDetectorTest {

    @Test
    fun `detects japanese prose and overrides chinese text mislabeled as ja`() {
        assertEquals(
            NovelLanguage.JAPANESE,
            NovelLanguageDetector.detect(
                apiLanguage = "ja",
                title = "夏の記憶",
                content = "それはとても静かな午後だった。窓の外で蝉の声が聞こえる。",
            ),
        )
        assertEquals(
            NovelLanguage.CHINESE,
            NovelLanguageDetector.detect(
                apiLanguage = "ja",
                title = "第一章 初遇",
                content = "周末的午后，微风从窗外吹进客厅里。",
            ),
        )
    }

    @Test
    fun `detects non-cjk novels as other`() {
        assertEquals(
            NovelLanguage.OTHER,
            NovelLanguageDetector.detect(
                apiLanguage = "en",
                title = "Midnight Harbor",
                content = "The rain tapped softly against the lantern glass as the ship departed.",
            ),
        )
    }
}
