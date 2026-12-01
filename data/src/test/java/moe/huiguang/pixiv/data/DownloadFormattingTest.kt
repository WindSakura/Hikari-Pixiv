package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.media.DownloadFolderRule
import moe.huiguang.pixiv.data.media.DownloadHistoryRecord
import moe.huiguang.pixiv.data.media.DownloadManager
import moe.huiguang.pixiv.data.media.DownloadNameFormatter
import moe.huiguang.pixiv.data.media.OfflineIllustRecord
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.IllustDetail
import moe.huiguang.pixiv.data.model.IllustPage
import moe.huiguang.pixiv.data.store.InMemoryKeyValueStore
import moe.huiguang.pixiv.data.store.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DownloadFormattingTest {

    @Test
    fun `formatFileName applies default and custom templates cleanly`() {
        assertEquals(
            "Mochizuki_12345678_p0.jpg",
            DownloadNameFormatter.formatFileName(
                template = "",
                workId = "12345678",
                pageIndex = 0,
                title = "星屑の記憶",
                userId = "1234567",
                userName = "Mochizuki",
                extension = "jpg",
            ),
        )
        assertEquals(
            "12345678_p2_Title_Clean.png",
            DownloadNameFormatter.formatFileName(
                template = "{illust_id}_p{page}_{title}",
                workId = "12345678",
                pageIndex = 2,
                title = "Title:Clean",
                userId = "1234567",
                userName = "Mochizuki",
                extension = "png",
            ),
        )
        assertEquals(
            "Mochizuki_1234567_p1.webp",
            DownloadNameFormatter.formatFileName(
                template = "{畫師名}_{使用者ID}_p{分P序號}",
                workId = "12345678",
                pageIndex = 1,
                title = "Title",
                userId = "1234567",
                userName = "Mochizuki",
                extension = "webp",
            ),
        )
    }

    @Test
    fun `subfolderSegments computes all six preset folder rules`() {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 2, 12, 0, 0)
        }
        val ts = cal.timeInMillis

        assertEquals(
            emptyList<String>(),
            DownloadNameFormatter.subfolderSegments(false, DownloadFolderRule.BY_ARTIST, "1", "T", "2", "Artist", "插画", ts),
        )
        assertEquals(
            listOf("Mochizuki"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_ARTIST, "12345678", "星屑", "1234567", "Mochizuki", "插画", ts),
        )
        assertEquals(
            listOf("Mochizuki_1234567"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_ARTIST_ID, "12345678", "星屑", "1234567", "Mochizuki", "插画", ts),
        )
        assertEquals(
            listOf("12345678_星屑"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_WORK, "12345678", "星屑", "1234567", "Mochizuki", "插画", ts),
        )
        assertEquals(
            listOf("Mochizuki", "12345678_星屑"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_ARTIST_WORK, "12345678", "星屑", "1234567", "Mochizuki", "插画", ts),
        )
        assertEquals(
            listOf("漫画"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_TYPE, "12345678", "星屑", "1234567", "Mochizuki", "漫画", ts),
        )
        assertEquals(
            listOf("2026-12"),
            DownloadNameFormatter.subfolderSegments(true, DownloadFolderRule.BY_MONTH, "12345678", "星屑", "1234567", "Mochizuki", "插画", ts),
        )
    }

    @Test
    fun `SettingsStore persists download prefs, concurrency clamping, and history`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        store.setProcessTextEnabled(false)
        store.setExternalAppLinksEnabled(false)
        store.setDownloadNameFormat("{illust_id}_{page}")
        store.setDownloadAutoFolder(false)
        store.setDownloadFolderRule(DownloadFolderRule.BY_MONTH)
        store.setDownloadConcurrency(99)
        store.recordDownloadHistory(
            DownloadHistoryRecord(
                id = "illust_100_1",
                workId = "100",
                kind = HistoryEntry.KIND_ILLUST,
                illustType = 0,
                title = "Sample",
                userName = "Artist",
                userId = "42",
                completedCount = 2,
                totalCount = 2,
                status = DownloadHistoryRecord.STATUS_COMPLETED,
                savedUris = listOf("content://media/external/downloads/1"),
                lastPath = "/storage/emulated/0/Download/Hikari/2026-12/100_0.jpg",
                createdAt = 12345L,
            ),
        )

        val reloaded = SettingsStore(kv)
        assertEquals(false, reloaded.current.processTextEnabled)
        assertEquals(false, reloaded.current.externalAppLinksEnabled)
        assertEquals("{illust_id}_{page}", reloaded.current.downloadNameFormat)
        assertEquals(false, reloaded.current.downloadAutoFolder)
        assertEquals(DownloadFolderRule.BY_MONTH, reloaded.current.downloadFolderRule)
        assertEquals(SettingsStore.MAX_DOWNLOAD_CONCURRENCY, reloaded.current.downloadConcurrency)
        assertEquals(1, reloaded.current.downloadHistory.size)
        assertEquals("Sample", reloaded.current.downloadHistory.first().title)

        assertTrue(DownloadManager.formatSpeed(3_200_000L).contains("MB/s"))
        assertEquals("0 B/s", DownloadManager.formatSpeed(0L))
    }

    @Test
    fun `OfflineIllustRecord resolvedPages prefers local URIs and handles missing pages`() {
        val detail = IllustDetail(
            id = "117702221",
            title = "Sample",
            userId = "42",
            userName = "Artist",
            thumbUrl = "https://example.com/thumb.jpg",
            previewUrl = "https://example.com/regular_p0.jpg",
            originalUrl = "https://example.com/orig_p0.jpg",
            pageCount = 2,
            illustType = 0,
            xRestrict = 0,
            width = 1000,
            height = 1500,
            tags = emptyList(),
            bookmarkCount = 0,
            likeCount = 0,
            viewCount = 0,
            createDate = "",
            smallUrl = "https://example.com/small_p0.jpg",
        )
        val record = OfflineIllustRecord(
            detail = detail,
            pages = listOf(
                IllustPage("https://example.com/r0.jpg", "https://example.com/o0.jpg", 1000, 1500, "https://example.com/s0.jpg"),
                IllustPage("https://example.com/r1.jpg", "https://example.com/o1.jpg", 1200, 630, "https://example.com/s1.jpg"),
            ),
            localPageUris = mapOf(
                0 to "content://media/external/downloads/25129",
                1 to "content://media/external/downloads/25128",
            ),
            updatedAt = 1L,
        )
        val resolved = record.resolvedPages()
        assertEquals(2, resolved.size)
        assertEquals("content://media/external/downloads/25129", resolved[0].originalUrl)
        assertEquals("content://media/external/downloads/25129", resolved[0].regularUrl)
        assertEquals("content://media/external/downloads/25129", resolved[0].smallUrl)
        assertEquals(1000, resolved[0].width)
        assertEquals("content://media/external/downloads/25128", resolved[1].originalUrl)

        val fallbackOrder = DownloadManager.indexUrisByPage(
            uris = listOf("content://d/25128", "content://d/25129"),
            resolveDisplayName = { uri ->
                when (uri) {
                    "content://d/25128" -> "逆流茶会_117702221_p1.jpg"
                    "content://d/25129" -> "逆流茶会_117702221_p0.jpg"
                    else -> null
                }
            },
        )
        assertEquals(
            mapOf(0 to "content://d/25129", 1 to "content://d/25128"),
            fallbackOrder,
        )
    }
}
