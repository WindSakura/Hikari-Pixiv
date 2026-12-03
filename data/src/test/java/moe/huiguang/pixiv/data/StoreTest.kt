package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.ReaderBookmark
import moe.huiguang.pixiv.data.model.ReadingMark
import moe.huiguang.pixiv.data.model.uncropThumb
import moe.huiguang.pixiv.data.media.ImageDownloader
import moe.huiguang.pixiv.data.store.AppLanguage
import moe.huiguang.pixiv.data.store.ChineseScriptMode
import moe.huiguang.pixiv.data.store.ContentBadgeKind
import moe.huiguang.pixiv.data.store.ContentFilter
import moe.huiguang.pixiv.data.store.ContentFilterPolicy
import moe.huiguang.pixiv.data.store.FavoriteStore
import moe.huiguang.pixiv.data.store.ImageQuality
import moe.huiguang.pixiv.data.store.InMemoryKeyValueStore
import moe.huiguang.pixiv.data.store.PaperTheme
import moe.huiguang.pixiv.data.store.ReaderFontFamily
import moe.huiguang.pixiv.data.store.ReadingStore
import moe.huiguang.pixiv.data.store.SettingsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class StoreTest {

    private fun history(pid: String, kind: String = HistoryEntry.KIND_ILLUST, at: Long = 0) =
        HistoryEntry(pid = pid, kind = kind, title = "作品 $pid", thumbUrl = "", at = at)

    private fun mark(id: String, at: Long, block: Int = 3, total: Int = 10) =
        ReadingMark(novelId = id, title = "小説 $id", blockIndex = block, totalBlocks = total, updatedAt = at, bookmarked = false)

    // ------------------------------------------------------------- settings

    @Test
    fun `settings survive a new instance`() {
        val kv = InMemoryKeyValueStore()
        SettingsStore(kv).apply {
            saveSession("PHPSESSID=abc", "12345")
            setRevealR18(false)
            setLanguage(AppLanguage.TRADITIONAL_CHINESE_HK)
        }

        val reloaded = SettingsStore(kv).current
        assertEquals("PHPSESSID=abc", reloaded.session?.cookie)
        assertEquals("12345", reloaded.session?.userId)
        assertFalse(reloaded.revealR18)
        assertEquals(AppLanguage.TRADITIONAL_CHINESE_HK, reloaded.language)
    }

    @Test
    fun `logout clears the stored session`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        store.saveSession("PHPSESSID=abc", "12345")
        store.logout()
        assertNull(store.current.session)
        assertNull(SettingsStore(kv).current.session)
    }

    @Test
    fun `history is newest first and de-duplicated by pid and kind`() {
        val store = SettingsStore(InMemoryKeyValueStore())
        store.addHistory(history("1"))
        store.addHistory(history("2"))
        store.addHistory(history("1"))
        val list = store.current.history
        assertEquals(listOf("1", "2"), list.map { it.pid })
        assertEquals(2, list.size)
    }

    @Test
    fun `same pid as illust and novel are two entries`() {
        val store = SettingsStore(InMemoryKeyValueStore())
        store.addHistory(history("21962805", HistoryEntry.KIND_ILLUST))
        store.addHistory(history("21962805", HistoryEntry.KIND_NOVEL))
        assertEquals(2, store.current.history.size)
    }

    @Test
    fun `history is capped at sixty`() {
        val store = SettingsStore(InMemoryKeyValueStore())
        repeat(70) { store.addHistory(history(it.toString())) }
        assertEquals(60, store.current.history.size)
        assertEquals("69", store.current.history.first().pid)
    }

    @Test
    fun `removeHistory removes only matching pid and kind and persists`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        store.addHistory(history("100", HistoryEntry.KIND_ILLUST))
        store.addHistory(history("100", HistoryEntry.KIND_NOVEL))
        store.addHistory(history("200", HistoryEntry.KIND_ILLUST))

        store.removeHistory("100", HistoryEntry.KIND_ILLUST)

        val remaining = SettingsStore(kv).current.history
        assertEquals(2, remaining.size)
        assertFalse(remaining.any { it.pid == "100" && it.kind == HistoryEntry.KIND_ILLUST })
        assertTrue(remaining.any { it.pid == "100" && it.kind == HistoryEntry.KIND_NOVEL })
        assertTrue(remaining.any { it.pid == "200" && it.kind == HistoryEntry.KIND_ILLUST })
    }

    @Test
    fun `contour glow persists across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertTrue(store.current.contourGlow)

        store.setContourGlow(false)

        assertFalse(SettingsStore(kv).current.contourGlow)
    }

    @Test
    fun `viewer reading mode persists across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertTrue(store.current.viewerVertical)

        store.setViewerVertical(false)

        assertFalse(SettingsStore(kv).current.viewerVertical)
    }

    @Test
    fun `reader style survives a new instance`() {
        val kv = InMemoryKeyValueStore()
        SettingsStore(kv).apply {
            setReaderFontSize(21)
            setReaderWeight(700)
            setReaderIndent(false)
            setReaderPaperTheme(PaperTheme.SAGE)
            setReaderLineSpacing(2.2f)
        }

        val reader = SettingsStore(kv).current.reader
        assertEquals(21, reader.fontSize)
        assertEquals(700, reader.weight)
        assertFalse(reader.indent)
        assertEquals(PaperTheme.SAGE, reader.paperTheme)
        assertEquals(2.2f, reader.lineSpacing, 0.001f)
    }

    @Test
    fun `reader font size is clamped to the supported range`() {
        val store = SettingsStore(InMemoryKeyValueStore())
        store.setReaderFontSize(99)
        assertEquals(23, store.current.reader.fontSize)
        store.setReaderFontSize(1)
        assertEquals(13, store.current.reader.fontSize)
    }

    @Test
    fun `left handed preference persists across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertFalse(store.current.leftHanded)
        store.setLeftHanded(true)
        assertTrue(store.current.leftHanded)
        assertTrue(SettingsStore(kv).current.leftHanded)
    }

    @Test
    fun `content filter, quality tiers, and bottom scroll button persist across reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertEquals(ContentFilterPolicy.SHOW, store.current.r18Filter)
        assertEquals(ContentFilterPolicy.SHOW, store.current.r18gFilter)
        assertEquals(ContentFilterPolicy.SHOW, store.current.aiFilter)
        assertEquals(ImageQuality.LOW, store.current.waterfallQuality)
        assertEquals(ImageQuality.MEDIUM, store.current.listQuality)
        assertEquals(ImageQuality.MEDIUM, store.current.detailQuality)
        assertTrue(store.current.bottomBarScrollToTop)

        store.setR18Filter(ContentFilterPolicy.BLUR)
        store.setR18gFilter(ContentFilterPolicy.FILTER)
        store.setAiFilter(ContentFilterPolicy.BLUR)
        store.setWaterfallQuality(ImageQuality.HIGH)
        store.setListQuality(ImageQuality.ORIGINAL)
        store.setDetailQuality(ImageQuality.ORIGINAL)
        store.setBottomBarScrollToTop(false)
        store.setDeveloperModeEnabled(true)
        store.addHistory(HistoryEntry(pid = "999", kind = HistoryEntry.KIND_ILLUST, title = "t", thumbUrl = "", at = 1L, xRestrict = 2, aiType = 2))

        val reloaded = SettingsStore(kv).current
        assertEquals(ContentFilterPolicy.BLUR, reloaded.r18Filter)
        assertEquals(ContentFilterPolicy.FILTER, reloaded.r18gFilter)
        assertEquals(ContentFilterPolicy.BLUR, reloaded.aiFilter)
        assertEquals(ImageQuality.HIGH, reloaded.waterfallQuality)
        // List cards must never keep ORIGINAL; it coerces down to HIGH.
        assertEquals(ImageQuality.HIGH, reloaded.listQuality)
        assertEquals(ImageQuality.ORIGINAL, reloaded.detailQuality)
        assertFalse(reloaded.bottomBarScrollToTop)
        assertTrue(reloaded.developerModeEnabled)
        assertEquals(2, reloaded.history.single().xRestrict)
        assertEquals(2, reloaded.history.single().aiType)
    }

    @Test
    fun `content filter prioritizes R-18G over R-18 over AI and enforces hide or blur`() {
        val filter = ContentFilter(
            r18 = ContentFilterPolicy.SHOW,
            r18g = ContentFilterPolicy.BLUR,
            ai = ContentFilterPolicy.SHOW,
        )
        assertEquals(listOf(ContentBadgeKind.R18G, ContentBadgeKind.AI), filter.activeBadges(2, 2))
        assertEquals(listOf(ContentBadgeKind.R18, ContentBadgeKind.AI), filter.activeBadges(1, 2))
        assertTrue(filter.shouldBlur(2, 2))
        assertFalse(filter.shouldBlur(1, 2))
        assertFalse(filter.shouldHide(2, 2))

        val strictAi = filter.copy(ai = ContentFilterPolicy.FILTER)
        assertTrue(strictAi.shouldHide(2, 2))
        assertFalse(strictAi.shouldHide(2, 1))
    }

    @Test
    fun `welcome consent persists across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertFalse(store.current.welcomeAccepted)
        store.setWelcomeAccepted(true)
        assertTrue(store.current.welcomeAccepted)
        assertTrue(SettingsStore(kv).current.welcomeAccepted)
    }

    @Test
    fun `favorite tags toggle and persist across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertTrue(store.current.favoriteTags.isEmpty())

        assertTrue(store.toggleFavoriteTag("風景"))
        assertTrue(store.toggleFavoriteTag("少女"))
        assertEquals(listOf("少女", "風景"), SettingsStore(kv).current.favoriteTags)

        assertFalse(store.toggleFavoriteTag("風景"))
        assertEquals(listOf("少女"), SettingsStore(kv).current.favoriteTags)
    }

    @Test
    fun `reader paged and script modes persist across store reloads`() {
        val kv = InMemoryKeyValueStore()
        val store = SettingsStore(kv)
        assertFalse(store.current.reader.paged)
        assertEquals(ChineseScriptMode.ORIGINAL, store.current.reader.scriptMode)

        store.setReaderPaged(true)
        store.setReaderScriptMode(ChineseScriptMode.TRADITIONAL)
        store.setReaderFontFamily(ReaderFontFamily.SERIF)
        store.setReaderParagraphSpacing(22)
        store.setReaderHorizontalMargin(32)
        store.setReaderVerticalMargin(28)
        store.setReaderVolumeKeyPaging(true)
        store.setReaderShowRuby(false)
        val reloaded = SettingsStore(kv).current.reader
        assertTrue(reloaded.paged)
        assertEquals(ChineseScriptMode.TRADITIONAL, reloaded.scriptMode)
        assertEquals(ReaderFontFamily.SERIF, reloaded.fontFamily)
        assertEquals(22, reloaded.paragraphSpacing)
        assertEquals(32, reloaded.horizontalMargin)
        assertEquals(28, reloaded.verticalMargin)
        assertTrue(reloaded.volumeKeyPaging)
        assertFalse(reloaded.showRuby)

        val favorites = FavoriteStore(kv)
        assertFalse(favorites.isSeriesFollowed("700"))
        favorites.setSeriesFollowed("700", true)
        assertTrue(FavoriteStore(kv).isSeriesFollowed("700"))
        favorites.setSeriesFollowed("700", false)
        assertFalse(FavoriteStore(kv).isSeriesFollowed("700"))
    }

    @Test
    fun `system language falls back to traditional for hong kong`() {        assertEquals(
            AppLanguage.TRADITIONAL_CHINESE_HK,
            SettingsStore.systemDefaultLanguage(Locale.forLanguageTag("zh-HK")),
        )
        assertEquals(
            AppLanguage.SIMPLIFIED_CHINESE,
            SettingsStore.systemDefaultLanguage(Locale.forLanguageTag("zh-CN")),
        )
        assertEquals(
            AppLanguage.JAPANESE,
            SettingsStore.systemDefaultLanguage(Locale.forLanguageTag("ja-JP")),
        )
        assertEquals(
            moe.huiguang.pixiv.data.media.DownloadFolderRule.BY_ARTIST_WORK,
            SettingsStore(InMemoryKeyValueStore()).current.downloadFolderRule,
        )
    }

    // -------------------------------------------------------------- reading

    @Test
    fun `auto save keeps an existing bookmark flag`() {
        val store = ReadingStore(InMemoryKeyValueStore())
        val first = mark("1", at = 100)
        assertTrue(store.toggleBookmark(first))

        store.saveAuto(first.copy(blockIndex = 7, updatedAt = 200))
        val saved = store.mark("1")
        assertNotNull(saved)
        assertEquals(7, saved!!.blockIndex)
        assertTrue(saved.bookmarked)
    }

    @Test
    fun `bookmark toggles on and off`() {
        val store = ReadingStore(InMemoryKeyValueStore())
        val entry = mark("1", at = 100)
        assertTrue(store.toggleBookmark(entry))
        assertFalse(store.toggleBookmark(entry))
    }

    @Test
    fun `reading marks survive a new instance and can be removed`() {
        val kv = InMemoryKeyValueStore()
        ReadingStore(kv).saveAuto(mark("1", at = 100))

        val reloaded = ReadingStore(kv)
        assertEquals(100L, reloaded.mark("1")?.updatedAt)
        reloaded.remove("1")
        assertNull(reloaded.mark("1"))
        assertNull(ReadingStore(kv).mark("1"))
    }

    @Test
    fun `reading marks keep only the newest sixty`() {
        val store = ReadingStore(InMemoryKeyValueStore())
        repeat(65) { store.saveAuto(mark(it.toString(), at = it.toLong())) }
        val marks = store.marks.value
        assertEquals(60, marks.size)
        assertNull(marks["0"])
        assertNotNull(marks["64"])
    }

    @Test
    fun `inBlockFraction persists across reload and informs ReadingMark fraction`() {
        val kv = InMemoryKeyValueStore()
        val store = ReadingStore(kv)
        store.saveAuto(
            ReadingMark(
                novelId = "42",
                title = "Novel",
                blockIndex = 2,
                inBlockFraction = 0.5f,
                totalBlocks = 11,
                updatedAt = 500L,
                bookmarked = false,
            ),
        )
        val reloaded = ReadingStore(kv).mark("42")
        assertNotNull(reloaded)
        assertEquals(2, reloaded!!.blockIndex)
        assertEquals(0.5f, reloaded.inBlockFraction, 0.001f)
        assertEquals(0.25f, reloaded.fraction, 0.001f)
    }

    @Test
    fun `legacy reading mark json without sub defaults inBlockFraction to zero`() {
        val kv = InMemoryKeyValueStore()
        kv.putString(
            ReadingStore.KEY_MARKS,
            """[{"id":"7","title":"Legacy","block":3,"total":10,"at":99,"bookmarked":true}]""",
        )
        val reloaded = ReadingStore(kv).mark("7")
        assertNotNull(reloaded)
        assertEquals(3, reloaded!!.blockIndex)
        assertEquals(0f, reloaded.inBlockFraction, 0.0001f)
        assertTrue(reloaded.bookmarked)
    }

    @Test
    fun `pinBookmark moves bookmark and unpinBookmark clears flag while keeping progress`() {
        val kv = InMemoryKeyValueStore()
        val store = ReadingStore(kv)
        store.pinBookmark(mark("9", at = 100).copy(blockIndex = 2))
        assertTrue(store.mark("9")?.bookmarked == true)
        assertEquals(2, store.mark("9")?.blockIndex)

        store.pinBookmark(mark("9", at = 200).copy(blockIndex = 6))
        assertTrue(store.mark("9")?.bookmarked == true)
        assertEquals(6, store.mark("9")?.blockIndex)

        store.unpinBookmark("9")
        val after = ReadingStore(kv).mark("9")
        assertNotNull(after)
        assertFalse(after!!.bookmarked)
        assertEquals(6, after.blockIndex)
    }

    @Test
    fun `addBookmark stores multiple bookmarks with chapter and excerpt and migrates legacy pin`() {
        val kv = InMemoryKeyValueStore()
        val legacyStore = ReadingStore(kv)
        legacyStore.pinBookmark(mark("42", at = 100, block = 4, total = 20))

        // Reload without explicit bookmarks key -> legacy pin is migrated.
        val migratedStore = ReadingStore(kv)
        val migrated = migratedStore.bookmarksFor("42")
        assertEquals(1, migrated.size)
        assertEquals(4, migrated[0].blockIndex)

        migratedStore.addBookmark(
            ReaderBookmark(
                id = "bm-1",
                novelId = "42",
                novelTitle = "小説 42",
                blockIndex = 12,
                inBlockFraction = 0.5f,
                totalBlocks = 20,
                chapterTitle = "第二章",
                excerpt = "中心段落摘录内容",
                createdAt = 500L,
            ),
        )
        val reloaded = ReadingStore(kv)
        val list = reloaded.bookmarksFor("42")
        assertEquals(2, list.size)
        assertEquals(12, list[1].blockIndex)
        assertEquals("第二章", list[1].chapterTitle)
        assertEquals("中心段落摘录内容", list[1].excerpt)

        reloaded.removeBookmark("42", "bm-1")
        assertEquals(1, ReadingStore(kv).bookmarksFor("42").size)
    }
}

