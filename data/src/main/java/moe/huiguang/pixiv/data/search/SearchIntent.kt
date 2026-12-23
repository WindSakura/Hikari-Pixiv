/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.search

/**
 * What the single search box should do with its input.
 *
 * Mirrors how the web client behaves: a bare number or a pixiv link opens that
 * target directly, anything else becomes a text search.
 */
sealed interface SearchIntent {

    /** Which id sequence the digits belong to. */
    enum class Kind { ILLUST, NOVEL, AUTHOR, AUTO }

    /** A PID or link: open it directly. [Kind.AUTO] means "probe every kind". */
    data class Direct(val kind: Kind, val id: String) : SearchIntent

    /** A Pixiv tag URL (`/tags/{tag}`): jump straight into tag search. */
    data class Tag(val tag: String) : SearchIntent

    /** A Pixiv illust/manga or novel series URL. */
    data class Series(val kind: String, val seriesId: String) : SearchIntent

    /** A Pixivision article URL. */
    data class Pixivision(val id: String) : SearchIntent

    /** Free text: title / caption / tag search. */
    data class Text(val query: String) : SearchIntent
}

/**
 * Parses the lookup box by delegating Pixiv URL, custom scheme, and shorthand
 * recognition to [ExternalPixivLinkParser].
 */
object SearchIntentParser {

    private val digits = Regex("^\\d{1,12}$")

    fun parse(raw: String?): SearchIntent? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (digits.matches(text)) return SearchIntent.Direct(SearchIntent.Kind.AUTO, text)

        val lower = text.lowercase()
        val hasDirectHint = lower.startsWith("pixiv://") ||
            lower.contains("pixiv.net") ||
            lower.contains("pixiv.me") ||
            lower.contains("pixivision.net") ||
            lower.contains("artworks/") ||
            lower.contains("illusts/") ||
            lower.contains("illust_id=") ||
            lower.startsWith("pid") ||
            lower.startsWith("uid") ||
            lower.startsWith("userid") ||
            lower.startsWith("user id") ||
            lower.startsWith("user_id") ||
            lower.startsWith("pixiv id") ||
            lower.startsWith("pixivid") ||
            lower.startsWith("novel/") ||
            lower.startsWith("users/") ||
            lower.startsWith("user/") ||
            lower.startsWith("author/") ||
            lower.contains("member.php") ||
            lower.startsWith("u/") ||
            text.startsWith("画师") ||
            text.startsWith("作者")

        if (hasDirectHint) {
            val target = ExternalPixivLinkParser.parseUrl(text)
                ?: ExternalPixivLinkParser.parseSelection(text)
            if (target != null) {
                return when (target) {
                    is ExternalPixivTarget.Work -> SearchIntent.Direct(
                        kind = if (target.kind == "novel") {
                            SearchIntent.Kind.NOVEL
                        } else {
                            SearchIntent.Kind.AUTO
                        },
                        id = target.id,
                    )
                    is ExternalPixivTarget.User -> SearchIntent.Direct(
                        kind = SearchIntent.Kind.AUTHOR,
                        id = target.id,
                    )
                    is ExternalPixivTarget.UserBookmarks -> SearchIntent.Direct(
                        kind = SearchIntent.Kind.AUTHOR,
                        id = target.id,
                    )
                    is ExternalPixivTarget.Tag -> SearchIntent.Tag(target.tag)
                    is ExternalPixivTarget.NovelSeries -> SearchIntent.Series("novel", target.seriesId)
                    is ExternalPixivTarget.IllustSeries -> SearchIntent.Series("illust", target.seriesId)
                    is ExternalPixivTarget.Pixivision -> SearchIntent.Pixivision(target.id)
                    is ExternalPixivTarget.ShortLink -> SearchIntent.Text(text)
                }
            }
        }
        return SearchIntent.Text(text)
    }
}
