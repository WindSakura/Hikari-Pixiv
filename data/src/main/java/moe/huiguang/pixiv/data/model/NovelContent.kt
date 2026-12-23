/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

/**
 * Inline formatting runs inside a [NovelBlock.Paragraph].
 *
 * Pixiv novel markup is non-nesting and single-line inside each tag:
 * - `[[rb:Base > Ruby]]` and Aozora-style `｜Base《Ruby》`
 * - `[[emphasismark:Text > Mark]]` and `《《Text》》`
 * - `[b:Bold]` / `[i:Italic]`
 * - `[jump:Page]` (1-based `[newpage]` section jump)
 * - `[[jumpuri:Label > https://...]]`
 */
sealed interface NovelSpan {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : NovelSpan

    data class Ruby(
        val base: String,
        val ruby: String,
    ) : NovelSpan

    data class EmphasisMark(
        val text: String,
        val mark: String = DEFAULT_EMPHASIS_MARK,
    ) : NovelSpan

    data class JumpPage(
        val page: Int,
    ) : NovelSpan

    data class JumpUri(
        val label: String,
        val url: String,
    ) : NovelSpan

    companion object {
        const val DEFAULT_EMPHASIS_MARK = "﹅"
    }
}

/**
 * One renderable unit of a novel body.
 */
sealed interface NovelBlock {

    /** A `[chapter:Title]` section heading. */
    data class Chapter(val title: String) : NovelBlock

    /**
     * One text paragraph (or chunk of an ultra-long paragraph).
     *
     * [leadingWhitespace] preserves author-authored horizontal spacing (e.g. staggered
     * stream-of-consciousness indentation used by some novels) so it is never
     * flattened to uniform 2-em indents or zeroed out.
     */
    data class Paragraph(
        val text: String,
        val first: Boolean,
        val leadingWhitespace: String = "",
        val spans: List<NovelSpan> = if (text.isEmpty()) emptyList() else listOf(NovelSpan.Text(text)),
    ) : NovelBlock

    /**
     * An embedded `[uploadedimage:ID]` or `[pixivimage:ID(-PAGE)]` illustration.
     * For `[pixivimage:...]` references not pre-populated in `NovelDetail.embeddedImages`,
     * [pixivIllustId] and 1-based [pixivPage] allow lazy resolution via `illustPages`.
     */
    data class Image(
        val imageId: String,
        val image: NovelImage?,
        val pixivIllustId: String? = null,
        val pixivPage: Int = 1,
    ) : NovelBlock

    /** A `[newpage]` separator between sections. */
    data object PageBreak : NovelBlock
}

/** A resolved chapter entry for the reader table of contents. */
data class NovelChapterEntry(
    val blockIndex: Int,
    val title: String,
    val isPrologue: Boolean = false,
)

/** A plain-text search match inside a novel's blocks. */
data class NovelSearchHit(
    val blockIndex: Int,
    val start: Int,
    val end: Int,
    val snippet: String,
)

object NovelBlocks {

    private val imageMarker = Regex("""\[(uploadedimage|pixivimage):(\d+)(?:-(\d+))?]""")
    private val chapterMarker = Regex("""^\[chapter:(.+)]$""")
    private val newPageMarker = Regex("""^\[newpage]$""")

    private val rubyMarker = Regex("""\[\[rb:([^>\r\n\]]+?)\s*>\s*([^\r\n\]]+?)]]""")
    private val emphasisMarker = Regex("""\[\[emphasismark:([^>\r\n\]]+?)(?:\s*>\s*([^\r\n\]]+?))?]]""")
    private val jumpUriMarker = Regex("""\[\[jumpuri:([^>\r\n\]]+?)\s*>\s*(https?://[^\r\n\]]+?)]]""", RegexOption.IGNORE_CASE)
    private val jumpPageMarker = Regex("""\[jump:(\d+)]""")
    private val boldMarker = Regex("""\[b:([^\r\n\]]+?)]""")
    private val italicMarker = Regex("""\[i:([^\r\n\]]+?)]""")
    private val shorthandEmphasisMarker = Regex("""《《([^\r\n《》]+?)》》""")
    private val shorthandRubyMarker = Regex("""[｜|]([^\r\n｜|《》]+?)《([^\r\n《》]+?)》""")

    private enum class InlineTokenKind(val priority: Int) {
        RUBY(0),
        EMPHASIS(0),
        JUMP_URI(0),
        SHORTHAND_EMPHASIS(1),
        SHORTHAND_RUBY(2),
        JUMP_PAGE(3),
        BOLD(4),
        ITALIC(4),
    }