class UrlTest {

    @Test
    fun `crop segment and square suffix are removed`() {
        val cropped = "https://i.pximg.net/c/250x250_80_a2/img-master/img/2026/01/01/00/00/00/100_p0_square1200.jpg"
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/01/01/00/00/00/100_p0_master1200.jpg",
            uncropThumb(cropped),
        )
    }

    @Test
    fun `already uncropped url is untouched`() {
        val clean = "https://i.pximg.net/img-master/img/2026/01/01/00/00/00/100_p0_master1200.jpg"
        assertEquals(clean, uncropThumb(clean))
    }

    @Test
    fun `discovery custom thumb crop segment is removed`() {
        val cropped = "https://i.pximg.net/c/360x360_70/custom-thumb/img/401_p0_custom1200.jpg"
        assertEquals(
            "https://i.pximg.net/custom-thumb/img/401_p0_custom1200.jpg",
            uncropThumb(cropped),
        )
    }

    @Test
    fun `file names are sanitised`() {
        assertEquals("a_b", ImageDownloader.safeName("a/b", "fallback"))
        assertEquals("fallback", ImageDownloader.safeName("   ", "fallback"))
        assertEquals(
            "pixiv_100_p0.jpg",
            ImageDownloader.fileNameFor("https://i.pximg.net/img/100_p0.jpg?x=1", "100", 0),
        )
    }
}
