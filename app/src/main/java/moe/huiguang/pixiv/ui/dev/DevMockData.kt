/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.dev

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.CommentEmoji
import moe.huiguang.pixiv.data.model.CommentPage
import moe.huiguang.pixiv.data.model.CommentStamp
import moe.huiguang.pixiv.data.model.CommentUser
import moe.huiguang.pixiv.data.model.CommentWriteResult
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.IllustDetail
import moe.huiguang.pixiv.data.model.IllustPage
import moe.huiguang.pixiv.data.model.PixivComment
import moe.huiguang.pixiv.data.model.PixivisionSummary
import moe.huiguang.pixiv.data.model.SearchCategory
import moe.huiguang.pixiv.data.model.SearchItem
import moe.huiguang.pixiv.data.model.UserProfile
import moe.huiguang.pixiv.data.model.UserSearchItem
import moe.huiguang.pixiv.design.components.LOCAL_APP_ICON_URI
import moe.huiguang.pixiv.design.components.proceduralArtworkUri
import moe.huiguang.pixiv.ui.comments.CommentPreview
import moe.huiguang.pixiv.ui.comments.asSlugMap

internal const val MOCK_UID = "0000000"
internal const val MOCK_READER_UID = "9999999"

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
        appendLine("https://github.com/silorny/Hikari-Pixiv")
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

private object MockCommentAssets {
    private val uriCache = ConcurrentHashMap<String, String>()

    fun avatarUri(seed: Int): String = uriCache.getOrPut("avatar:$seed") {
        val bgColors = intArrayOf(
            0xFFD8E6FF.toInt(),
            0xFFFFE0EC.toInt(),
            0xFFDFF6EA.toInt(),
            0xFFFFF0D4.toInt(),
            0xFFE9E0FF.toInt(),
            0xFFD6F4F9.toInt(),
            0xFFFFE4D8.toInt(),
            0xFFE5F2D6.toInt(),
        )
        val hairColors = intArrayOf(
            0xFF3E4C6B.toInt(),
            0xFF9C516A.toInt(),
            0xFF3F6A58.toInt(),
            0xFF8C5B32.toInt(),
            0xFF5A4C82.toInt(),
            0xFF2D657A.toInt(),
            0xFF8A4A3D.toInt(),
            0xFF4B5E3F.toInt(),
        )
        val idx = ((seed % bgColors.size) + bgColors.size) % bgColors.size
        encodePng(96, 96) { canvas, size ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = bgColors[idx]
            canvas.drawRect(0f, 0f, size, size, paint)

            // Back hair / shoulders
            paint.color = hairColors[idx]
            canvas.drawOval(RectF(size * 0.20f, size * 0.58f, size * 0.80f, size * 1.12f), paint)
            canvas.drawCircle(size * 0.5f, size * 0.42f, size * 0.26f, paint)

            // Face
            paint.color = 0xFFFFF1E6.toInt()
            canvas.drawCircle(size * 0.5f, size * 0.46f, size * 0.20f, paint)

            // Bangs
            paint.color = hairColors[idx]
            canvas.drawArc(RectF(size * 0.28f, size * 0.20f, size * 0.72f, size * 0.48f), 180f, 180f, true, paint)

            // Eyes & blush
            paint.color = 0xFFFF9EB5.toInt()
            canvas.drawCircle(size * 0.37f, size * 0.50f, size * 0.036f, paint)
            canvas.drawCircle(size * 0.63f, size * 0.50f, size * 0.036f, paint)
            paint.color = 0xFF2A2D34.toInt()
            canvas.drawCircle(size * 0.41f, size * 0.46f, size * 0.025f, paint)
            canvas.drawCircle(size * 0.59f, size * 0.46f, size * 0.025f, paint)
        }
    }

