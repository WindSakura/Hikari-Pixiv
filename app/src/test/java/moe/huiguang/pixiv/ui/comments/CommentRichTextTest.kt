package moe.huiguang.pixiv.ui.comments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentRichTextTest {
    private val map = mapOf(
        "(normal)" to "https://s.pximg.net/common/images/emoji/101.png",
        "(surprise)" to "https://s.pximg.net/common/images/emoji/102.png",
    )

    @Test fun `parses known official emoji slugs while preserving unknown parentheses`() {
        val segments = parseCommentSegments("你好(normal)世界(unknown)(surprise)!", map)
        assertEquals(
            listOf(
                CommentTextSegment.Plain("你好"),
                CommentTextSegment.Emoji("(normal)", "https://s.pximg.net/common/images/emoji/101.png"),
                CommentTextSegment.Plain("世界(unknown)"),
                CommentTextSegment.Emoji("(surprise)", "https://s.pximg.net/common/images/emoji/102.png"),
                CommentTextSegment.Plain("!"),
            ),
            segments,
        )
    }

    @Test fun `handles unclosed or nested parentheses without skipping inner valid emoji`() {
        val segments = parseCommentSegments("测试((normal)文本(", map)
        assertEquals(
            listOf(
                CommentTextSegment.Plain("测试("),
                CommentTextSegment.Emoji("(normal)", "https://s.pximg.net/common/images/emoji/101.png"),
                CommentTextSegment.Plain("文本("),
            ),
            segments,
        )
    }

    @Test fun `computes transformed offsets and atomic backspace cleanup range for inline composer emojis`() {
        val text = "Hi (normal)+(surprise)!"
        val matches = findEmojiMatches(text, map)
        assertEquals(2, matches.size)
        assertEquals(3, matches[0].transformedOffset)
        // "Hi "(3) + placeholder(1) + "+"(1) = 5
        assertEquals(5, matches[1].transformedOffset)

        // Deleting trailing ')' at index 10 of "(normal)" clears remaining "(normal" in [3..9]
        val cleanup = emojiBackspaceCleanupRange(text, deletedStart = 10, deletedEnd = 11, emojiMap = map)
        assertEquals(3 until 10, cleanup)
        // Deleting plain text outside any emoji returns null
        assertNull(emojiBackspaceCleanupRange(text, deletedStart = 22, deletedEnd = 23, emojiMap = map))
    }
}
