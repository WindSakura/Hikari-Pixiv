package moe.huiguang.pixiv.ui.search

import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchHistoryEntry
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.TagMetadata
import moe.huiguang.pixiv.data.model.TagSuggestion
import moe.huiguang.pixiv.data.model.TrendingTagItem
import moe.huiguang.pixiv.data.search.SearchIntent
import moe.huiguang.pixiv.data.search.SearchTagToken
import moe.huiguang.pixiv.data.store.ContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAutocompleteTest {

    @Test
    fun `buildLocalSuggestions emits direct jump for numeric PID and URL`() {
        val pid = buildLocalSuggestions(
            draftInput = "150930584",
            committedTokens = emptyList(),
            history = listOf(SearchHistoryEntry("150930584")),
            favoriteTags = emptyList(),
            trendingTags = emptyList(),
            contentFilter = ContentFilter(),
        )
        assertEquals(1, pid.size)
        assertEquals(SearchSuggestionKind.DIRECT, pid[0].kind)
        assertTrue(pid[0].directIntent is SearchIntent.Direct)

        val link = buildLocalSuggestions(
            draftInput = "https://www.pixiv.net/artworks/999",
            committedTokens = emptyList(),
            history = emptyList(),
            favoriteTags = emptyList(),
            trendingTags = emptyList(),
            contentFilter = ContentFilter(),
        )
        assertEquals(1, link.size)
        assertEquals(SearchSuggestionKind.DIRECT, link[0].kind)
    }

    @Test
    fun `buildLocalSuggestions ranks non-history matches before history, filters blocked tags, and ignores committed tokens`() {
        val results = buildLocalSuggestions(
            draftInput = "博",
            committedTokens = listOf(SearchTagToken("東方Project")),
            history = listOf(
                SearchHistoryEntry("東方Project", mode = "tag"),
                SearchHistoryEntry("东方风", mode = "keyword"),
                SearchHistoryEntry("博麗歴史", mode = "tag"),
            ),
            favoriteTags = listOf("小博", "博麗神社"),
            trendingTags = listOf(
                TrendingTagItem(tag = "博麗霊夢", translatedName = "Reimu", thumbUrl = "https://i.pximg.net/reimu.jpg"),
                TrendingTagItem(tag = "blocked_博", translatedName = "blocked"),
            ),
            contentFilter = ContentFilter(blockedTags = setOf("blocked_博")),
        )

        assertEquals(listOf("博麗神社", "博麗霊夢", "小博", "博麗歴史"), results.map { it.text })
        assertEquals(SearchSuggestionKind.FAVORITE, results[0].kind)
        assertEquals(SearchSuggestionKind.TRENDING, results[1].kind)
        assertEquals("https://i.pximg.net/reimu.jpg", results[1].coverUrl)
        assertEquals(SearchSuggestionKind.FAVORITE, results[2].kind)
        assertEquals(SearchSuggestionKind.HISTORY, results[3].kind)
    }

    @Test
    fun `keyword mode suppresses tag autocomplete suggestions while preserving direct intents`() {
        val direct = buildLocalSuggestions(
            draftInput = "150930584",
            committedTokens = emptyList(),
            history = emptyList(),
            favoriteTags = listOf("BlueArchive"),
            trendingTags = emptyList(),
            contentFilter = ContentFilter(),
            includeTagSuggestions = false,
        )
        assertEquals(1, direct.size)
        assertEquals(SearchSuggestionKind.DIRECT, direct[0].kind)

        val keywordLocal = buildLocalSuggestions(
            draftInput = "Blue",
            committedTokens = emptyList(),
            history = listOf(SearchHistoryEntry("BlueArchive", mode = "tag")),
            favoriteTags = listOf("BlueArchive"),
            trendingTags = listOf(TrendingTagItem(tag = "BlueArchive")),
            contentFilter = ContentFilter(),
            includeTagSuggestions = false,
        )
        assertTrue(keywordLocal.isEmpty())

        val keywordMerged = mergeSuggestions(
            local = keywordLocal,
            remote = listOf(TagSuggestion(tag = "BlueArchive")),
            committedTokens = emptyList(),
            contentFilter = ContentFilter(),
            includeTagSuggestions = false,
        )
        assertTrue(keywordMerged.isEmpty())
    }

    @Test
    fun `mergeSuggestions defers history entries behind remote tags and enriches work counts and official covers`() {
        val local = listOf(
            SearchSuggestion(
                text = "初音ミク履歴",
                secondaryText = "",
                kind = SearchSuggestionKind.HISTORY,
                historyMode = SearchMode.TAG,
            ),
        )
        val merged = mergeSuggestions(
            local = local,
            remote = listOf(
                TagSuggestion(tag = "初音ミク", translatedName = "初音未来"),
                TagSuggestion(tag = "初音ミク1000users入り", translatedName = ""),
                TagSuggestion(tag = "blockedTag", translatedName = "hidden"),
            ),
            committedTokens = emptyList(),
            contentFilter = ContentFilter(blockedTags = setOf("blockedTag")),
            resolvedMetadata = mapOf(
                "初音ミク1000users入り" to TagMetadata(
                    tag = "初音ミク1000users入り",
                    illustTotal = 1234,
                    officialCoverUrl = "https://i.pximg.net/1000.jpg",
                ),
            ),
        )

        assertEquals(3, merged.size)
        assertEquals("初音ミク", merged[0].text)
        assertEquals(SearchSuggestionKind.REMOTE, merged[0].kind)
        assertEquals("初音ミク1000users入り", merged[1].text)
        assertEquals("https://i.pximg.net/1000.jpg", merged[1].coverUrl)
        assertEquals(1234, merged[1].totalWorks)
        assertEquals(SearchSuggestionKind.REMOTE, merged[1].kind)
        assertEquals("初音ミク履歴", merged[2].text)
        assertEquals(SearchSuggestionKind.HISTORY, merged[2].kind)
    }

    @Test
    fun `extractMatchedAuthorsFromWorks groups matching creators and caps at three`() {
        val works = listOf(
            SearchItem(
                id = "1",
                category = SearchCategory.ILLUST,
                title = "W1",
                thumbUrl = "https://i.pximg.net/1.jpg",
                fullUrl = "https://i.pximg.net/1.jpg",
                userId = "900",
                userName = "Aplior",
                xRestrict = 0,
                width = 100,
                height = 100,
                pageCount = 1,
                textCount = 0,
                tags = emptyList(),
                seriesTitle = null,
                userAvatarUrl = "https://i.pximg.net/avatar900.jpg",
            ),
            SearchItem(
                id = "2",
                category = SearchCategory.ILLUST,
                title = "W2",
                thumbUrl = "https://i.pximg.net/2.jpg",
                fullUrl = "https://i.pximg.net/2.jpg",
                userId = "901",
                userName = "SomeoneElse",
                xRestrict = 0,
                width = 100,
                height = 100,
                pageCount = 1,
                textCount = 0,
                tags = emptyList(),
                seriesTitle = null,
            ),
        )
        val authors = extractMatchedAuthorsFromWorks("aplior", works)
        assertEquals(1, authors.size)
        assertEquals("900", authors[0].userId)
        assertEquals("Aplior", authors[0].userName)
        assertEquals("https://i.pximg.net/avatar900.jpg", authors[0].avatarUrl)
    }
}