    fun emojiUri(kind: Int): String = uriCache.getOrPut("emoji:$kind") {
        val accentColors = intArrayOf(
            0xFFFFC845.toInt(),
            0xFFFF93B0.toInt(),
            0xFF6BB7FF.toInt(),
            0xFFA38BFF.toInt(),
            0xFF6FD3A6.toInt(),
            0xFFFF9F68.toInt(),
        )
        val idx = ((kind % accentColors.size) + accentColors.size) % accentColors.size
        encodePng(84, 84) { canvas, size ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF3A302C.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3.2f
                strokeCap = Paint.Cap.ROUND
            }
            when (kind % 12) {
                2, 9 -> {
                    // Heart / love badge
                    p.color = 0xFFFF5C8A.toInt()
                    val path = Path().apply {
                        moveTo(size * 0.5f, size * 0.78f)
                        cubicTo(size * 0.14f, size * 0.54f, size * 0.16f, size * 0.22f, size * 0.5f, size * 0.36f)
                        cubicTo(size * 0.84f, size * 0.22f, size * 0.86f, size * 0.54f, size * 0.5f, size * 0.78f)
                        close()
                    }
                    canvas.drawPath(path, p)
                }
                3, 8 -> {
                    // Golden star / sparkle
                    p.color = 0xFFFFC833.toInt()
                    val path = Path().apply {
                        moveTo(size * 0.5f, size * 0.10f)
                        lineTo(size * 0.61f, size * 0.37f)
                        lineTo(size * 0.90f, size * 0.38f)
                        lineTo(size * 0.67f, size * 0.56f)
                        lineTo(size * 0.75f, size * 0.84f)
                        lineTo(size * 0.50f, size * 0.68f)
                        lineTo(size * 0.25f, size * 0.84f)
                        lineTo(size * 0.33f, size * 0.56f)
                        lineTo(size * 0.10f, size * 0.38f)
                        lineTo(size * 0.39f, size * 0.37f)
                        close()
                    }
                    canvas.drawPath(path, p)
                    canvas.drawPath(path, outline)
                }
                else -> {
                    // Expressive Pixiv-style chibi face
                    p.color = accentColors[idx]
                    canvas.drawCircle(size * 0.5f, size * 0.52f, size * 0.36f, p)
                    p.color = 0xFFFFF8EC.toInt()
                    canvas.drawCircle(size * 0.5f, size * 0.55f, size * 0.29f, p)
                    canvas.drawCircle(size * 0.5f, size * 0.52f, size * 0.36f, outline)

                    // Blush
                    p.color = 0xFFFF8DAA.toInt()
                    canvas.drawCircle(size * 0.32f, size * 0.58f, size * 0.055f, p)
                    canvas.drawCircle(size * 0.68f, size * 0.58f, size * 0.055f, p)

                    // Eyes + mouth variant
                    p.color = 0xFF3A302C.toInt()
                    when (kind % 4) {
                        0 -> {
                            canvas.drawArc(RectF(size * 0.31f, size * 0.43f, size * 0.43f, size * 0.53f), 180f, 180f, false, outline)
                            canvas.drawArc(RectF(size * 0.57f, size * 0.43f, size * 0.69f, size * 0.53f), 180f, 180f, false, outline)
                            canvas.drawArc(RectF(size * 0.42f, size * 0.56f, size * 0.58f, size * 0.68f), 0f, 180f, false, outline)
                        }
                        1 -> {
                            canvas.drawCircle(size * 0.38f, size * 0.49f, size * 0.042f, p)
                            canvas.drawArc(RectF(size * 0.56f, size * 0.45f, size * 0.68f, size * 0.54f), 180f, 180f, false, outline)
                            canvas.drawArc(RectF(size * 0.43f, size * 0.58f, size * 0.57f, size * 0.68f), 0f, 180f, false, outline)
                        }
                        2 -> {
                            canvas.drawCircle(size * 0.38f, size * 0.49f, size * 0.045f, p)
                            canvas.drawCircle(size * 0.62f, size * 0.49f, size * 0.045f, p)
                            canvas.drawCircle(size * 0.50f, size * 0.63f, size * 0.045f, outline)
                        }
                        else -> {
                            canvas.drawCircle(size * 0.38f, size * 0.49f, size * 0.04f, p)
                            canvas.drawCircle(size * 0.62f, size * 0.49f, size * 0.04f, p)
                            canvas.drawLine(size * 0.43f, size * 0.63f, size * 0.57f, size * 0.63f, outline)
                        }
                    }
                }
            }
        }
    }

    fun stampUri(id: Int): String = uriCache.getOrPut("stamp:$id") {
        val palettes = listOf(
            0xFFFFE4EC.toInt() to 0xFFFFB5C8.toInt(),
            0xFFDDF1FF.toInt() to 0xFF9ED4FF.toInt(),
            0xFFE2F7EA.toInt() to 0xFF9EE4BA.toInt(),
            0xFFFFF1D6.toInt() to 0xFFFFD085.toInt(),
            0xFFECE2FF.toInt() to 0xFFC5A8FF.toInt(),
            0xFFD9F7FA.toInt() to 0xFF93E3EC.toInt(),
            0xFFFFE8DC.toInt() to 0xFFFFBE9C.toInt(),
            0xFFF1F5D8.toInt() to 0xFFCDE189.toInt(),
        )
        val idx = ((id - 101) % palettes.size + palettes.size) % palettes.size
        val (topColor, bottomColor) = palettes[idx]
        encodePng(160, 160) { canvas, size ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, topColor, bottomColor, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f, 0f, size, size), 28f, 28f, bgPaint)

            // Sticker mascot face
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF3E3538.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 4.2f
                strokeCap = Paint.Cap.ROUND
            }
            // Ears
            canvas.drawCircle(size * 0.34f, size * 0.30f, size * 0.10f, whitePaint)
            canvas.drawCircle(size * 0.66f, size * 0.30f, size * 0.10f, whitePaint)
            canvas.drawCircle(size * 0.34f, size * 0.30f, size * 0.10f, strokePaint)
            canvas.drawCircle(size * 0.66f, size * 0.30f, size * 0.10f, strokePaint)

            // Head
            canvas.drawOval(RectF(size * 0.22f, size * 0.28f, size * 0.78f, size * 0.80f), whitePaint)
            canvas.drawOval(RectF(size * 0.22f, size * 0.28f, size * 0.78f, size * 0.80f), strokePaint)

            // Cheeks
            val blush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF88AB.toInt() }
            canvas.drawCircle(size * 0.34f, size * 0.60f, size * 0.055f, blush)
            canvas.drawCircle(size * 0.66f, size * 0.60f, size * 0.055f, blush)

            // Eyes & smile variants
            val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3E3538.toInt() }
            when (id % 4) {
                0 -> {
                    canvas.drawCircle(size * 0.40f, size * 0.51f, size * 0.042f, eyePaint)
                    canvas.drawCircle(size * 0.60f, size * 0.51f, size * 0.042f, eyePaint)
                    canvas.drawArc(RectF(size * 0.44f, size * 0.57f, size * 0.56f, size * 0.66f), 0f, 180f, false, strokePaint)
                }
                1 -> {
                    canvas.drawArc(RectF(size * 0.35f, size * 0.48f, size * 0.45f, size * 0.54f), 180f, 180f, false, strokePaint)
                    canvas.drawArc(RectF(size * 0.55f, size * 0.48f, size * 0.65f, size * 0.54f), 180f, 180f, false, strokePaint)
                    canvas.drawArc(RectF(size * 0.43f, size * 0.57f, size * 0.57f, size * 0.67f), 0f, 180f, false, strokePaint)
                }
                2 -> {
                    canvas.drawCircle(size * 0.40f, size * 0.51f, size * 0.042f, eyePaint)
                    canvas.drawArc(RectF(size * 0.55f, size * 0.48f, size * 0.65f, size * 0.54f), 180f, 180f, false, strokePaint)
                    canvas.drawCircle(size * 0.50f, size * 0.62f, size * 0.036f, blush)
                }
                else -> {
                    canvas.drawCircle(size * 0.40f, size * 0.51f, size * 0.045f, eyePaint)
                    canvas.drawCircle(size * 0.60f, size * 0.51f, size * 0.045f, eyePaint)
                    canvas.drawLine(size * 0.44f, size * 0.61f, size * 0.56f, size * 0.61f, strokePaint)
                }
            }

            // Decorative star sparkle corner
            val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
            canvas.drawCircle(size * 0.81f, size * 0.21f, 7f, sparklePaint)
            canvas.drawCircle(size * 0.20f, size * 0.78f, 5f, sparklePaint)
        }
    }

    private fun encodePng(width: Int, height: Int, draw: (Canvas, Float) -> Unit): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap), width.toFloat())
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        bitmap.recycle()
        return "data:image/png;base64,${Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)}"
    }
}

