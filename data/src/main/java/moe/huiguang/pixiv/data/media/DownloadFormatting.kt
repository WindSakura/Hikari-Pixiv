/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.media

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Subfolder organization strategies applied when auto-folder creation is enabled. */
enum class DownloadFolderRule(val key: String) {
    BY_ARTIST("artist"),
    BY_ARTIST_ID("artist_id"),
    BY_WORK("work"),
    BY_ARTIST_WORK("artist_work"),
    BY_TYPE("type"),
    BY_MONTH("month"),
    ;

    companion object {
        fun fromKey(value: String?): DownloadFolderRule =
            entries.firstOrNull { it.key == value } ?: BY_ARTIST_WORK
    }
}

enum class DownloadTaskStatus {
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    FAILED,
}

/** Persisted record of a finished or failed download entry shown in Download History. */
data class DownloadHistoryRecord(
    val id: String,
    val workId: String,
    val kind: String,
    val illustType: Int = 0,
    val title: String,
    val userName: String,
    val userId: String = "",
    val thumbUrl: String = "",
    val xRestrict: Int = 0,
    val aiType: Int = 0,
    val completedCount: Int,
    val totalCount: Int,
    val status: String,
    val savedUris: List<String> = emptyList(),
    val lastPath: String = "",
    val error: String = "",
    val createdAt: Long,
    val fileFingerprints: List<VerifiedFileFingerprint> = emptyList(),
    val integrityState: String = INTEGRITY_UNCHECKED,
) {
    companion object {
        const val STATUS_COMPLETED = "completed"
        const val STATUS_FAILED = "failed"
        const val STATUS_CANCELLED = "cancelled"

        const val INTEGRITY_UNCHECKED = "unchecked"
        const val INTEGRITY_VERIFIED = "verified"
        const val INTEGRITY_MISSING = "missing"
        const val INTEGRITY_MODIFIED = "modified"
    }
}

/**
 * Formats downloadable filenames and archive subfolders according to user preferences.
 */
object DownloadNameFormatter {

    const val DEFAULT_TEMPLATE = "{user_name}_{illust_id}_p{page}"

    const val SAMPLE_WORK_ID = "12345678"
    const val SAMPLE_PAGE = 0
    const val SAMPLE_TITLE = "星屑の記憶 - 夜の街並み"
    const val SAMPLE_USER_ID = "1234567"
    const val SAMPLE_USER_NAME = "Mochizuki"

    fun formatFileName(
        template: String,
        workId: String,
        pageIndex: Int,
        title: String,
        userId: String,
        userName: String,
        extension: String,
    ): String {
        val rawTemplate = template.trim().ifEmpty { DEFAULT_TEMPLATE }
        val substituted = rawTemplate
            .replace("{illust_id}", workId)
            .replace("{作品ID}", workId)
            .replace("{page}", pageIndex.toString())
            .replace("{分P序号}", pageIndex.toString())
            .replace("{分P序號}", pageIndex.toString())
            .replace("{title}", title.ifBlank { workId })
            .replace("{标题}", title.ifBlank { workId })
            .replace("{標題}", title.ifBlank { workId })
            .replace("{user_id}", userId.ifBlank { "0" })
            .replace("{使用者ID}", userId.ifBlank { "0" })
            .replace("{user_name}", userName.ifBlank { userId.ifBlank { "unknown" } })
            .replace("{画师名}", userName.ifBlank { userId.ifBlank { "unknown" } })
            .replace("{畫師名}", userName.ifBlank { userId.ifBlank { "unknown" } })

        val ext = extension.trim().trimStart('.').ifEmpty { "jpg" }
        val withoutDuplicateExt = if (substituted.endsWith(".$ext", ignoreCase = true)) {
            substituted.dropLast(ext.length + 1)
        } else {
            substituted
        }
        val cleanBase = ImageDownloader.safeName(
            withoutDuplicateExt,
            fallback = "pixiv_${workId}_p$pageIndex",
        )
        return "$cleanBase.$ext"
    }

    fun subfolderSegments(
        autoCreateFolder: Boolean,
        rule: DownloadFolderRule,
        workId: String,
        title: String,
        userId: String,
        userName: String,
        typeLabel: String,
        timestampMs: Long = System.currentTimeMillis(),
    ): List<String> {
        if (!autoCreateFolder) return emptyList()
        val artistSeg = ImageDownloader.safeName(
            userName.ifBlank { userId },
            fallback = userId.ifBlank { "artist" },
        )
        val artistIdSeg = ImageDownloader.safeName(
            "${userName.ifBlank { "artist" }}_${userId.ifBlank { "0" }}",
            fallback = userId.ifBlank { "artist" },
        )
        val workSeg = ImageDownloader.safeName(
            "${workId}_${title.ifBlank { workId }}",
            fallback = workId,
        )
        val typeSeg = ImageDownloader.safeName(typeLabel, fallback = "Illust")
        val monthSeg = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(timestampMs))

        return when (rule) {
            DownloadFolderRule.BY_ARTIST -> listOf(artistSeg)
            DownloadFolderRule.BY_ARTIST_ID -> listOf(artistIdSeg)
            DownloadFolderRule.BY_WORK -> listOf(workSeg)
            DownloadFolderRule.BY_ARTIST_WORK -> listOf(artistSeg, workSeg)
            DownloadFolderRule.BY_TYPE -> listOf(typeSeg)
            DownloadFolderRule.BY_MONTH -> listOf(monthSeg)
        }
    }

    fun insertToken(
        text: String,
        selectionStart: Int,
        selectionEnd: Int,
        token: String,
    ): Pair<String, Int> {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val updated = buildString(text.length + token.length) {
            append(text, 0, start)
            append(token)
            append(text, end, text.length)
        }
        return updated to (start + token.length)
    }

    fun extensionOfUrl(url: String): String {
        val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png", "jpg", "jpeg", "gif", "webp" -> ext
            else -> "jpg"
        }
    }
}
