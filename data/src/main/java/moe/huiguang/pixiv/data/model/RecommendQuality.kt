package moe.huiguang.pixiv.data.model

import kotlin.math.ln

/**
 * Filtering & reranking strictness applied to home recommendation streams.
 *
 * Unlike Pixiv's Following or Ranking feeds, both Pixiv App API `/v1/illust/recommended`
 * and guest discovery feeds often mix in low-engagement uploads, stub novels, muted
 * entries, or consecutive works from a single creator.
 */
enum class RecommendQualityLevel(val key: String) {
    OFF("off"),
    STANDARD("standard"),
    STRICT("strict"),
    ;

    companion object {
        fun fromKey(value: String?): RecommendQualityLevel =
            entries.firstOrNull { it.key == value } ?: STANDARD
    }
}

/** Combined user preferences for home recommendation curation. */
data class RecommendFilterConfig(
    val level: RecommendQualityLevel = RecommendQualityLevel.STANDARD,
    val hideBookmarked: Boolean = false,
)

/**
 * Stateless curation pipeline for recommendation batches.
 *
 * Operates per fetched batch so existing items already visible in the waterfall stay
 * anchored while newly loaded batches remove low-signal entries, softly promote
 * stronger engagement within the batch, and limit same-author clustering.
 */
object RecommendQualityEngine {

    /**
     * Curates a single recommendation batch according to [config].
     *
     * Always removes Pixiv-muted or malformed entries, applies quality thresholds when
     * stats (`bookmarkCount >= 0 && viewCount >= 0`) or novel word counts are known,
     * softly reranks remaining entries by personalized rank + engagement quality, and
     * caps consecutive/leading works per author.
     */
    fun curateBatch(
        items: List<SearchItem>,
        config: RecommendFilterConfig = RecommendFilterConfig(),
    ): List<SearchItem> {
        if (items.isEmpty()) return emptyList()
        val eligible = items.filter { isEligible(it, config) }
        if (eligible.isEmpty() || config.level == RecommendQualityLevel.OFF) return eligible

        val maxPosWeight = if (config.level == RecommendQualityLevel.STRICT) 1.5 else 2.6
        val scored = eligible.mapIndexed { index, item ->
            val rankBonus = ((eligible.size - index).toDouble() / eligible.size) * maxPosWeight
            val score = if (item.bookmarkCount >= 0) {
                qualityScore(item) + rankBonus
            } else {
                rankBonus
            }
            item to score
        }

        val ordered = if (eligible.any { it.bookmarkCount >= 0 }) {
            scored.sortedByDescending { it.second }.map { it.first }
        } else {
            eligible
        }

        val maxPerAuthor = if (config.level == RecommendQualityLevel.STRICT) 1 else 2
        return diversifyByAuthor(ordered, maxPerAuthor = maxPerAuthor)
    }

    /** Returns `true` if [item] passes hygiene and engagement quality checks for [config]. */
    fun isEligible(
        item: SearchItem,
        config: RecommendFilterConfig = RecommendFilterConfig(),
    ): Boolean {
        if (item.id.isBlank() || item.isMuted) return false
        if (item.category != SearchCategory.NOVEL &&
            item.thumbUrl.isBlank() &&
            item.fullUrl.isBlank()
        ) {
            return false
        }
        if (config.hideBookmarked && item.isBookmarked) return false
        if (config.level == RecommendQualityLevel.OFF) return true

        val strict = config.level == RecommendQualityLevel.STRICT
        if (item.category == SearchCategory.NOVEL) {
            val minText = if (strict) 800 else 300
            if (item.textCount in 1 until minText) return false
            if (item.bookmarkCount >= 0 && item.viewCount >= 0) {
                if (strict) {
                    if (item.viewCount >= 80 && item.bookmarkCount == 0) return false
                    if (item.viewCount >= 200 && item.bookmarkCount < 3) return false
                } else {
                    if (item.viewCount >= 200 && item.bookmarkCount == 0) return false
                    if (item.viewCount >= 500 && item.bookmarkCount <= 1) return false
                }
            }
            return true
        }

        // Tiny icon/placeholder uploads (<200x200) unless strongly endorsed.
        if (item.width in 1..199 && item.height in 1..199 && item.bookmarkCount in 0..29) {
            return false
        }

        val bookmarks = item.bookmarkCount
        val views = item.viewCount
        if (bookmarks >= 0 && views >= 0) {
            if (strict) {
                if (views >= 50 && bookmarks == 0) return false
                if (views >= 80 && bookmarks < 10) return false
                if (views >= 300 && bookmarks * 100 < views * 2) return false
            } else {
                // High exposure with near-zero conversion indicates low appeal or spam.
                if (views >= 120 && bookmarks == 0) return false
                if (views >= 250 && bookmarks <= 2) return false
                if (views >= 600 && bookmarks * 100 < views) return false
            }
        }
        return true
    }

    /** Engagement + conversion score used for soft within-batch reranking. */
    fun qualityScore(item: SearchItem): Double {
        if (item.bookmarkCount < 0) return 0.0
        val popularity = ln(1.0 + item.bookmarkCount.coerceAtLeast(0))
        val conversion = if (item.viewCount > 0) {
            (item.bookmarkCount.toDouble() / maxOf(item.viewCount, 40)).coerceAtMost(0.25)
        } else {
            0.0
        }
        return popularity * 0.65 + (conversion * 20.0) * 0.35
    }

    /**
     * Limits the leading cluster of works per creator to [maxPerAuthor], deferring any
     * overflow works to the tail of the batch while preserving relative order.
     */
    fun diversifyByAuthor(items: List<SearchItem>, maxPerAuthor: Int): List<SearchItem> {
        if (items.size <= 1 || maxPerAuthor <= 0) return items
        val counts = HashMap<String, Int>()
        val primary = ArrayList<SearchItem>(items.size)
        val overflow = ArrayList<SearchItem>()
        for (item in items) {
            val uid = item.userId
            if (uid.isBlank()) {
                primary += item
                continue
            }
            val seen = counts[uid] ?: 0
            if (seen < maxPerAuthor) {
                counts[uid] = seen + 1
                primary += item
            } else {
                overflow += item
            }
        }
        return if (overflow.isEmpty()) primary else primary + overflow
    }
}