internal fun buildMockCommentEmojis(): List<CommentEmoji> {
    val slugs = listOf(
        "(normal)", "(happy)", "(love)", "(sparkle)",
        "(cry)", "(wink)", "(shock)", "(tea)",
        "(star)", "(heart)", "(cat)", "(cheer)",
    )
    return slugs.mapIndexed { index, slug ->
        CommentEmoji(slug = slug, url = MockCommentAssets.emojiUri(index))
    }
}

internal fun buildMockCommentStamps(): List<CommentStamp> = (101..108).map { id ->
    CommentStamp(id = id, url = MockCommentAssets.stampUri(id))
}

internal class MockCommentSession(private val appName: String) {
    private val emojiList = buildMockCommentEmojis()
    private val stampList = buildMockCommentStamps()
    val emojisMap: Map<String, String> = emojiList.asSlugMap()
    private var nextId = 900

    private val authorUser = CommentUser(MOCK_UID, appName, MockCommentAssets.avatarUri(5))
    private val readerUser = CommentUser(MOCK_READER_UID, "Hikari Tester", MockCommentAssets.avatarUri(4))
    private val stampsById = stampList.associateBy { it.id }

    private val roots = mutableListOf(
        PixivComment(
            id = "mock_c_1",
            text = "光影层次和空气感太绝了！细节满满 (happy)(sparkle)",
            date = "2026-12-18T19:45:00+09:00",
            user = CommentUser("8001", "Akileaf", MockCommentAssets.avatarUri(0)),
            hasReplies = true,
        ),
        PixivComment(
            id = "mock_c_2",
            text = "",
            date = "2026-12-18T18:20:00+09:00",
            user = CommentUser("8002", "Q", MockCommentAssets.avatarUri(3)),
            stampId = 101,
            stampUrl = stampsById.getValue(101).url,
        ),
        PixivComment(
            id = "mock_c_3",
            text = "构图与色彩氛围都很柔和，先收藏慢慢欣赏 (cheer)(heart)",
            date = "2026-12-18T17:10:00+09:00",
            user = readerUser,
            isOwn = true,
        ),
        PixivComment(
            id = "mock_c_4",
            text = "欢迎在评论区聊聊构图或配色想法 (tea)",
            date = "2026-12-18T15:30:00+09:00",
            user = authorUser,
            hasReplies = true,
        ),
        PixivComment(
            id = "mock_c_5",
            text = "Nice lighting and soft glass highlights! (sparkle)",
            date = "2026-12-17T22:15:00+09:00",
            user = CommentUser("8005", "Ren", MockCommentAssets.avatarUri(5)),
        ),
        PixivComment(
            id = "mock_c_6",
            text = "整体笔触好细腻，特别是头发高光和远景云层的层次过渡，反复看了好几遍 (cry)(love)",
            date = "2026-12-17T19:05:00+09:00",
            user = CommentUser("8006", "七海", MockCommentAssets.avatarUri(6)),
        ),
        PixivComment(
            id = "mock_c_7",
            text = "",
            date = "2026-12-17T12:40:00+09:00",
            user = CommentUser("8007", "Tsubasa", MockCommentAssets.avatarUri(7)),
            stampId = 105,
            stampUrl = stampsById.getValue(105).url,
        ),
        PixivComment(
            id = "mock_c_8",
            text = "打卡留念，期待后续更多系列作品更新 (normal)",
            date = "2026-12-16T20:10:00+09:00",
            user = CommentUser("8008", "Sora", MockCommentAssets.avatarUri(2)),
        ),
    )

