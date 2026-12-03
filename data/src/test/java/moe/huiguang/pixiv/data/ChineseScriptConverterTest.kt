package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.model.NovelBlock
import moe.huiguang.pixiv.data.model.NovelBlocks
import moe.huiguang.pixiv.data.store.ChineseScriptMode
import moe.huiguang.pixiv.data.text.ChineseScriptConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ChineseScriptConverterTest {

    @Test
    fun `original mode returns input unchanged`() {
        val text = "简体与繁體共存：头发、发现、皇后。"
        assertSame(text, ChineseScriptConverter.convert(text, ChineseScriptMode.ORIGINAL))

        val blocks = NovelBlocks.build("[chapter:第一章 发现]\n他的头发变白了。", emptyMap())
        assertSame(blocks, ChineseScriptConverter.convertBlocks(blocks, ChineseScriptMode.ORIGINAL))
    }

    @Test
    fun `simplified to traditional handles disambiguated phrases and single chars`() {
        val input = "皇后的头发后面发现了一个秘密，这里面写着关于简体和繁体的说明。"
        val converted = ChineseScriptConverter.convert(input, ChineseScriptMode.TRADITIONAL)
        assertEquals("皇后的頭髮後面發現了一個秘密，這裡面寫著關於簡體和繁體的說明。", converted)
    }

    @Test
    fun `traditional to simplified converts common traditional phrases and ruby spans`() {
        val blocks = NovelBlocks.build(
            "[chapter:第壹章 目錄書籤]\n[[rb:頭髮 > とうはつ]]與皇后的[b:發現]。",
            emptyMap(),
        )
        val simplified = ChineseScriptConverter.convertBlocks(blocks, ChineseScriptMode.SIMPLIFIED)
        assertEquals("第壹章 目录书签", (simplified[0] as NovelBlock.Chapter).title)
        val p = simplified[1] as NovelBlock.Paragraph
        assertEquals("头发（とうはつ）与皇后的发现。", p.text)
    }
}
