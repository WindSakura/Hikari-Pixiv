package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.model.NovelBlock
import moe.huiguang.pixiv.data.model.NovelBlocks
import moe.huiguang.pixiv.data.model.NovelChapterEntry
import moe.huiguang.pixiv.data.model.NovelImage
import moe.huiguang.pixiv.data.model.NovelSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelBlocksTest {

    private val images = mapOf(
        "555" to NovelImage("555", "https://i.pximg.net/480.jpg", "https://i.pximg.net/1200.jpg"),
    )

    @Test
    fun `blank lines are dropped and paragraphs kept in order`() {
        val blocks = NovelBlocks.build("一行目\n\n二行目\n   \n三行目", emptyMap())
        assertEquals(3, blocks.size)
        assertEquals("一行目", (blocks[0] as NovelBlock.Paragraph).text)
        assertTrue(blocks.all { it is NovelBlock.Paragraph && it.first })
    }

    @Test
    fun `image marker becomes an image block`() {
        val blocks = NovelBlocks.build("前\n[uploadedimage:555]\n後", images)
        assertEquals(3, blocks.size)
        val image = blocks[1] as NovelBlock.Image
        assertEquals("555", image.imageId)
        assertEquals("https://i.pximg.net/480.jpg", image.image?.displayUrl)
    }

    @Test
    fun `unknown image id keeps an empty block so the reader can report it`() {
        val blocks = NovelBlocks.build("[uploadedimage:999]", images)
        val image = blocks.single() as NovelBlock.Image
        assertEquals("999", image.imageId)
        assertEquals(null, image.image)
    }

    @Test
    fun `long paragraph is chunked and only the first chunk is indented`() {
        val long = "あ".repeat(2_500)
        val blocks = NovelBlocks.build(long, emptyMap(), chunkSize = 1_000)
        assertEquals(3, blocks.size)
        val chunks = blocks.map { it as NovelBlock.Paragraph }
        assertEquals(listOf(true, false, false), chunks.map { it.first })
        assertEquals(2_500, chunks.sumOf { it.text.length })
    }

    @Test
    fun `crlf is tolerated`() {
        val blocks = NovelBlocks.build("一行目\r\n二行目\r\n", emptyMap())
        assertEquals(listOf("一行目", "二行目"), blocks.map { (it as NovelBlock.Paragraph).text })
    }

    @Test
    fun `plain text export drops image markers`() {
        val blocks = NovelBlocks.build("前\n[uploadedimage:555]\n後", images)
        assertEquals("前\n\n後", NovelBlocks.toPlainText(blocks))
    }

    @Test
    fun `empty body yields no blocks`() {
        assertTrue(NovelBlocks.build("", images).isEmpty())
    }

    @Test
    fun `chapter newpage pixivimage and ruby markers are parsed`() {
        val body = "[chapter:第一章 序幕]\n[[rb:彼方 > かなた]]へ[[jumpuri:参考 > https://pixiv.net]]\n[newpage]\n前文[pixivimage:555]后文"
        val blocks = NovelBlocks.build(body, images)
        assertEquals(6, blocks.size)
        assertEquals(NovelBlock.Chapter("第一章 序幕"), blocks[0])
        assertEquals("彼方（かなた）へ参考", (blocks[1] as NovelBlock.Paragraph).text)
        assertEquals(NovelBlock.PageBreak, blocks[2])
        assertEquals("前文", (blocks[3] as NovelBlock.Paragraph).text)
        assertEquals("555", (blocks[4] as NovelBlock.Image).imageId)
        assertEquals("后文", (blocks[5] as NovelBlock.Paragraph).text)
    }

    @Test
    fun `rich inline tags ruby emphasis bold italic jump and jumpuri are parsed cleanly`() {
        val body = listOf(
            "[[rb:彼方 > かなた]]と｜夜空《よぞら》",
            "[[emphasismark:重要 > ・]]と《《強調》》",
            "[b:太字]と[i:斜体]",
            "[jump:2]と[[jumpuri:次話へ > https://www.pixiv.net/novel/show.php?id=99]]",
            "[newpage]",
            "[pixivimage:12345678-3]",
        ).joinToString("\n")
        val blocks = NovelBlocks.build(body, emptyMap())

        val line1 = blocks[0] as NovelBlock.Paragraph
        assertEquals(
            listOf(
                NovelSpan.Ruby("彼方", "かなた"),
                NovelSpan.Text("と"),
                NovelSpan.Ruby("夜空", "よぞら"),
            ),
            line1.spans,
        )

        val line2 = blocks[1] as NovelBlock.Paragraph
        assertEquals(
            listOf(
                NovelSpan.EmphasisMark("重要", "・"),
                NovelSpan.Text("と"),
                NovelSpan.EmphasisMark("強調", "﹅"),
            ),
            line2.spans,
        )

        val line3 = blocks[2] as NovelBlock.Paragraph
        assertEquals(
            listOf(
                NovelSpan.Text("太字", bold = true),
                NovelSpan.Text("と"),
                NovelSpan.Text("斜体", italic = true),
            ),
            line3.spans,
        )

        val line4 = blocks[3] as NovelBlock.Paragraph
        assertEquals(
            listOf(
                NovelSpan.JumpPage(2),
                NovelSpan.Text("と"),
                NovelSpan.JumpUri("次話へ", "https://www.pixiv.net/novel/show.php?id=99"),
            ),
            line4.spans,
        )

        assertEquals(NovelBlock.PageBreak, blocks[4])
        assertEquals(5, NovelBlocks.blockIndexForSectionPage(blocks, 2))
        assertNull(NovelBlocks.blockIndexForSectionPage(blocks, 3))

        val img = blocks[5] as NovelBlock.Image
        assertEquals("12345678-3", img.imageId)
        assertEquals("12345678", img.pixivIllustId)
        assertEquals(3, img.pixivPage)
    }

    @Test
    fun `stream of consciousness leading whitespace is preserved without breaking plain auto-indent`() {
        val consciousBody = listOf(
            "　はっきり",
            "　　　　　　　　　　　聞こえる……。",
            "「恐怖、反発……」",
            "　でも　よくわからない……。",
        ).joinToString("\n")
        val consciousBlocks = NovelBlocks.build(consciousBody, emptyMap())
        assertTrue(NovelBlocks.hasExplicitAuthorIndentation(consciousBlocks))

        val p0 = consciousBlocks[0] as NovelBlock.Paragraph
        val p1 = consciousBlocks[1] as NovelBlock.Paragraph
        val p2 = consciousBlocks[2] as NovelBlock.Paragraph
        assertEquals("　", p0.leadingWhitespace)
        assertEquals("はっきり", p0.text)
        assertEquals("　".repeat(11), p1.leadingWhitespace)
        assertEquals("　".repeat(11), NovelBlocks.resolveIndentPrefix(p1, indentSetting = true, hasExplicitAuthorIndent = true))
        // Dialogue flush-left line in an author-indented work stays at col 0
        assertEquals("", NovelBlocks.resolveIndentPrefix(p2, indentSetting = true, hasExplicitAuthorIndent = true))

        // Plain unindented novel keeps normal auto-indent toggle behavior
        val plainBlocks = NovelBlocks.build("第一段\n第二段", emptyMap())
        assertFalse(NovelBlocks.hasExplicitAuthorIndentation(plainBlocks))
        val plainP0 = plainBlocks[0] as NovelBlock.Paragraph
        assertEquals("\u3000\u3000", NovelBlocks.resolveIndentPrefix(plainP0, indentSetting = true, hasExplicitAuthorIndent = false))
        assertEquals("", NovelBlocks.resolveIndentPrefix(plainP0, indentSetting = false, hasExplicitAuthorIndent = false))
    }

    @Test
    fun `plain text fast path preserves unmatched brackets while markup still parses`() {
        val plainSpans = NovelBlocks.parseInlineSpans("今日は [普通] と 【括弧】 のみの会話です")
        assertEquals(listOf(NovelSpan.Text("今日は [普通] と 【括弧】 のみの会話です")), plainSpans)

        val richSpans = NovelBlocks.parseInlineSpans("[[rb:漢字 > かんじ]]と《《重要》》と[b:太字]")
        assertEquals(
            listOf(
                NovelSpan.Ruby("漢字", "かんじ"),
                NovelSpan.Text("と"),
                NovelSpan.EmphasisMark("重要", "﹅"),
                NovelSpan.Text("と"),
                NovelSpan.Text("太字", bold = true),
            ),
            richSpans,
        )
    }

    @Test
    fun `resolveChapters adds prologue only when substantive content precedes first chapter`() {
        val withPrologue = NovelBlocks.build(
            "[newpage]\n  \n序言正文第一句。\n[chapter:第一章 启程]\n正文章节。",
            emptyMap(),
        )
        assertEquals(
            listOf(
                NovelChapterEntry(blockIndex = 0, title = "序章", isPrologue = true),
                NovelChapterEntry(blockIndex = 2, title = "第一章 启程"),
            ),
            NovelBlocks.resolveChapters(withPrologue, prologueLabel = "序章"),
        )

        val onlyPageBreakBeforeChapter = NovelBlocks.build(
            "[newpage]\n[chapter:第一章 启程]\n正文章节。",
            emptyMap(),
        )
        assertEquals(
            listOf(NovelChapterEntry(blockIndex = 1, title = "第一章 启程")),
            NovelBlocks.resolveChapters(onlyPageBreakBeforeChapter, prologueLabel = "序章"),
        )
    }

    @Test
    fun `resolveChapters falls back to plain-text headings when enabled and ignores dialogue`() {
        val raw = listOf(
            "引子段落",
            "第一章 初遇",
            "「第二章 开始吧。」她说道。",
            "第二章   极品美母",
            "正文内容，提到了关键词。",
        ).joinToString("\n")
        val blocks = NovelBlocks.build(raw, emptyMap())

        val resolved = NovelBlocks.resolveChapters(blocks, prologueLabel = "序章", enablePlainHeadingFallback = true)
        assertEquals(
            listOf(
                NovelChapterEntry(blockIndex = 0, title = "序章", isPrologue = true),
                NovelChapterEntry(blockIndex = 1, title = "第一章 初遇"),
                NovelChapterEntry(blockIndex = 3, title = "第二章   极品美母"),
            ),
            resolved,
        )

        assertTrue(NovelBlocks.resolveChapters(blocks, prologueLabel = "序章", enablePlainHeadingFallback = false).isEmpty())
    }

    @Test
    fun `search finds case-insensitive matches across chapters and paragraphs with snippets`() {
        val blocks = NovelBlocks.build(
            "[chapter:Night Signal]\nFirst alpha line.\nSecond ALPHA and alpha echo.",
            emptyMap(),
        )
        val hits = NovelBlocks.search(blocks, "alpha")
        assertEquals(3, hits.size)
        assertEquals(1, hits[0].blockIndex)
        assertEquals(6, hits[0].start)
        assertEquals(11, hits[0].end)
        assertEquals(2, hits[1].blockIndex)
        assertEquals(2, hits[2].blockIndex)
        assertTrue(NovelBlocks.search(blocks, "   ").isEmpty())
    }
}