    private val replies = mutableMapOf(
        "mock_c_1" to mutableListOf(
            PixivComment(
                id = "mock_c_1_r1",
                text = "谢谢喜欢！这次刻意加强了逆光边缘的通透感 (love)",
                date = "2026-12-18T19:52:00+09:00",
                user = authorUser,
                parentCommentId = "mock_c_1",
                parentUser = CommentUser("8001", "Akileaf", MockCommentAssets.avatarUri(0)),
            ),
            PixivComment(
                id = "mock_c_1_r2",
                text = "同感！放大看衣褶高光超精致 (star)",
                date = "2026-12-18T20:04:00+09:00",
                user = CommentUser("8003", "A", MockCommentAssets.avatarUri(1)),
                parentCommentId = "mock_c_1_r1",
                parentUser = authorUser,
            ),
            PixivComment(
                id = "mock_c_1_r3",
                text = "",
                date = "2026-12-18T20:18:00+09:00",
                user = CommentUser("8004", "Kazu", MockCommentAssets.avatarUri(2)),
                parentCommentId = "mock_c_1",
                parentUser = CommentUser("8001", "Akileaf", MockCommentAssets.avatarUri(0)),
                stampId = 102,
                stampUrl = stampsById.getValue(102).url,
            ),
        ),
        "mock_c_4" to mutableListOf(
            PixivComment(
                id = "mock_c_4_r1",
                text = "背景色调和前景人物的对比很自然，视觉重心一眼就抓住了 (wink)",
                date = "2026-12-18T16:02:00+09:00",
                user = CommentUser("8009", "Mio", MockCommentAssets.avatarUri(4)),
                parentCommentId = "mock_c_4",
                parentUser = authorUser,
            ),
            PixivComment(
                id = "mock_c_4_r2",
                text = "收到～后续还会尝试更多黄昏光影系列 (cat)",
                date = "2026-12-18T16:15:00+09:00",
                user = authorUser,
                parentCommentId = "mock_c_4_r1",
                parentUser = CommentUser("8009", "Mio", MockCommentAssets.avatarUri(4)),
            ),
        ),
    )

