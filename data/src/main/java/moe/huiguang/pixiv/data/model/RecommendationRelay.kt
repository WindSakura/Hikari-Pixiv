/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

import kotlinx.coroutines.CancellationException

/** Session state contains native picks only. Related works cannot seed another hop. */
data class RecommendationRelay(
    private val seeds: List<SearchItem> = emptyList(),
    private val used: Set<String> = emptySet(),
) {
    data class Batch(val items: List<SearchItem>, val relay: RecommendationRelay, val pages: Int)

    fun include(items: List<SearchItem>): RecommendationRelay {
        val best = (seeds + items).asSequence()
            .filter { it.category == SearchCategory.ILLUST || it.category == SearchCategory.MANGA }
            .filter { it.isBookmarked || it.bookmarkCount > 0 }
            .distinctBy { it.id }
            .sortedByDescending { RecommendQualityEngine.qualityScore(it) + if (it.isBookmarked) 2.0 else 0.0 }
            .take(20).toList()
        return copy(seeds = best)
    }

    suspend fun next(
        existing: List<SearchItem>,
        config: RecommendFilterConfig,
        accepts: (SearchItem) -> Boolean,
        native: suspend (Int) -> List<SearchItem>,
        related: suspend (String) -> List<SearchItem>,
    ): Batch {
        val known = existing.mapTo(HashSet()) { it.id }
        fun eligible(item: SearchItem) = accepts(item) && RecommendQualityEngine.isEligible(item, config)
        fun fresh(items: List<SearchItem>) = items.filter { eligible(it) && known.add(it.id) }
        val picks = mutableListOf<SearchItem>()
        var pages = 0
        while (pages < 2 && picks.size < 6) {
            picks += fresh(native(pages))
            pages++
        }
        var next = include(picks)
        if (picks.size < 6) {
            val candidates = next.seeds.asSequence()
                .filter { it.id !in used && eligible(it) }
                .distinctBy { it.userId }
                .take(2).toList()
            var failure: Exception? = null
            for (seed in candidates) {
                try {
                    val works = related(seed.id)
                    next = next.copy(used = next.used + seed.id)
                    picks += fresh(works)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e
                }
                if (picks.size >= 6) break
            }
            if (picks.isEmpty() && failure != null) throw failure
        }
        val curated = RecommendQualityEngine.curateBatch(picks, config, existing.takeLast(8).filter(accepts))
        return Batch(curated, next, pages)
    }
}
