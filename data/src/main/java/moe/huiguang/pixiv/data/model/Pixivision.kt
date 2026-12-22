/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

/** Summary card for a Pixivision editorial feature shown on the home ranking tab. */
data class PixivisionSummary(
    val id: String,
    val title: String,
    val category: String,
    val categorySlug: String,
    val coverUrl: String,
    val date: String,
)

/** A single featured artwork or novel inside a Pixivision article. */
data class PixivisionWork(
    val workId: String,
    val kind: String,
    val title: String,
    val imageUrl: String,
    val authorId: String,
    val authorName: String,
    val authorAvatarUrl: String,
)

/** Single table-of-contents entry inside a Pixivision article. */
data class PixivisionTocItem(
    val anchorId: String,
    val label: String,
)

/** Creator link displayed in a Pixivision interview profile block. */
data class PixivisionLink(
    val label: String,
    val url: String,
)

/** Ordered editorial blocks inside a Pixivision article (especially Interview features). */
sealed interface PixivisionBlock {
    data class TableOfContents(
        val title: String,
        val items: List<PixivisionTocItem>,
    ) : PixivisionBlock

    data class Profile(
        val name: String,
        val avatarUrl: String,
        val bio: String,
        val links: List<PixivisionLink>,
    ) : PixivisionBlock

    data class Heading(
        val anchorId: String,
        val text: String,
    ) : PixivisionBlock

    data class Subheading(
        val text: String,
    ) : PixivisionBlock

    data class Paragraph(
        val text: String,
    ) : PixivisionBlock

    data class Question(
        val text: String,
    ) : PixivisionBlock

    data class Answer(
        val avatarUrl: String,
        val speakerName: String,
        val text: String,
    ) : PixivisionBlock

    data class Image(
        val url: String,
        val caption: String = "",
    ) : PixivisionBlock

    data class Video(
        val provider: String,
        val videoId: String,
        val watchUrl: String,
        val thumbnailUrl: String,
    ) : PixivisionBlock

    data class Work(
        val work: PixivisionWork,
    ) : PixivisionBlock

    data class RelatedArticle(
        val summary: PixivisionSummary,
    ) : PixivisionBlock
}

/** Full Pixivision editorial article parsed from `https://www.pixivision.net/zh/a/{id}`. */
data class PixivisionDetail(
    val id: String,
    val title: String,
    val category: String,
    val categorySlug: String,
    val date: String,
    val coverUrl: String,
    val tags: List<String>,
    val intro: String,
    val works: List<PixivisionWork>,
    val articleUrl: String,
    val blocks: List<PixivisionBlock> = emptyList(),
)