    /**
     * @param chunkSize long paragraphs are cut so the reader never lays out a
     *   10 000-character paragraph in one go (that was the old jank source).
     */
    fun build(
        content: String,
        images: Map<String, NovelImage>,
        chunkSize: Int = 1000,
    ): List<NovelBlock> {
        if (content.isEmpty()) return emptyList()
        val blocks = ArrayList<NovelBlock>()
        content.split('\n').forEach { rawLine ->
            val noCr = rawLine.trimEnd('\r')
            val leadingCount = countLeadingWhitespace(noCr)
            val bodyAfterLead = noCr.substring(leadingCount).trimEnd()
            if (bodyAfterLead.isEmpty()) return@forEach

            if (newPageMarker.matches(bodyAfterLead)) {
                blocks += NovelBlock.PageBreak
                return@forEach
            }

            chapterMarker.matchEntire(bodyAfterLead)?.let { match ->
                val title = match.groupValues[1].trim()
                if (title.isNotEmpty()) blocks += NovelBlock.Chapter(title)
                return@forEach
            }

            val leadingWhitespace = normalizeLeadingWhitespace(noCr.substring(0, leadingCount))
            val matches = imageMarker.findAll(bodyAfterLead).toList()
            if (matches.isEmpty()) {
                appendParagraph(blocks, leadingWhitespace, parseInlineSpans(bodyAfterLead), chunkSize)
                return@forEach
            }

            var cursor = 0
            var usedLeading = false
            matches.forEach { match ->
                if (match.range.first > cursor) {
                    val before = bodyAfterLead.substring(cursor, match.range.first).trimEnd()
                    if (before.isNotEmpty()) {
                        val lead = if (!usedLeading) leadingWhitespace else ""
                        usedLeading = true
                        appendParagraph(blocks, lead, parseInlineSpans(before), chunkSize)
                    }
                }
                val kind = match.groupValues[1]
                val targetId = match.groupValues[2]
                val pageStr = match.groupValues[3]
                if (kind == "pixivimage") {
                    val page = (pageStr.toIntOrNull() ?: 1).coerceAtLeast(1)
                    val key = if (pageStr.isNotEmpty()) "$targetId-$page" else targetId
                    val resolved = images[key] ?: if (page == 1) images[targetId] else null
                    blocks += NovelBlock.Image(
                        imageId = key,
                        image = resolved,
                        pixivIllustId = targetId,
                        pixivPage = page,
                    )
                } else {
                    blocks += NovelBlock.Image(imageId = targetId, image = images[targetId])
                }
                cursor = match.range.last + 1
            }
            if (cursor < bodyAfterLead.length) {
                val tail = bodyAfterLead.substring(cursor).trimEnd()
                if (tail.isNotEmpty()) {
                    val lead = if (!usedLeading) leadingWhitespace else ""
                    appendParagraph(blocks, lead, parseInlineSpans(tail), chunkSize)
                }
            }
        }
        return blocks
    }

    /**
     * Detects whether this novel intentionally controls its own horizontal indentation
     * (either staggered stream-of-consciousness indentation with >= 3 full-width spaces,
     * or a notable fraction of paragraphs starting with explicit whitespace).
     */
    fun hasExplicitAuthorIndentation(blocks: List<NovelBlock>): Boolean {
        var totalFirst = 0
        var explicitFirst = 0
        var maxLeadingCols = 0
        blocks.forEach { block ->
            if (block is NovelBlock.Paragraph && block.first) {
                totalFirst++
                if (block.leadingWhitespace.isNotEmpty()) {
                    explicitFirst++
                    val cols = block.leadingWhitespace.sumOf { ch ->
                        when (ch) {
                            '\u3000' -> 2
                            '\t' -> 4
                            else -> 1
                        }
                    }
                    if (cols > maxLeadingCols) maxLeadingCols = cols
                }
            }
        }
        if (explicitFirst == 0) return false
        return maxLeadingCols >= 6 || (explicitFirst >= 3 && explicitFirst * 4 >= totalFirst)
    }

    /**
     * Computes the horizontal leading whitespace to render before a paragraph chunk.
     * Author-written indentation always takes precedence; auto-indent (`\u3000\u3000`)
     * only applies when enabled AND the work is not already author-indented.
     */
    fun resolveIndentPrefix(
        paragraph: NovelBlock.Paragraph,
        indentSetting: Boolean,
        hasExplicitAuthorIndent: Boolean,
    ): String = when {
        paragraph.leadingWhitespace.isNotEmpty() -> paragraph.leadingWhitespace
        paragraph.first && indentSetting && !hasExplicitAuthorIndent -> "\u3000\u3000"
        else -> ""
    }

