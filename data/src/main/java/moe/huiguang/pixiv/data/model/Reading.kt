/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

/**
 * One saved bookmark.
 *
 * Pixiv keeps artworks and novels in two separate bookmark endpoints, so this
 * normalises both into a single row shape.
 */
data class BookmarkItem(
    val id: String,
    /** [HistoryEntry.KIND_ILLUST] or [HistoryEntry.KIND_NOVEL]. */
    val kind: String,
    val title: String,
    val thumbUrl: String,
    val userName: String,
    val pageCount: Int,
    /** Novels only: character count. */
    val textCount: Int,
    val isAdult: Boolean,
    /** 0 = illustration, 1 = manga, 2 = ugoira; novels use -1. */
    val illustType: Int = 0,
    val userId: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val fullUrl: String = "",
    val xRestrict: Int = if (isAdult) 1 else 0,
    val tags: List<String> = emptyList(),
    val bookmarkId: String = "",
    val aiType: Int = 0,
    val bookmarkCount: Int = -1,
    val isBookmarked: Boolean = true,
) {
    fun toSearchItem(): SearchItem = SearchItem(
        id = id,
        category = when {
            kind == HistoryEntry.KIND_NOVEL -> SearchCategory.NOVEL
            illustType == 1 -> SearchCategory.MANGA
            else -> SearchCategory.ILLUST
        },
        title = title,
        thumbUrl = thumbUrl,
        fullUrl = fullUrl.ifEmpty { thumbUrl },
        userId = userId,
        userName = userName,
        xRestrict = xRestrict,
        width = width,
        height = height,
        pageCount = pageCount,
        textCount = textCount,
        tags = tags,
        seriesTitle = null,
        aiType = aiType,
        bookmarkCount = bookmarkCount,
        isBookmarked = bookmarkId.isNotEmpty(),
    )
}

/** Where the reader left off in one novel (or an explicit bookmark). */
data class ReadingMark(
    val novelId: String,
    val title: String,
    val blockIndex: Int,
    val totalBlocks: Int,
    val updatedAt: Long,
    /** `true` when the user pinned it explicitly rather than auto-saved. */
    val bookmarked: Boolean,
    /** Normalized [0f, 1f) scroll offset inside [blockIndex] for sub-block precision. */
    val inBlockFraction: Float = 0f,
) {
    val fraction: Float
        get() = if (totalBlocks <= 1) {
            0f
        } else {
            ((blockIndex + inBlockFraction.coerceIn(0f, 0.999f)) / (totalBlocks - 1)).coerceIn(0f, 1f)
        }
}

/** A user-pinned bookmark inside a novel, anchored at the visible center paragraph. */
data class ReaderBookmark(
    val id: String,
    val novelId: String,
    val novelTitle: String,
    val blockIndex: Int,
    val inBlockFraction: Float = 0f,
    val totalBlocks: Int,
    val chapterTitle: String = "",
    val excerpt: String = "",
    val createdAt: Long,
) {
    val fraction: Float
        get() = if (totalBlocks <= 1) {
            0f
        } else {
            ((blockIndex + inBlockFraction.coerceIn(0f, 0.999f)) / (totalBlocks - 1)).coerceIn(0f, 1f)
        }
}