    fun emojis(): List<CommentEmoji> = emojiList

    fun stamps(): List<CommentStamp> = stampList

    fun preview(): CommentPreview = CommentPreview(signedIn = true).apply {
        request = 1
        first = roots.firstOrNull()
        total = roots.size + replies.values.sumOf { it.size }
        hint = null
        emojiMap = emojisMap
    }

    fun fetch(@Suppress("UNUSED_PARAMETER") cursor: String?, parent: String?): CommentPage =
        if (parent == null) {
            CommentPage(
                comments = roots.toList(),
                nextCursor = null,
                total = roots.size + replies.values.sumOf { it.size },
            )
        } else {
            CommentPage(
                comments = replies[parent]?.toList().orEmpty(),
                nextCursor = null,
                total = null,
            )
        }

    fun post(text: String, parent: String?, @Suppress("UNUSED_PARAMETER") account: String, stampId: Int?): CommentWriteResult {
        val stamp = stampId?.let { stampsById[it] }
        val now = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())
        val parentRoot = parent?.let { findRootId(it) }
        val parentAuthor = parent?.let { findComment(it)?.user }
        val created = PixivComment(
            id = "mock_c_${nextId++}",
            text = if (stamp != null) "" else text,
            date = now,
            user = readerUser,
            parentCommentId = parent,
            parentUser = parentAuthor,
            isOwn = true,
            stampId = stamp?.id,
            stampUrl = stamp?.url.orEmpty(),
        )
        if (parentRoot == null) {
            roots.add(0, created)
        } else {
            val thread = replies.getOrPut(parentRoot) { mutableListOf() }
            thread.add(0, created)
            val rootIdx = roots.indexOfFirst { it.id == parentRoot }
            if (rootIdx >= 0 && !roots[rootIdx].hasReplies) {
                roots[rootIdx] = roots[rootIdx].copy(hasReplies = true)
            }
        }
        return CommentWriteResult.Success(created)
    }

    fun delete(id: String, @Suppress("UNUSED_PARAMETER") account: String): CommentWriteResult {
        roots.removeAll { it.id == id }
        replies.remove(id)
        replies.forEach { (rootId, list) ->
            if (list.removeAll { it.id == id } && list.isEmpty()) {
                val rootIdx = roots.indexOfFirst { it.id == rootId }
                if (rootIdx >= 0) {
                    roots[rootIdx] = roots[rootIdx].copy(hasReplies = false)
                }
            }
        }
        return CommentWriteResult.Success(null)
    }

    private fun findRootId(targetId: String): String? {
        if (roots.any { it.id == targetId }) return targetId
        return replies.entries.firstOrNull { (_, list) -> list.any { it.id == targetId } }?.key
    }

    private fun findComment(id: String): PixivComment? =
        roots.firstOrNull { it.id == id }
            ?: replies.values.asSequence().flatten().firstOrNull { it.id == id }
}
