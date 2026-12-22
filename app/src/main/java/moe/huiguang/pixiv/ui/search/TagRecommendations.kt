/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.search

import moe.huiguang.pixiv.data.model.SearchHistoryEntry
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.TrendingTagItem
import moe.huiguang.pixiv.data.search.MultiTagQuery
import moe.huiguang.pixiv.data.search.SearchTagToken
import moe.huiguang.pixiv.data.store.ContentFilter

internal fun recommendTags(
    tokens: List<SearchTagToken>,
    works: List<SearchItem>,
    favorites: List<String>,
    history: List<SearchHistoryEntry>,
    trending: List<TrendingTagItem>,
    filter: ContentFilter,
): List<SearchSuggestion> {
    if (tokens.isEmpty()) return emptyList()
    val selected = tokens.mapTo(hashSetOf()) { it.tag.lowercase() }
    val excluded = tokens.filter { it.excluded }.mapTo(hashSetOf()) { it.tag.lowercase() }
    val scores = linkedMapOf<String, Int>()
    val names = mutableMapOf<String, String>()
    val covers = mutableMapOf<String, String>()
    val translations = mutableMapOf<String, String>()

    fun add(raw: String, points: Int, cover: String = "", translation: String = "") {
        val tag = raw.trim().trimStart('#')
        val key = tag.lowercase()
        if (key in selected || tag.isEmpty() || tag.any(Char::isWhitespace) ||
            tag.startsWith('-') || tag.startsWith("~#") || tag == "OR" ||
            filter.hasBlockedTag(listOf(tag))
        ) return
        names.putIfAbsent(key, tag)
        scores[key] = (scores[key] ?: 0) + points
        if (cover.isNotBlank()) covers.putIfAbsent(key, cover)
        if (translation.isNotBlank()) translations[key] = translation
    }

    // Bound the cost independently of the number of result pages already loaded.
    for (work in works.take(100)) {
        if (work.isMuted || filter.shouldHide(work.xRestrict, work.aiType, work.tags) ||
            filter.shouldBlur(work.xRestrict, work.aiType)
        ) continue
        val tags = work.tags.associateBy { it.trim().lowercase() }
        if (tags.keys.any { it in excluded }) continue
        val overlap = tags.keys.count { it in selected }
        tags.values.forEach { add(it, 4 + 4 * overlap, work.thumbUrl) }
    }
    favorites.forEach { add(it, 3) }
    for (entry in history.take(50)) {
        if (!SearchMode.fromKey(entry.mode).tagScope) continue
        val tags = MultiTagQuery.parseTokens(entry.query).filterNot { it.excluded }
        val related = tags.any { it.tag.lowercase() in selected && it.tag.lowercase() !in excluded }
        tags.forEach { add(it.tag, if (related) 6 else 2) }
    }
    for (item in trending) {
        if (filter.shouldHide(item.xRestrict, item.aiType, listOf(item.tag, item.translatedName)) ||
            filter.shouldBlur(item.xRestrict, item.aiType)
        ) continue
        add(item.tag, 1, item.thumbUrl, item.translatedName)
    }
    return scores.keys.sortedByDescending { scores.getValue(it) }.take(6).map { key ->
        SearchSuggestion(
            text = names.getValue(key),
            kind = SearchSuggestionKind.REMOTE,
            coverUrl = covers[key].orEmpty(),
            secondaryText = translations[key].orEmpty(),
        )
    }
}
