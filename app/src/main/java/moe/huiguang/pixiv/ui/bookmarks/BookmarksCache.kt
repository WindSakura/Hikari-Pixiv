/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.bookmarks

import moe.huiguang.pixiv.data.model.BookmarkItem
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.SearchCategory

/**
 * Process-level LRU cache for user bookmark pages (public/private x category & visited author bookmarks).
 *
 * Keeps paginated items alive across [moe.huiguang.pixiv.nav.PageActivity] boundaries so
 * re-entering Bookmarks or returning from Detail renders immediately without refetching from offset 0.
 */
class BookmarksCache(private val capacity: Int = 16) {

    data class Key(
        val sessionUserId: String,
        val targetUserId: String,
        val privateOnly: Boolean,
        val category: SearchCategory = SearchCategory.ILLUST,
    )

    data class Entry(
        val items: List<BookmarkItem>,
        val offset: Int,
        val ended: Boolean,
        val syncedAddRevision: Long = 0L,
    )

    private val entries = object : LinkedHashMap<Key, Entry>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?): Boolean =
            size > capacity
    }

    @Synchronized
    fun get(
        sessionUserId: String,
        targetUserId: String,
        privateOnly: Boolean,
        category: SearchCategory = SearchCategory.ILLUST,
    ): Entry? =
        entries[Key(sessionUserId, targetUserId, privateOnly, category)]

    @Synchronized
    fun put(
        sessionUserId: String,
        targetUserId: String,
        privateOnly: Boolean,
        entry: Entry,
        category: SearchCategory = SearchCategory.ILLUST,
    ) {
        entries[Key(sessionUserId, targetUserId, privateOnly, category)] = entry
    }

    @Synchronized
    fun removeWork(sessionUserId: String, kind: String, workId: String) {
        val targetKind = if (kind == HistoryEntry.KIND_NOVEL) HistoryEntry.KIND_NOVEL else HistoryEntry.KIND_ILLUST
        val updates = ArrayList<Pair<Key, Entry>>()
        for ((key, entry) in entries.entries) {
            if (key.sessionUserId != sessionUserId || key.targetUserId != sessionUserId) continue
            val filtered = entry.items.filterNot { it.kind == targetKind && it.id == workId }
            if (filtered.size != entry.items.size) {
                updates += key to entry.copy(items = filtered)
            }
        }
        for ((key, updated) in updates) {
            entries[key] = updated
        }
    }

    /** Removes works explicitly unbookmarked in session overrides when leaving the bookmarks screen. */
    @Synchronized
    fun pruneUnbookmarked(
        sessionUserId: String,
        bookmarkedIllusts: Map<String, Boolean>,
        bookmarkedNovels: Map<String, Boolean>,
    ) {
        if (sessionUserId.isBlank() || (bookmarkedIllusts.isEmpty() && bookmarkedNovels.isEmpty())) return
        val updates = ArrayList<Pair<Key, Entry>>()
        for ((key, entry) in entries.entries) {
            if (key.sessionUserId != sessionUserId || key.targetUserId != sessionUserId) continue
            val filtered = entry.items.filterNot { item ->
                if (item.kind == HistoryEntry.KIND_NOVEL) {
                    bookmarkedNovels[item.id] == false
                } else {
                    bookmarkedIllusts[item.id] == false
                }
            }
            if (filtered.size != entry.items.size) {
                updates += key to entry.copy(items = filtered)
            }
        }
        for ((key, updated) in updates) {
            entries[key] = updated
        }
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        /** Prepends newly added page-0 items onto cached pages without resetting existing pagination. */
        fun mergeHead(existing: List<BookmarkItem>, freshHead: List<BookmarkItem>): Pair<List<BookmarkItem>, Int> {
            if (freshHead.isEmpty()) return existing to 0
            val existingKeys = existing.mapTo(HashSet(existing.size)) { "${it.kind}-${it.id}" }
            val prepended = freshHead.filter { existingKeys.add("${it.kind}-${it.id}") }
            return if (prepended.isEmpty()) existing to 0 else (prepended + existing) to prepended.size
        }
    }
}
