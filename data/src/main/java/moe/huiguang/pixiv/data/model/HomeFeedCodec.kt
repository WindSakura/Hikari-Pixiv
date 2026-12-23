/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists the home feed across process death.
 *
 * Rotating the device is handled by a ViewModel; being killed in the background
 * (which is what aggressive OEM task killers do when the screen turns off) is
 * not. A compact snapshot (~30 KB) lets the next cold start paint the previous
 * feed immediately and refresh quietly behind it.
 */
object HomeFeedCodec {

    fun encode(feed: HomeFeed): String {
        val root = JSONObject()
        root.put("v", 2)
        root.put("fallback", feed.isFallback)
        root.put("novelFallback", feed.novelFollowingFallback)
        root.put("tags", JSONArray(feed.tags))
        root.put("recommended", itemsToJson(feed.recommended))
        if (feed.mangaRecommended.isNotEmpty()) root.put("mangaRecommended", itemsToJson(feed.mangaRecommended))
        root.put("ranking", itemsToJson(feed.ranking))
        if (feed.mangaRanking.isNotEmpty()) root.put("mangaRanking", itemsToJson(feed.mangaRanking))
        root.put("following", itemsToJson(feed.following))
        if (feed.novelRecommended.isNotEmpty()) root.put("novelRecommended", itemsToJson(feed.novelRecommended))
        if (feed.novelRanking.isNotEmpty()) root.put("novelRanking", itemsToJson(feed.novelRanking))
        if (feed.novelFollowing.isNotEmpty()) root.put("novelFollowing", itemsToJson(feed.novelFollowing))
        root.put("pixivision", pixivisionToJson(feed.pixivision))
        return root.toString()
    }

    fun decode(raw: String?): HomeFeed? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            HomeFeed(
                recommended = itemsFromJson(root.optJSONArray("recommended")),
                mangaRecommended = itemsFromJson(root.optJSONArray("mangaRecommended")),
                ranking = itemsFromJson(root.optJSONArray("ranking")),
                mangaRanking = itemsFromJson(root.optJSONArray("mangaRanking")),
                following = itemsFromJson(root.optJSONArray("following")),
                novelRecommended = itemsFromJson(root.optJSONArray("novelRecommended")),
                novelRanking = itemsFromJson(root.optJSONArray("novelRanking")),
                novelFollowing = itemsFromJson(root.optJSONArray("novelFollowing")),
                pixivision = pixivisionFromJson(root.optJSONArray("pixivision")),
                tags = root.optJSONArray("tags")?.let { array ->
                    buildList {
                        for (i in 0 until array.length()) {
                            array.optString(i).takeIf { it.isNotEmpty() }?.let(::add)
                        }
                    }
                }.orEmpty(),
                isFallback = root.optBoolean("fallback"),
                novelFollowingFallback = root.optBoolean("novelFallback"),
            )
        }.getOrNull()
    }

    private fun pixivisionToJson(items: List<PixivisionSummary>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("cat", item.category)
                    put("slug", item.categorySlug)
                    put("cover", item.coverUrl)
                    put("date", item.date)
                },
            )
        }
        return array
    }

    private fun pixivisionFromJson(array: JSONArray?): List<PixivisionSummary> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty()) continue
                add(
                    PixivisionSummary(
                        id = id,
                        title = o.optString("title"),
                        category = o.optString("cat"),
                        categorySlug = o.optString("slug"),
                        coverUrl = o.optString("cover"),
                        date = o.optString("date"),
                    ),
                )
            }
        }
    }

    private fun itemsToJson(items: List<SearchItem>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("cat", item.category.name)
                    put("title", item.title)
                    put("thumb", item.thumbUrl)
                    put("full", item.fullUrl)
                    put("uid", item.userId)
                    put("user", item.userName)
                    put("x", item.xRestrict)
                    put("w", item.width)
                    put("h", item.height)
                    put("pages", item.pageCount)
                    put("text", item.textCount)
                    put("tags", JSONArray(item.tags))
                    item.seriesTitle?.let { put("series", it) }
                    if (item.description.isNotEmpty()) put("desc", item.description)
                    if (item.readingTime > 0) put("read", item.readingTime)
                    if (item.aiType != 0) put("ai", item.aiType)
                    if (item.bookmarkCount >= 0) put("bm", item.bookmarkCount)
                    if (item.viewCount >= 0) put("vw", item.viewCount)
                    if (item.sanityLevel != 0) put("sl", item.sanityLevel)
                    if (item.isBookmarked) put("bk", true)
                    if (item.isMuted) put("mt", true)
                    if (item.createDate.isNotEmpty()) put("cd", item.createDate)
                },
            )
        }
        return array
    }

    private fun itemsFromJson(array: JSONArray?): List<SearchItem> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty()) continue
                add(
                    SearchItem(
                        id = id,
                        category = runCatching {
                            SearchCategory.valueOf(o.optString("cat"))
                        }.getOrDefault(SearchCategory.ILLUST),
                        title = o.optString("title"),
                        thumbUrl = o.optString("thumb"),
                        fullUrl = o.optString("full"),
                        userId = o.optString("uid"),
                        userName = o.optString("user"),
                        xRestrict = o.optInt("x"),
                        width = o.optInt("w"),
                        height = o.optInt("h"),
                        pageCount = o.optInt("pages", 1),
                        textCount = o.optInt("text"),
                        tags = o.optJSONArray("tags")?.let { tags ->
                            buildList {
                                for (t in 0 until tags.length()) {
                                    tags.optString(t).takeIf { it.isNotEmpty() }?.let(::add)
                                }
                            }
                        }.orEmpty(),
                        seriesTitle = o.optString("series").takeIf { it.isNotEmpty() },
                        description = o.optString("desc"),
                        readingTime = o.optInt("read"),
                        aiType = o.optInt("ai", 0),
                        bookmarkCount = o.optInt("bm", -1),
                        viewCount = o.optInt("vw", -1),
                        sanityLevel = o.optInt("sl", 0),
                        isBookmarked = o.optBoolean("bk", false),
                        isMuted = o.optBoolean("mt", false),
                        createDate = o.optString("cd"),
                    ),
                )
            }
        }
    }
}
