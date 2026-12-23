/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

/**
 * The personalised home feed, assembled from `/ajax/top/illust` plus
 * `/ajax/top/novel`.
 *
 * Each response ships one big payload: `thumbnails.illust` / `thumbnails.novel`
 * is a work cache and the sections (`page.recommend.ids`, `page.ranking.items`,
 * `page.follow` / `page.newNovels`) are id lists pointing into it. Parsing both
 * caches once and resolving ids keeps the feed to two requests.
 */
data class HomeFeed(
    val recommended: List<SearchItem> = emptyList(),
    val mangaRecommended: List<SearchItem> = emptyList(),
    val ranking: List<SearchItem> = emptyList(),
    val mangaRanking: List<SearchItem> = emptyList(),
    val following: List<SearchItem> = emptyList(),
    val novelRecommended: List<SearchItem> = emptyList(),
    val novelRanking: List<SearchItem> = emptyList(),
    val novelFollowing: List<SearchItem> = emptyList(),
    val pixivision: List<PixivisionSummary> = emptyList(),
    val tags: List<String> = emptyList(),
    /** `true` when this is the logged-out fallback built from curated tags. */
    val isFallback: Boolean = false,
    /** `true` when Pixiv returned no novel follow feed and ranking is shown instead. */
    val novelFollowingFallback: Boolean = false,
) {
    val isEmpty: Boolean
        get() = recommended.isEmpty() &&
            mangaRecommended.isEmpty() &&
            ranking.isEmpty() &&
            mangaRanking.isEmpty() &&
            following.isEmpty() &&
            novelRecommended.isEmpty() &&
            novelRanking.isEmpty() &&
            novelFollowing.isEmpty() &&
            pixivision.isEmpty()
}
