/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.net

import moe.huiguang.pixiv.data.model.PixivisionBlock
import moe.huiguang.pixiv.data.model.PixivisionDetail
import moe.huiguang.pixiv.data.model.PixivisionLink
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.PixivisionTocItem
import moe.huiguang.pixiv.data.model.PixivisionWork

/**
 * Parses Pixivision editorial lists and article pages from `https://www.pixivision.net/zh/`.
 */
object PixivisionParser {

    private val ARTICLE_CARD_RE = Regex(
        """<article\s+class="_article-(?:eyecatch-)?card[^"]*"[^>]*>(.*?)</article>""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )
    private val ARTICLE_ID_RE = Regex("""href="(?:https://www\.pixivision\.net)?/[^/"]+/a/(\d+)"""")
    private val BG_IMAGE_RE = Regex("""background-image:\s*url\(([^)]+)\)""")
    private val CATEGORY_SLUG_RE = Regex("""data-gtm-action="ClickCategory"\s*data-gtm-label="([^"]+)"""")
    private val CATEGORY_LABEL_RE = Regex("""<span[^>]*_category-label[^>]*>(.*?)</span>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val LIST_TITLE_RE = Regex("""<h2[^>]*>(.*?)</h2>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val DATE_RE = Regex("""<time[^>]*>(.*?)</time>""", setOf(RegexOption.DOT_MATCHES_ALL))

    private val DETAIL_TITLE_RE = Regex("""<h1[^>]*class="am__title"[^>]*>(.*?)</h1>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val OG_TITLE_RE = Regex("""<meta\s+property="og:title"\s+content="([^"]+)"""")
    private val OG_IMAGE_RE = Regex("""<meta\s+property="og:image"\s+content="([^"]+)"""")
    private val EYECATCH_IMAGE_RE = Regex("""<img[^>]*class="aie__image"[^>]*src="([^"]+)"""")
    private val HEADER_TAGS_UL_RE = Regex("""<ul[^>]*am__header-tags[^>]*>(.*?)</ul>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val HEADER_TAG_ITEM_RE = Regex("""<a[^>]*class="tls__list-item"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val INTRO_RE = Regex("""<div[^>]*class="fab__paragraph[^"]*"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL))

    private val USER_ID_RE = Regex("""https?://www\.pixiv\.net/users/(\d+)""")
    private val WORK_TITLE_RE = Regex("""<h3[^>]*class="am__work__title"[^>]*>\s*<a[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val WORK_AUTHOR_NAME_RE = Regex("""<p[^>]*class="am__work__user-name"[^>]*>.*?<a[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val WORK_AVATAR_RE = Regex("""<img[^>]*src="([^"]+)"[^>]*class="am__work__uesr-icon"""")
    private val WORK_AVATAR_ALT_RE = Regex("""am__work__user-icon-container.*?<img[^>]*src="([^"]+)"""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val WORK_MAIN_IMAGE_RE = Regex("""am__work__main.*?<img[^>]*src="([^"]+)"""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val ARTWORK_ID_RE = Regex("""/artworks/(\d+)|illust_id=(\d+)""")
    private val NOVEL_ID_RE = Regex("""/novel/show\.php\?id=(\d+)|/novels/(\d+)""")

    private val TOC_SUMMARY_RE = Regex("""<summary[^>]*>(.*?)</summary>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val TOC_ANCHOR_RE = Regex("""<a[^>]*href="#([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val ID_ATTR_RE = Regex("""id="([^"]+)"""")
    private val HEADING_TAG_RE = Regex("""<h[1-6][^>]*>(.*?)</h[1-6]>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val IMG_SRC_RE = Regex("""<img[^>]*src="([^"]+)"""")
    private val LI_RE = Regex("""<li([^>]*)>(.*?)</li>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val LINK_RE = Regex("""<a[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val IFRAME_SRC_RE = Regex("""<iframe[^>]*src="([^"]+)"""")
    private val YOUTUBE_ID_RE = Regex("""(?:youtube\.com/embed/|youtube-nocookie\.com/embed/|youtu\.be/)([A-Za-z0-9_-]+)""")

    private val LINE_BREAK_RE = Regex("""</p\s*>|</div\s*>|<br\s*/?>""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_RE = Regex("""<[^>]+>""")
    private val NUMERIC_ENTITY_RE = Regex("""&#(\d+);""")
    private val HEX_ENTITY_RE = Regex("""&#x([0-9a-fA-F]+);""")

    fun parseList(html: String, lang: String = "zh"): List<PixivisionSummary> {
        val seen = HashSet<String>()
        val out = ArrayList<PixivisionSummary>()
        for (match in ARTICLE_CARD_RE.findAll(html)) {
            val summary = parseArticleCard(match.groupValues[1], lang) ?: continue
            if (seen.add(summary.id)) out.add(summary)
        }
        return out
    }

    private fun parseArticleCard(block: String, lang: String): PixivisionSummary? {
        val id = ARTICLE_ID_RE.find(block)?.groupValues?.get(1)?.takeIf { it.isNotEmpty() } ?: return null
        val rawCover = BG_IMAGE_RE.find(block)?.groupValues?.get(1)?.trim('"', '\'', ' ').orEmpty()
        val cover = if (rawCover.isEmpty() || "/img-original/" in rawCover) {
            "https://embed.pixiv.net/pixivision/$lang/a/$id/ogimage.jpg"
        } else {
            rawCover
        }
        val title = cleanText(LIST_TITLE_RE.find(block)?.groupValues?.get(1).orEmpty())
        if (title.isEmpty()) return null
        val category = cleanText(CATEGORY_LABEL_RE.find(block)?.groupValues?.get(1).orEmpty())
        val slug = CATEGORY_SLUG_RE.find(block)?.groupValues?.get(1).orEmpty()
        val date = cleanText(DATE_RE.find(block)?.groupValues?.get(1).orEmpty())
        return PixivisionSummary(
            id = id,
            title = title,
            category = category,
            categorySlug = slug,
            coverUrl = cover,
            date = date,
        )
    }

    fun parseDetail(articleId: String, html: String, lang: String = "zh"): PixivisionDetail? {
        val title = cleanText(DETAIL_TITLE_RE.find(html)?.groupValues?.get(1).orEmpty())
            .ifEmpty { unescapeHtml(OG_TITLE_RE.find(html)?.groupValues?.get(1).orEmpty()).trim() }
        if (title.isEmpty()) return null

        val category = cleanText(CATEGORY_LABEL_RE.find(html)?.groupValues?.get(1).orEmpty())
        val slug = CATEGORY_SLUG_RE.find(html)?.groupValues?.get(1).orEmpty()
        val date = cleanText(DATE_RE.find(html)?.groupValues?.get(1).orEmpty())
        val coverUrl = EYECATCH_IMAGE_RE.find(html)?.groupValues?.get(1)
            ?: OG_IMAGE_RE.find(html)?.groupValues?.get(1)
            ?: ""

        val tagsBlock = HEADER_TAGS_UL_RE.find(html)?.groupValues?.get(1).orEmpty()
        val tags = HEADER_TAG_ITEM_RE.findAll(tagsBlock)
            .map { cleanText(it.groupValues[1]) }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()

        val bodyStart = html.indexOf("""class="_feature-article-body"""")
        val bodySection = if (bodyStart >= 0) {
            html.substring(bodyStart).substringBefore("""<div class="am__footer""")
        } else {
            html
        }

        var intro = ""
        val works = ArrayList<PixivisionWork>()
        val blocks = ArrayList<PixivisionBlock>()
        var speakerName = ""
        var speakerAvatar = ""

        val itemChunks = bodySection.split("""<div class="article-item """).drop(1)
        for (rawChunk in itemChunks) {
            val header = rawChunk.substringBefore('>')
            val content = rawChunk.substringAfter('>', "")
            when {
                header.contains("__article_thumbnail") -> Unit

                header.contains("__table_of_contents") -> {
                    val tocTitle = cleanText(TOC_SUMMARY_RE.find(content)?.groupValues?.get(1).orEmpty())
                    val tocItems = TOC_ANCHOR_RE.findAll(content).mapNotNull { m ->
                        val anchor = m.groupValues[1].trim()
                        val label = cleanText(m.groupValues[2])
                        if (anchor.isEmpty() || label.isEmpty()) null else PixivisionTocItem(anchor, label)
                    }.toList()
                    if (tocItems.isNotEmpty()) {
                        blocks.add(PixivisionBlock.TableOfContents(title = tocTitle, items = tocItems))
                    }
                }

                header.contains("__profile") -> {
                    val avatar = IMG_SRC_RE.find(content)?.groupValues?.get(1).orEmpty()
                    var name = ""
                    var bio = ""
                    val links = ArrayList<PixivisionLink>()
                    for (li in LI_RE.findAll(content)) {
                        val liAttrs = li.groupValues[1]
                        val liBody = li.groupValues[2]
                        val foundLinks = LINK_RE.findAll(liBody).mapNotNull { lm ->
                            val url = unescapeHtml(lm.groupValues[1]).trim()
                            val label = cleanText(lm.groupValues[2])
                            if (url.isEmpty() || label.isEmpty()) null else PixivisionLink(label, url)
                        }.toList()
                        if (foundLinks.isNotEmpty() && !liAttrs.contains("_medium-editor-text")) {
                            links.addAll(foundLinks)
                        } else if (liAttrs.contains("_medium-editor-text")) {
                            bio = blockToMultilineText(liBody)
                        } else if (name.isEmpty()) {
                            name = cleanText(liBody)
                        }
                    }
                    if (name.isNotEmpty() || bio.isNotEmpty() || links.isNotEmpty()) {
                        if (name.isNotEmpty()) speakerName = name
                        if (avatar.isNotEmpty()) speakerAvatar = avatar
                        blocks.add(PixivisionBlock.Profile(name = name, avatarUrl = avatar, bio = bio, links = links))
                    }
                }

                header.contains("__heading") -> {
                    val anchorId = ID_ATTR_RE.find(header)?.groupValues?.get(1).orEmpty()
                    val headingText = cleanText(HEADING_TAG_RE.find(content)?.groupValues?.get(1).orEmpty())
                        .ifEmpty { cleanText(content) }
                    if (headingText.isNotEmpty()) {
                        blocks.add(PixivisionBlock.Heading(anchorId = anchorId, text = headingText))
                    }
                }

                header.contains("__subheading") -> {
                    val subText = cleanText(HEADING_TAG_RE.find(content)?.groupValues?.get(1).orEmpty())
                        .ifEmpty { cleanText(content) }
                    if (subText.isNotEmpty()) {
                        blocks.add(PixivisionBlock.Subheading(text = subText))
                    }
                }

                header.contains("__paragraph") -> {
                    val text = blockToMultilineText(content)
                    if (text.isNotEmpty()) {
                        if (intro.isEmpty()) {
                            intro = text
                        } else {
                            blocks.add(PixivisionBlock.Paragraph(text = text))
                        }
                    }
                }

                header.contains("__question") -> {
                    val qText = blockToMultilineText(content)
                    if (qText.isNotEmpty()) {
                        blocks.add(PixivisionBlock.Question(text = qText))
                    }
                }

                header.contains("__answer") -> {
                    val avatar = IMG_SRC_RE.find(content)?.groupValues?.get(1).orEmpty()
                        .ifEmpty { speakerAvatar }
                    val bodySlice = if ("answer-text" in content) {
                        content.substringAfter("answer-text").substringAfter('>', content)
                    } else {
                        content
                    }
                    val aText = blockToMultilineText(bodySlice)
                    if (aText.isNotEmpty()) {
                        blocks.add(
                            PixivisionBlock.Answer(
                                avatarUrl = avatar,
                                speakerName = speakerName,
                                text = aText,
                            ),
                        )
                    }
                }

                header.contains("__image") -> {
                    for (img in IMG_SRC_RE.findAll(content)) {
                        val src = unescapeHtml(img.groupValues[1]).trim()
                        if (src.isNotEmpty()) {
                            blocks.add(PixivisionBlock.Image(url = src))
                        }
                    }
                }

                header.contains("__caption") -> {
                    val captionText = blockToMultilineText(content)
                    if (captionText.isNotEmpty()) {
                        val last = blocks.lastOrNull()
                        if (last is PixivisionBlock.Image && last.caption.isEmpty()) {
                            blocks[blocks.lastIndex] = last.copy(caption = captionText)
                        } else {
                            blocks.add(PixivisionBlock.Paragraph(text = captionText))
                        }
                    }
                }

                header.contains("__movie") -> {
                    val embedSrc = unescapeHtml(IFRAME_SRC_RE.find(content)?.groupValues?.get(1).orEmpty()).trim()
                    if (embedSrc.isNotEmpty()) {
                        val ytId = YOUTUBE_ID_RE.find(embedSrc)?.groupValues?.get(1).orEmpty()
                        if (ytId.isNotEmpty()) {
                            blocks.add(
                                PixivisionBlock.Video(
                                    provider = "YouTube",
                                    videoId = ytId,
                                    watchUrl = "https://www.youtube.com/watch?v=$ytId",
                                    // Avoid contacting non-official YouTube image CDNs; fall back to official article cover.
                                    thumbnailUrl = coverUrl,
                                ),
                            )
                        } else if (embedSrc.startsWith("https://", ignoreCase = true)) {
                            blocks.add(
                                PixivisionBlock.Video(
                                    provider = "Video",
                                    videoId = "",
                                    watchUrl = embedSrc,
                                    thumbnailUrl = coverUrl,
                                ),
                            )
                        }
                    }
                }

                header.contains("__pixiv_illust") -> {
                    val work = parseWorkBlock(content.substringAfter("""<div class="am__work">""", content), slug)
                    if (work != null) {
                        works.add(work)
                        blocks.add(PixivisionBlock.Work(work))
                    }
                }

                header.contains("__article_card") -> {
                    val cardBody = ARTICLE_CARD_RE.find(content)?.groupValues?.get(1) ?: content
                    val related = parseArticleCard(cardBody, lang)
                    if (related != null) {
                        blocks.add(PixivisionBlock.RelatedArticle(related))
                    }
                }
            }
        }

        if (intro.isEmpty()) {
            val introRaw = INTRO_RE.find(html)?.groupValues?.get(1).orEmpty()
            intro = blockToMultilineText(introRaw)
        }
        if (works.isEmpty()) {
            val workBlocks = html.split("""<div class="am__work">""").drop(1)
            for (rawBlock in workBlocks) {
                val parsedWork = parseWorkBlock(rawBlock.substringBefore("""<div class="article-item"""), slug)
                if (parsedWork != null) works.add(parsedWork)
            }
        }

        return PixivisionDetail(
            id = articleId,
            title = title,
            category = category,
            categorySlug = slug,
            date = date,
            coverUrl = coverUrl,
            tags = tags,
            intro = intro,
            works = works,
            articleUrl = "https://www.pixivision.net/$lang/a/$articleId",
            blocks = blocks,
        )
    }

    private fun parseWorkBlock(block: String, slug: String): PixivisionWork? {
        val titleMatch = WORK_TITLE_RE.find(block) ?: return null
        val workUrl = titleMatch.groupValues[1]
        val workTitle = cleanText(titleMatch.groupValues[2])
        val novelMatch = NOVEL_ID_RE.find(workUrl)
        val artworkMatch = ARTWORK_ID_RE.find(workUrl)
        val workId: String
        val kind: String
        if (novelMatch != null) {
            workId = novelMatch.groupValues[1].ifEmpty { novelMatch.groupValues[2] }
            kind = "novel"
        } else if (artworkMatch != null) {
            workId = artworkMatch.groupValues[1].ifEmpty { artworkMatch.groupValues[2] }
            kind = if (slug == "manga") "manga" else "illust"
        } else {
            return null
        }

        val authorId = USER_ID_RE.find(block)?.groupValues?.get(1).orEmpty()
        val authorName = cleanText(WORK_AUTHOR_NAME_RE.find(block)?.groupValues?.get(1).orEmpty())
        val avatarUrl = WORK_AVATAR_RE.find(block)?.groupValues?.get(1)
            ?: WORK_AVATAR_ALT_RE.find(block)?.groupValues?.get(1)
            ?: ""
        val imageUrl = WORK_MAIN_IMAGE_RE.find(block)?.groupValues?.get(1).orEmpty()

        return PixivisionWork(
            workId = workId,
            kind = kind,
            title = workTitle,
            imageUrl = imageUrl,
            authorId = authorId,
            authorName = authorName,
            authorAvatarUrl = avatarUrl,
        )
    }

    private fun blockToMultilineText(raw: String): String =
        raw.replace(LINE_BREAK_RE, "\n")
            .let(::cleanMultilineText)

    private fun cleanText(raw: String): String =
        unescapeHtml(HTML_TAG_RE.replace(raw, " "))
            .replace(Regex("""\s+"""), " ")
            .trim()

    private fun cleanMultilineText(raw: String): String =
        unescapeHtml(HTML_TAG_RE.replace(raw, ""))
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    private fun unescapeHtml(input: String): String {
        if ('&' !in input) return input
        var out = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        out = NUMERIC_ENTITY_RE.replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        out = HEX_ENTITY_RE.replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        return out
    }
}