    /**
     * Maps a 1-based Pixiv `[newpage]` page number used by `[jump:N]` to the starting
     * block index inside [blocks], or `null` if [sectionPage] is out of range.
     */
    fun blockIndexForSectionPage(blocks: List<NovelBlock>, sectionPage: Int): Int? {
        if (sectionPage <= 0 || blocks.isEmpty()) return null
        if (sectionPage == 1) return 0
        var breaks = 0
        blocks.forEachIndexed { index, block ->
            if (block is NovelBlock.PageBreak) {
                breaks++
                if (breaks == sectionPage - 1) {
                    val next = index + 1
                    return if (next <= blocks.lastIndex) next else index
                }
            }
        }
        return null
    }

    private fun mayContainInlineMarkup(segment: String): Boolean {
        for (i in 0 until segment.length) {
            when (segment[i]) {
                '[', '｜', '|', '《' -> return true
            }
        }
        return false
    }

    internal fun parseInlineSpans(segment: String): List<NovelSpan> {
        if (segment.isEmpty()) return emptyList()
        if (!mayContainInlineMarkup(segment)) {
            return listOf(NovelSpan.Text(segment))
        }
        val hasDoubleBracket = segment.contains("[[")
        val hasSingleBracket = segment.contains('[')
        val hasShorthandRuby = segment.contains('《') && (segment.contains('｜') || segment.contains('|'))
        val hasShorthandEmph = segment.contains("《《")
        val spans = ArrayList<NovelSpan>()
        var cursor = 0
        while (cursor < segment.length) {
            var bestKind: InlineTokenKind? = null
            var bestMatch: MatchResult? = null
            fun consider(kind: InlineTokenKind, regex: Regex) {
                val match = regex.find(segment, cursor) ?: return
                val cur = bestMatch
                if (cur == null ||
                    match.range.first < cur.range.first ||
                    (match.range.first == cur.range.first && kind.priority < bestKind!!.priority)
                ) {
                    bestKind = kind
                    bestMatch = match
                }
            }
            if (hasDoubleBracket) {
                consider(InlineTokenKind.RUBY, rubyMarker)
                consider(InlineTokenKind.EMPHASIS, emphasisMarker)
                consider(InlineTokenKind.JUMP_URI, jumpUriMarker)
            }
            if (hasShorthandEmph) consider(InlineTokenKind.SHORTHAND_EMPHASIS, shorthandEmphasisMarker)
            if (hasShorthandRuby) consider(InlineTokenKind.SHORTHAND_RUBY, shorthandRubyMarker)
            if (hasSingleBracket) {
                consider(InlineTokenKind.JUMP_PAGE, jumpPageMarker)
                consider(InlineTokenKind.BOLD, boldMarker)
                consider(InlineTokenKind.ITALIC, italicMarker)
            }
            val kind = bestKind
            val match = bestMatch
            if (kind == null || match == null) {
                spans += NovelSpan.Text(segment.substring(cursor))
                break
            }
            if (match.range.first > cursor) {
                spans += NovelSpan.Text(segment.substring(cursor, match.range.first))
            }
            when (kind) {
                InlineTokenKind.RUBY, InlineTokenKind.SHORTHAND_RUBY -> {
                    val base = match.groupValues[1].trim()
                    val ruby = match.groupValues[2].trim()
                    if (ruby.isEmpty() || ruby == base) {
                        if (base.isNotEmpty()) spans += NovelSpan.Text(base)
                    } else {
                        spans += NovelSpan.Ruby(base, ruby)
                    }
                }

                InlineTokenKind.EMPHASIS -> {
                    val body = match.groupValues[1]
                    val rawMark = match.groupValues[2].trim()
                    val mark = if (rawMark.isEmpty()) {
                        NovelSpan.DEFAULT_EMPHASIS_MARK
                    } else {
                        rawMark.substring(0, rawMark.offsetByCodePoints(0, 1))
                    }
                    if (body.isNotEmpty()) spans += NovelSpan.EmphasisMark(body, mark)
                }

                InlineTokenKind.SHORTHAND_EMPHASIS -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.EmphasisMark(body, NovelSpan.DEFAULT_EMPHASIS_MARK)
                }

                InlineTokenKind.JUMP_URI -> {
                    val label = match.groupValues[1].trim()
                    val url = match.groupValues[2].trim()
                    if (label.isNotEmpty()) spans += NovelSpan.JumpUri(label, url)
                }

                InlineTokenKind.JUMP_PAGE -> {
                    val page = match.groupValues[1].toIntOrNull()
                    if (page != null && page > 0) {
                        spans += NovelSpan.JumpPage(page)
                    } else {
                        spans += NovelSpan.Text(match.value)
                    }
                }

                InlineTokenKind.BOLD -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.Text(body, bold = true)
                }

                InlineTokenKind.ITALIC -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.Text(body, italic = true)
                }
            }
            cursor = match.range.last + 1
        }
        return spans
    }

    private fun appendParagraph(
        blocks: MutableList<NovelBlock>,
        leadingWhitespace: String,
        spans: List<NovelSpan>,
        chunkSize: Int,
    ) {
        if (spans.isEmpty()) return
        val fullPlain = spansPlainText(spans)
        if (fullPlain.isEmpty()) return

        if (fullPlain.length <= chunkSize) {
            blocks += NovelBlock.Paragraph(
                text = fullPlain,
                first = true,
                leadingWhitespace = leadingWhitespace,
                spans = spans,
            )
            return
        }

        // Split oversized paragraphs across chunkSize boundaries without tearing rich tags.
        var currentSpans = ArrayList<NovelSpan>()
        var currentLen = 0
        var first = true

        fun flush() {
            if (currentSpans.isEmpty()) return
            val plain = spansPlainText(currentSpans)
            if (plain.isNotEmpty()) {
                blocks += NovelBlock.Paragraph(
                    text = plain,
                    first = first,
                    leadingWhitespace = if (first) leadingWhitespace else "",
                    spans = currentSpans,
                )
                first = false
            }
            currentSpans = ArrayList()
            currentLen = 0
        }

        spans.forEach { span ->
            if (span is NovelSpan.Text) {
                var offset = 0
                while (offset < span.text.length) {
                    val room = (chunkSize - currentLen).coerceAtLeast(1)
                    val end = minOf(offset + room, span.text.length)
                    currentSpans += span.copy(text = span.text.substring(offset, end))
                    currentLen += (end - offset)
                    offset = end
                    if (currentLen >= chunkSize) flush()
                }
            } else {
                val len = spanPlainLength(span)
                if (currentLen > 0 && currentLen + len > chunkSize) {
                    flush()
                }
                currentSpans += span
                currentLen += len
                if (currentLen >= chunkSize) flush()
            }
        }
        flush()
    }

    private fun spanPlainText(span: NovelSpan): String = when (span) {
        is NovelSpan.Text -> span.text
        is NovelSpan.Ruby -> "${span.base}（${span.ruby}）"
        is NovelSpan.EmphasisMark -> span.text
        is NovelSpan.JumpPage -> ""
        is NovelSpan.JumpUri -> span.label
    }

    private fun spanPlainLength(span: NovelSpan): Int = when (span) {
        is NovelSpan.Text -> span.text.length
        is NovelSpan.Ruby -> span.base.length
        is NovelSpan.EmphasisMark -> span.text.length
        is NovelSpan.JumpPage -> 4
        is NovelSpan.JumpUri -> span.label.length
    }

    private fun spansPlainText(spans: List<NovelSpan>): String = buildString {
        spans.forEach { append(spanPlainText(it)) }
    }

    private fun countLeadingWhitespace(line: String): Int {
        var idx = 0
        while (idx < line.length) {
            val ch = line[idx]
            if (ch == ' ' || ch == '\u3000' || ch == '\t') idx++ else break
        }
        return idx
    }

    private fun normalizeLeadingWhitespace(raw: String): String {
        if (raw.isEmpty() || !raw.contains('\t')) return raw
        return raw.replace("\t", "\u3000\u3000")
    }

    /** Formats Pixiv inline markup into readable plain text. */
    internal fun cleanInline(text: String): String = spansPlainText(parseInlineSpans(text))

    private val plainChapterRegex = Regex(
        """^(?:第[零一二三四五六七八九十百千万〇两兩0-9]+[章节回話话巻卷集部节節幕](?:[\s　:：·\-—.].*)?|(?:序章|序幕|序言|楔子|引子|终章|終章|尾声|尾聲|番外|后记|後記|あとがき|プロローグ|エピローグ)(?:[\s　:：·\-—.].*)?|(?:Chapter|Ch\.?|Episode|Ep\.?|Part|Prologue|Epilogue)\s*\d*(?:[\s:：·\-—.].*)?)$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Resolves TOC chapters from [blocks].
     *
     * When no explicit `[chapter:...]` blocks exist and [enablePlainHeadingFallback] is true,
     * short standalone heading lines (such as `第二章 ...`) are recognized as fallback chapters.
     * If substantive content precedes the first chapter (ignoring whitespace, newlines, and
     * `[newpage]`), a leading entry with [prologueLabel] ("序章") is prepended.
     */
    fun resolveChapters(
        blocks: List<NovelBlock>,
        prologueLabel: String,
        enablePlainHeadingFallback: Boolean = true,
    ): List<NovelChapterEntry> {
        if (blocks.isEmpty()) return emptyList()
        val explicit = blocks.mapIndexedNotNull { idx, block ->
            (block as? NovelBlock.Chapter)?.let { NovelChapterEntry(idx, it.title) }
        }
        val detected = if (explicit.isNotEmpty()) {
            explicit
        } else if (enablePlainHeadingFallback) {
            blocks.mapIndexedNotNull { idx, block ->
                val p = block as? NovelBlock.Paragraph ?: return@mapIndexedNotNull null
                if (!p.first) return@mapIndexedNotNull null
                val candidate = p.text.trim()
                if (isPlainChapterHeading(candidate)) {
                    NovelChapterEntry(idx, candidate)
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }
        if (detected.isEmpty()) return emptyList()

        val firstChapterIdx = detected.first().blockIndex
        val hasSubstantiveBeforeFirst = firstChapterIdx > 0 && (0 until firstChapterIdx).any { idx ->
            when (val block = blocks[idx]) {
                is NovelBlock.Paragraph -> block.text.any { !it.isWhitespace() }
                is NovelBlock.Image -> true
                is NovelBlock.Chapter, NovelBlock.PageBreak -> false
            }
        }
        return if (hasSubstantiveBeforeFirst) {
            listOf(NovelChapterEntry(blockIndex = 0, title = prologueLabel, isPrologue = true)) + detected
        } else {
            detected
        }
    }

    private fun isPlainChapterHeading(trimmed: String): Boolean {
        if (trimmed.isEmpty() || trimmed.length > 42) return false
        val first = trimmed[0]
        if (first == '「' || first == '『' || first == '“' || first == '"') return false
        if (trimmed.contains('。')) return false
        return plainChapterRegex.matches(trimmed)
    }

    /** Case-insensitive local substring search across chapter headings and paragraph text. */
    fun search(blocks: List<NovelBlock>, query: String): List<NovelSearchHit> {
        val needle = query.trim()
        if (needle.isEmpty() || blocks.isEmpty()) return emptyList()
        val hits = ArrayList<NovelSearchHit>()
        blocks.forEachIndexed { blockIdx, block ->
            val source = when (block) {
                is NovelBlock.Chapter -> block.title
                is NovelBlock.Paragraph -> block.text
                is NovelBlock.Image, NovelBlock.PageBreak -> return@forEachIndexed
            }
            var fromIndex = 0
            while (fromIndex < source.length) {
                val found = source.indexOf(needle, startIndex = fromIndex, ignoreCase = true)
                if (found < 0) break
                val end = found + needle.length
                val snipStart = (found - 16).coerceAtLeast(0)
                val snipEnd = (end + 28).coerceAtMost(source.length)
                val snippet = buildString {
                    if (snipStart > 0) append('…')
                    append(source, snipStart, snipEnd)
                    if (snipEnd < source.length) append('…')
                }
                hits += NovelSearchHit(
                    blockIndex = blockIdx,
                    start = found,
                    end = end,
                    snippet = snippet,
                )
                fromIndex = end.coerceAtLeast(found + 1)
            }
        }
        return hits
    }

    /** Plain text for the TXT export: chapters and paragraphs kept, markers dropped. */
    fun toPlainText(blocks: List<NovelBlock>): String = buildString {
        blocks.forEach { block ->
            when (block) {
                is NovelBlock.Chapter -> {
                    append(block.title)
                    append("\n\n")
                }

                is NovelBlock.Paragraph -> {
                    append(block.leadingWhitespace)
                    append(block.text)
                    append("\n\n")
                }

                is NovelBlock.PageBreak -> append("---\n\n")
                is NovelBlock.Image -> Unit
            }
        }
    }.trimEnd()
}
