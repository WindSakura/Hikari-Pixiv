/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.huiguang.pixiv.data.model.ReaderBookmark
import moe.huiguang.pixiv.data.model.ReadingMark
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers where the reader left off in each novel, plus user-pinned bookmarks.
 *
 * One [ReadingMark] per novel tracks auto-saved progress; [bookmarks] holds one or
 * more explicit bookmarks anchored at the center paragraph with chapter/excerpt info.
 */
class ReadingStore(
    private val store: KeyValueStore,
    private val key: String = KEY_MARKS,
    private val bookmarksKey: String = KEY_BOOKMARKS,
) {

    private val _marks = MutableStateFlow(load())
    val marks: StateFlow<Map<String, ReadingMark>> = _marks.asStateFlow()

    private val _bookmarks = MutableStateFlow(loadBookmarks(_marks.value))
    val bookmarks: StateFlow<Map<String, List<ReaderBookmark>>> = _bookmarks.asStateFlow()

    fun mark(novelId: String): ReadingMark? = _marks.value[novelId]

    fun bookmarksFor(novelId: String): List<ReaderBookmark> = _bookmarks.value[novelId].orEmpty()

    /** Auto-save while reading; keeps an existing bookmark flag. */
    fun saveAuto(mark: ReadingMark) {
        val existing = _marks.value[mark.novelId]
        persist(mark.copy(bookmarked = existing?.bookmarked ?: false))
    }

    /** Pin or unpin the current position. */
    fun toggleBookmark(mark: ReadingMark): Boolean {
        val nowBookmarked = !(_marks.value[mark.novelId]?.bookmarked ?: false)
        persist(mark.copy(bookmarked = nowBookmarked))
        return nowBookmarked
    }

    /** Pin (or move) the novel's bookmark to [mark]. */
    fun pinBookmark(mark: ReadingMark) {
        persist(mark.copy(bookmarked = true))
    }

    /** Unpin the novel's bookmark while keeping its auto-saved progress if present. */
    fun unpinBookmark(novelId: String) {
        val existing = _marks.value[novelId] ?: return
        if (existing.bookmarked) {
            persist(existing.copy(bookmarked = false))
        }
    }

    /** Inserts or updates a bookmark at [bookmark.blockIndex] for its novel. */
    fun addBookmark(bookmark: ReaderBookmark) {
        val current = _bookmarks.value[bookmark.novelId].orEmpty()
        val updated = (listOf(bookmark) + current.filterNot {
            it.id == bookmark.id || it.blockIndex == bookmark.blockIndex
        })
            .sortedBy { it.blockIndex }
            .take(MAX_BOOKMARKS_PER_NOVEL)
        writeBookmarks(_bookmarks.value + (bookmark.novelId to updated))
        val existingMark = _marks.value[bookmark.novelId]
        if (existingMark == null || !existingMark.bookmarked) {
            persist(
                existingMark?.copy(bookmarked = true) ?: ReadingMark(
                    novelId = bookmark.novelId,
                    title = bookmark.novelTitle,
                    blockIndex = bookmark.blockIndex,
                    totalBlocks = bookmark.totalBlocks,
                    updatedAt = bookmark.createdAt,
                    bookmarked = true,
                    inBlockFraction = bookmark.inBlockFraction,
                ),
            )
        }
    }

    /** Removes a single saved bookmark by [bookmarkId]. */
    fun removeBookmark(novelId: String, bookmarkId: String) {
        val current = _bookmarks.value[novelId].orEmpty()
        val remaining = current.filterNot { it.id == bookmarkId }
        val nextMap = if (remaining.isEmpty()) {
            _bookmarks.value - novelId
        } else {
            _bookmarks.value + (novelId to remaining)
        }
        writeBookmarks(nextMap)
        if (remaining.isEmpty()) {
            unpinBookmark(novelId)
        }
    }

    fun remove(novelId: String) {
        val next = _marks.value.toMutableMap()
        next.remove(novelId)
        write(next)
        if (_bookmarks.value.containsKey(novelId)) {
            writeBookmarks(_bookmarks.value - novelId)
        }
    }

    /** Replaces all reading marks and bookmarks with the supplied snapshots. */
    fun replaceAll(
        marks: Map<String, ReadingMark>,
        bookmarks: Map<String, List<ReaderBookmark>>,
    ) {
        write(marks)
        writeBookmarks(
            bookmarks.mapValues { (_, list) ->
                list.distinctBy { it.id }
                    .sortedBy { it.blockIndex }
                    .take(MAX_BOOKMARKS_PER_NOVEL)
            }.filterValues { it.isNotEmpty() },
        )
    }

    /** Merges remote marks (LWW by `updatedAt`) and bookmarks (union deduped by `id`/`blockIndex`). */
    fun mergeFrom(
        remoteMarks: Map<String, ReadingMark>,
        remoteBookmarks: Map<String, List<ReaderBookmark>>,
    ) {
        val mergedMarks = _marks.value.toMutableMap()
        remoteMarks.forEach { (id, remote) ->
            val local = mergedMarks[id]
            if (local == null || remote.updatedAt >= local.updatedAt) {
                mergedMarks[id] = remote
            }
        }
        val mergedBookmarks = _bookmarks.value.toMutableMap()
        remoteBookmarks.forEach { (novelId, incoming) ->
            val existing = mergedBookmarks[novelId].orEmpty()
            val byId = LinkedHashMap<String, ReaderBookmark>()
            (existing + incoming).forEach { bm ->
                val prev = byId[bm.id]
                if (prev == null || bm.createdAt >= prev.createdAt) {
                    byId[bm.id] = bm
                }
            }
            val deduped = byId.values
                .sortedByDescending { it.createdAt }
                .distinctBy { it.blockIndex }
                .sortedBy { it.blockIndex }
                .take(MAX_BOOKMARKS_PER_NOVEL)
            if (deduped.isNotEmpty()) {
                mergedBookmarks[novelId] = deduped
            }
        }
        replaceAll(mergedMarks, mergedBookmarks)
    }

    private fun persist(mark: ReadingMark) {
        write(_marks.value + (mark.novelId to mark))
    }

    private fun write(next: Map<String, ReadingMark>) {
        // Keep the file small: newest 60 novels only.
        val trimmed = next.entries
            .sortedByDescending { it.value.updatedAt }
            .take(MAX_ENTRIES)
            .associate { it.key to it.value }

        val array = JSONArray()
        trimmed.values.forEach { m ->
            array.put(
                JSONObject().apply {
                    put("id", m.novelId)
                    put("title", m.title)
                    put("block", m.blockIndex)
                    put("total", m.totalBlocks)
                    put("at", m.updatedAt)
                    put("bookmarked", m.bookmarked)
                    if (m.inBlockFraction > 0f) {
                        put("sub", m.inBlockFraction.coerceIn(0f, 0.999f).toDouble())
                    }
                },
            )
        }
        store.putString(key, array.toString())
        _marks.value = trimmed
    }

    private fun load(): Map<String, ReadingMark> {
        val raw = store.getString(key) ?: return emptyMap()
        return try {
            val array = JSONArray(raw)
            buildMap {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isEmpty()) continue
                    put(
                        id,
                        ReadingMark(
                            novelId = id,
                            title = o.optString("title"),
                            blockIndex = o.optInt("block"),
                            totalBlocks = o.optInt("total"),
                            updatedAt = o.optLong("at"),
                            bookmarked = o.optBoolean("bookmarked"),
                            inBlockFraction = o.optDouble("sub", 0.0).toFloat().coerceIn(0f, 0.999f),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun writeBookmarks(next: Map<String, List<ReaderBookmark>>) {
        val array = JSONArray()
        next.values.flatten()
            .sortedByDescending { it.createdAt }
            .take(MAX_TOTAL_BOOKMARKS)
            .forEach { b ->
                array.put(
                    JSONObject().apply {
                        put("id", b.id)
                        put("novelId", b.novelId)
                        put("title", b.novelTitle)
                        put("block", b.blockIndex)
                        put("total", b.totalBlocks)
                        put("chapter", b.chapterTitle)
                        put("excerpt", b.excerpt)
                        put("at", b.createdAt)
                        if (b.inBlockFraction > 0f) {
                            put("sub", b.inBlockFraction.coerceIn(0f, 0.999f).toDouble())
                        }
                    },
                )
            }
        store.putString(bookmarksKey, array.toString())
        _bookmarks.value = next.filterValues { it.isNotEmpty() }
    }

    private fun loadBookmarks(legacyMarks: Map<String, ReadingMark>): Map<String, List<ReaderBookmark>> {
        val raw = store.getString(bookmarksKey)
        val parsed = if (raw != null) {
            try {
                val array = JSONArray(raw)
                val grouped = LinkedHashMap<String, MutableList<ReaderBookmark>>()
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val novelId = o.optString("novelId")
                    if (id.isEmpty() || novelId.isEmpty()) continue
                    val item = ReaderBookmark(
                        id = id,
                        novelId = novelId,
                        novelTitle = o.optString("title"),
                        blockIndex = o.optInt("block"),
                        inBlockFraction = o.optDouble("sub", 0.0).toFloat().coerceIn(0f, 0.999f),
                        totalBlocks = o.optInt("total"),
                        chapterTitle = o.optString("chapter"),
                        excerpt = o.optString("excerpt"),
                        createdAt = o.optLong("at"),
                    )
                    grouped.getOrPut(novelId) { ArrayList() }.add(item)
                }
                grouped.mapValues { (_, list) -> list.sortedBy { it.blockIndex } }
            } catch (_: Exception) {
                emptyMap()
            }
        } else {
            emptyMap()
        }
        val merged = parsed.toMutableMap()
        legacyMarks.values.forEach { m ->
            if (m.bookmarked && merged[m.novelId].isNullOrEmpty()) {
                merged[m.novelId] = listOf(
                    ReaderBookmark(
                        id = "${m.novelId}:${m.blockIndex}",
                        novelId = m.novelId,
                        novelTitle = m.title,
                        blockIndex = m.blockIndex,
                        inBlockFraction = m.inBlockFraction,
                        totalBlocks = m.totalBlocks,
                        chapterTitle = "",
                        excerpt = "",
                        createdAt = m.updatedAt,
                    ),
                )
            }
        }
        return merged
    }

    companion object {
        const val KEY_MARKS = "reader_marks"
        const val KEY_BOOKMARKS = "reader_bookmarks"
        const val MAX_ENTRIES = 60
        const val MAX_BOOKMARKS_PER_NOVEL = 30
        const val MAX_TOTAL_BOOKMARKS = 300
    }
}
