/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.TrendingTagItem
import moe.huiguang.pixiv.data.store.SettingsState
import moe.huiguang.pixiv.data.search.SearchTagToken

@Composable
internal fun rememberRelatedTagSuggestions(
    enabled: Boolean,
    tokens: List<SearchTagToken>,
    settings: SettingsState,
    works: List<SearchItem>,
    trending: List<TrendingTagItem>,
): List<SearchSuggestion> {
    val filter = settings.contentFilter
    val favorites = settings.favoriteTags
    val history = settings.searchHistory
    var tags by remember(filter) { mutableStateOf(emptyList<SearchSuggestion>()) }
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(240)
        settled = true
    }
    LaunchedEffect(enabled, tokens, works, trending, filter, favorites, history) {
        tags = if (!enabled || tokens.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                recommendTags(tokens, works, favorites, history, trending, filter)
            }
        }
    }
    if (!enabled || !settled) return emptyList()
    return tags.filterNot { suggestion -> tokens.any { it.tag.equals(suggestion.text, ignoreCase = true) } }
}
