package moe.huiguang.pixiv.ui.dev

import android.content.res.Resources
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.IllustDetail
import moe.huiguang.pixiv.data.model.IllustPage
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.UserProfile
import moe.huiguang.pixiv.data.model.UserSearchItem
import moe.huiguang.pixiv.design.components.LOCAL_APP_ICON_URI
import moe.huiguang.pixiv.design.components.proceduralArtworkUri

internal const val MOCK_UID = "0000000"

internal fun buildMockWorks(
    resources: Resources,
    authorName: String,
): List<SearchItem> {
    val tOrig = resources.getString(R.string.dev_mock_tag_original)
    val tGirl = resources.getString(R.string.dev_mock_tag_girl)
    val tNight = resources.getString(R.string.dev_mock_tag_night)
    val tDaily = resources.getString(R.string.dev_mock_tag_daily)
    val tLandscape = resources.getString(R.string.dev_mock_tag_landscape)
    val tSky = resources.getString(R.string.dev_mock_tag_sky)
    val tFantasy = resources.getString(R.string.dev_mock_tag_fantasy)

    return listOf(
        SearchItem(
            id = "900001",
            category = SearchCategory.ILLUST,
            title = resources.getString(R.string.dev_mock_work_title_1),
            thumbUrl = proceduralArtworkUri(1),
            fullUrl = proceduralArtworkUri(1),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 2,
            width = 750,
            height = 1000,
            pageCount = 1,
            textCount = 0,
            tags = listOf(tOrig, tGirl, tNight),
            aiType = 2,
            seriesTitle = null,
        ),
        SearchItem(
            id = "900002",
            category = SearchCategory.MANGA,
            title = resources.getString(R.string.dev_mock_work_title_2),
            thumbUrl = proceduralArtworkUri(0),
            fullUrl = proceduralArtworkUri(0),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 1,
            width = 1000,
            height = 750,
            pageCount = 4,
            textCount = 0,
            tags = listOf(resources.getString(R.string.filter_manga), tDaily, tOrig),
            aiType = 1,
            seriesTitle = null,
        ),
        SearchItem(
            id = "900003",
            category = SearchCategory.ILLUST,
            title = resources.getString(R.string.dev_mock_work_title_3),
            thumbUrl = proceduralArtworkUri(2),
            fullUrl = proceduralArtworkUri(2),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 0,
            width = 600,
            height = 600,
            pageCount = 1,
            textCount = 0,
            tags = listOf("AI生成", tLandscape, tSky),
            aiType = 2,
            seriesTitle = null,
        ),
        SearchItem(
            id = "900004",
            category = SearchCategory.NOVEL,
            title = resources.getString(R.string.dev_mock_work_title_4),
            thumbUrl = proceduralArtworkUri(6),
            fullUrl = proceduralArtworkUri(6),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 0,
            width = 427,
            height = 600,
            pageCount = 1,
            textCount = 12800,
            tags = listOf(tOrig, tFantasy),
            description = resources.getString(R.string.dev_mock_novel_excerpt),
            aiType = 1,
            seriesTitle = null,
        ),
        SearchItem(
            id = "900005",
            category = SearchCategory.ILLUST,
            title = resources.getString(R.string.dev_mock_work_title_5),
            thumbUrl = proceduralArtworkUri(4),
            fullUrl = proceduralArtworkUri(4),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 0,
            width = 750,
            height = 1000,
            pageCount = 2,
            textCount = 0,
            tags = listOf(tLandscape, tSky),
            aiType = 1,
            seriesTitle = null,
        ),
        SearchItem(
            id = "900006",
            category = SearchCategory.MANGA,
            title = resources.getString(R.string.dev_mock_work_title_6),
            thumbUrl = proceduralArtworkUri(7),
            fullUrl = proceduralArtworkUri(7),
            userId = MOCK_UID,
            userName = authorName,
            xRestrict = 0,
            width = 600,
            height = 600,
            pageCount = 8,
            textCount = 0,
            tags = listOf(tDaily, tOrig),
            aiType = 1,
            seriesTitle = null,
        ),
    )
}

internal fun buildMockHistory(
    resources: Resources,
    authorName: String,
): List<HistoryEntry> = listOf(
    HistoryEntry(
        pid = "900001",
        kind = HistoryEntry.KIND_ILLUST,
        title = resources.getString(R.string.dev_mock_history_title_1),
        thumbUrl = proceduralArtworkUri(1),
        at = 1_764_500_000_000L,
        userName = authorName,
        illustType = 0,
        xRestrict = 2,
        aiType = 2,
    ),
    HistoryEntry(
        pid = "900002",
        kind = HistoryEntry.KIND_ILLUST,
        title = resources.getString(R.string.dev_mock_history_title_2),
        thumbUrl = proceduralArtworkUri(0),
        at = 1_764_400_000_000L,
        userName = authorName,
        illustType = 1,
        xRestrict = 1,
        aiType = 1,
    ),
    HistoryEntry(
        pid = "900004",
        kind = HistoryEntry.KIND_NOVEL,
        title = resources.getString(R.string.dev_mock_history_title_3),
        thumbUrl = proceduralArtworkUri(6),
        at = 1_764_300_000_000L,
        userName = authorName,
        illustType = -1,
        xRestrict = 0,
        aiType = 2,
    ),
    HistoryEntry(
        pid = MOCK_UID,
        kind = HistoryEntry.KIND_AUTHOR,
        title = authorName,
        thumbUrl = LOCAL_APP_ICON_URI,
        at = 1_764_200_000_000L,
        userName = "",
        illustType = -1,
    ),
)

