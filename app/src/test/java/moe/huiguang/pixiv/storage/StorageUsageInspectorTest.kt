package moe.huiguang.pixiv.storage

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class StorageUsageInspectorTest {

    private fun writeBytes(file: File, count: Int) {
        file.parentFile?.mkdirs()
        file.writeBytes(ByteArray(count) { 1 })
    }

    @Test
    fun scanDirectories_isMutuallyExclusiveAndSumsExactly() {
        val root = Files.createTempDirectory("storage-scan-test").toFile()
        try {
            val cacheDir = root.resolve("cache")
            val codeCacheDir = root.resolve("code_cache")
            val externalCacheDir = root.resolve("ext_cache")
            val filesDir = root.resolve("files")
            val prefsDir = root.resolve("shared_prefs")
            val dbDir = root.resolve("databases")

            writeBytes(cacheDir.resolve("image_cache/a.bin"), 100)
            writeBytes(cacheDir.resolve("image_cache/sub/b.bin"), 50)
            writeBytes(filesDir.resolve("translation_cache/entries.json"), 200)
            writeBytes(cacheDir.resolve("translation_cache.json"), 25)
            writeBytes(cacheDir.resolve("updates/app.apk"), 300)
            writeBytes(cacheDir.resolve("misc.tmp"), 40)
            writeBytes(codeCacheDir.resolve("jit.bin"), 10)
            writeBytes(externalCacheDir.resolve("ext.tmp"), 15)
            writeBytes(filesDir.resolve("offline_works/123.json"), 80)
            writeBytes(filesDir.resolve("other_app.dat"), 35)
            writeBytes(prefsDir.resolve("huiguang.xml"), 500)
            writeBytes(dbDir.resolve("work.db"), 120)

            val expectedDiskTotal = 100L + 50L + 200L + 25L + 300L + 40L + 10L + 15L + 80L + 35L + 500L + 120L

            val snapshot = StorageScannerCore.scanDirectories(
                cacheDir = cacheDir,
                codeCacheDir = codeCacheDir,
                externalCacheDir = externalCacheDir,
                filesDir = filesDir,
                sharedPrefsDir = prefsDir,
                databasesDir = dbDir,
                translationEntryCount = 12,
                homeFeedCacheBytes = 180L,
                memoryCacheBytes = 999L,
            )

            assertEquals(expectedDiskTotal, snapshot.totalBytes)
            assertEquals(150L, snapshot.usageOf(StorageCategoryKind.IMAGE_CACHE).sizeBytes)
            assertEquals(2, snapshot.usageOf(StorageCategoryKind.IMAGE_CACHE).itemCount)
            assertEquals(225L, snapshot.usageOf(StorageCategoryKind.TRANSLATION_CACHE).sizeBytes)
            assertEquals(12, snapshot.usageOf(StorageCategoryKind.TRANSLATION_CACHE).itemCount)
            assertEquals(180L, snapshot.usageOf(StorageCategoryKind.FEED_AND_MEMORY_CACHE).sizeBytes)
            assertEquals(300L, snapshot.usageOf(StorageCategoryKind.UPDATE_PACKAGES).sizeBytes)
            assertEquals(65L, snapshot.usageOf(StorageCategoryKind.OTHER_TEMP_CACHE).sizeBytes)
            assertEquals(80L, snapshot.usageOf(StorageCategoryKind.OFFLINE_METADATA).sizeBytes)
            assertEquals(320L + 120L + 35L, snapshot.usageOf(StorageCategoryKind.APP_DATA_SYSTEM).sizeBytes)
            assertEquals(150L + 180L + 300L + 65L, snapshot.releasableBytes)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun translationCache_isExcludedFromGlobalReleasableCleanButNotUserProtected() {
        assertEquals(false, StorageCategoryKind.TRANSLATION_CACHE.isReleasableCache)
        assertEquals(false, StorageCategoryKind.TRANSLATION_CACHE.isUserProtected)
    }

    @Test
    fun scanDirectories_clampsHomeFeedCacheBytesToSharedPrefsSize() {
        val root = Files.createTempDirectory("storage-clamp-test").toFile()
        try {
            val prefsDir = root.resolve("shared_prefs")
            writeBytes(prefsDir.resolve("huiguang.xml"), 120)

            val snapshot = StorageScannerCore.scanDirectories(
                cacheDir = null,
                codeCacheDir = null,
                externalCacheDir = null,
                filesDir = null,
                sharedPrefsDir = prefsDir,
                databasesDir = null,
                homeFeedCacheBytes = 500L,
            )

            assertEquals(120L, snapshot.usageOf(StorageCategoryKind.FEED_AND_MEMORY_CACHE).sizeBytes)
            assertEquals(0L, snapshot.usageOf(StorageCategoryKind.APP_DATA_SYSTEM).sizeBytes)
            assertEquals(120L, snapshot.totalBytes)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun formatStorageBytes_handlesAllUnits() {
        assertEquals("0 B", formatStorageBytes(-5L))
        assertEquals("0 B", formatStorageBytes(0L))
        assertEquals("512 B", formatStorageBytes(512L))
        assertEquals("1.0 KB", formatStorageBytes(1024L))
        assertEquals("1.5 MB", formatStorageBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.25 GB", formatStorageBytes((2.25 * 1024 * 1024 * 1024).toLong()))
    }
}