internal fun buildMockUsers(
    resources: Resources,
    appName: String,
): List<UserSearchItem> {
    val works = buildMockWorks(resources, appName).take(3)
    return listOf(
        UserSearchItem(
            userId = MOCK_UID,
            userName = appName,
            avatarUrl = LOCAL_APP_ICON_URI,
            comment = resources.getString(R.string.dev_mock_user_bio_1),
            recentWorks = works,
        ),
        UserSearchItem(
            userId = "0000001",
            userName = resources.getString(R.string.dev_mock_user_suffix_illust, appName),
            avatarUrl = LOCAL_APP_ICON_URI,
            comment = resources.getString(R.string.dev_mock_user_bio_2),
            recentWorks = works.reversed(),
        ),
        UserSearchItem(
            userId = "0000002",
            userName = resources.getString(R.string.dev_mock_user_suffix_manga, appName),
            avatarUrl = LOCAL_APP_ICON_URI,
            comment = resources.getString(R.string.dev_mock_user_bio_3),
            recentWorks = listOf(works[1], works[2], works[0]),
        ),
    )
}

internal fun buildMockPixivision(resources: Resources): List<PixivisionSummary> {
    val category = resources.getString(R.string.dev_mock_pixivision_category)
    return listOf(
        PixivisionSummary(
            id = "9001",
            title = resources.getString(R.string.dev_mock_pixivision_1),
            category = category,
            categorySlug = "spotlight",
            coverUrl = proceduralArtworkUri(5),
            date = "2026.12.01",
        ),
        PixivisionSummary(
            id = "9002",
            title = resources.getString(R.string.dev_mock_pixivision_2),
            category = category,
            categorySlug = "spotlight",
            coverUrl = proceduralArtworkUri(3),
            date = "2026.12.01",
        ),
    )
}

internal fun buildMockAuthorProfile(
    resources: Resources,
    appName: String,
): UserProfile = UserProfile(
    id = MOCK_UID,
    name = appName,
    avatarUrl = LOCAL_APP_ICON_URI,
    backgroundUrl = proceduralArtworkUri(0),
    // Sample platform URLs purely for offline chip styling; external links stay intercepted.
    comment = buildString {
        appendLine(resources.getString(R.string.dev_mock_author_bio_intro))
        appendLine("https://x.com/huiguang_pixiv")
        appendLine("https://afdian.com/a/huiguang")
        appendLine("https://huiguang.fanbox.cc")
        appendLine("https://skeb.jp/@huiguang")
        appendLine("https://huiguang.booth.pm")
        appendLine("https://youtube.com/@huiguang")
        appendLine("https://github.com/silorny/Huiguang-Pixiv")
        appendLine("https://space.bilibili.com/1")
        appendLine("https://instagram.com/huiguang")
        appendLine("https://twitch.tv/huiguang")
        appendLine("https://patreon.com/huiguang")
        appendLine("https://fantia.jp/huiguang")
        appendLine("https://unifans.io/huiguang")
        appendLine("https://bsky.app/profile/huiguang")
        appendLine("https://ko-fi.com/huiguang")
        appendLine("https://weibo.com/u/1")
        appendLine("https://marshmallow-qa.com/huiguang")
        appendLine("https://lit.link/huiguang")
    }.trim(),
    following = 34,
    mypixivCount = 12,
    premium = true,
    webpage = "https://www.pixiv.net/users/0000000",
    isFollowed = true,
)

internal fun buildMockDetail(
    resources: Resources,
    appName: String,
    works: List<SearchItem>,
): Pair<IllustDetail, List<IllustPage>> {
    val tags = listOf(
        resources.getString(R.string.dev_mock_tag_original),
        resources.getString(R.string.dev_mock_tag_girl),
        resources.getString(R.string.dev_mock_tag_landscape),
        resources.getString(R.string.dev_mock_tag_light),
    )
    val detail = IllustDetail(
        id = MOCK_UID,
        title = resources.getString(R.string.dev_mock_detail_title),
        userId = MOCK_UID,
        userName = appName,
        thumbUrl = proceduralArtworkUri(1),
        previewUrl = proceduralArtworkUri(1),
        originalUrl = proceduralArtworkUri(1),
        pageCount = 2,
        illustType = 0,
        xRestrict = 2,
        width = 750,
        height = 1000,
        tags = tags,
        bookmarkCount = 1280,
        likeCount = 960,
        viewCount = 15420,
        createDate = "2026-12-01T00:00:00+09:00",
        description = resources.getString(R.string.dev_mock_detail_desc),
        userAvatarUrl = LOCAL_APP_ICON_URI,
        bookmarkId = null,
        authorNeighborWorks = works,
        smallUrl = proceduralArtworkUri(1),
        aiType = 2,
    )
    val pages = listOf(
        IllustPage(proceduralArtworkUri(1), proceduralArtworkUri(1), 750, 1000, proceduralArtworkUri(1)),
        IllustPage(proceduralArtworkUri(7), proceduralArtworkUri(7), 1000, 750, proceduralArtworkUri(7)),
    )
    return detail to pages
}
