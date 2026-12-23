/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.storage

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Mutually exclusive storage categories surfaced on the Storage Management screen. */
enum class StorageCategoryKind(
    val colorHex: Long,
    val isReleasableCache: Boolean,
    val isUserProtected: Boolean,
) {
    IMAGE_CACHE(0xFF3B7BFF, isReleasableCache = true, isUserProtected = false),
    TRANSLATION_CACHE(0xFF8B5CF6, isReleasableCache = false, isUserProtected = false),
    FEED_AND_MEMORY_CACHE(0xFF22C55E, isReleasableCache = true, isUserProtected = false),
    UPDATE_PACKAGES(0xFFF59E0B, isReleasableCache = true, isUserProtected = false),
    OTHER_TEMP_CACHE(0xFFF97316, isReleasableCache = true, isUserProtected = false),
    OFFLINE_METADATA(0xFF06B6D4, isReleasableCache = false, isUserProtected = false),
    APP_DATA_SYSTEM(0xFF94A3B8, isReleasableCache = false, isUserProtected = true),
}

data class StorageCategoryUsage(
    val kind: StorageCategoryKind,
    val sizeBytes: Long,
    val itemCount: Int = 0,
    val memoryBytes: Long = 0L,
)

data class StorageUsageSnapshot(
    val categories: List<StorageCategoryUsage>,
    val scannedAtMillis: Long = System.currentTimeMillis(),
) {
    val totalBytes: Long get() = categories.sumOf { it.sizeBytes }
    val releasableBytes: Long get() = categories.filter { it.kind.isReleasableCache }.sumOf { it.sizeBytes }
    fun usageOf(kind: StorageCategoryKind): StorageCategoryUsage =
        categories.firstOrNull { it.kind == kind } ?: StorageCategoryUsage(kind, 0L)
}

/**
 * Pure filesystem scanner helpers kept Android-free for direct JVM unit testing.
 */
internal object StorageScannerCore {
    data class DirStat(val bytes: Long, val files: Int)

    fun scanDirectories(
        cacheDir: File?,
        codeCacheDir: File?,
        externalCacheDir: File?,
        filesDir: File?,
        sharedPrefsDir: File?,
        databasesDir: File?,
        translationEntryCount: Int = 0,
        homeFeedCacheBytes: Long = 0L,
        memoryCacheBytes: Long = 0L,
    ): StorageUsageSnapshot {
        val claimed = HashSet<String>()

        fun claimAndMeasure(file: File?): DirStat {
            if (file == null || !file.exists()) return DirStat(0L, 0)
            val canon = runCatching { file.canonicalPath }.getOrNull() ?: return DirStat(0L, 0)
            if (canon in claimed) return DirStat(0L, 0)
            val stat = measureExcluding(file, claimed)
            claimed.add(canon)
            return stat
        }

        val imageStat = claimAndMeasure(cacheDir?.resolve("image_cache"))
        val transDirStat = claimAndMeasure(filesDir?.resolve("translation_cache"))
        val transLegacyStat = claimAndMeasure(cacheDir?.resolve("translation_cache.json"))
        val updateStat = claimAndMeasure(cacheDir?.resolve("updates"))
        val offlineStat = claimAndMeasure(filesDir?.resolve("offline_works"))

        val otherCacheStat = combineStats(
            measureExcluding(cacheDir, claimed),
            measureExcluding(codeCacheDir, claimed),
            measureExcluding(externalCacheDir, claimed),
        )

        val prefsStat = measureExcluding(sharedPrefsDir, claimed)
        val clampedFeedBytes = homeFeedCacheBytes.coerceIn(0L, prefsStat.bytes)
        val systemPrefsBytes = (prefsStat.bytes - clampedFeedBytes).coerceAtLeast(0L)
        val dbStat = measureExcluding(databasesDir, claimed)
        val remainingFilesStat = measureExcluding(filesDir, claimed)

        val categories = listOf(
            StorageCategoryUsage(
                kind = StorageCategoryKind.IMAGE_CACHE,
                sizeBytes = imageStat.bytes,
                itemCount = imageStat.files,
                memoryBytes = memoryCacheBytes.coerceAtLeast(0L),
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.TRANSLATION_CACHE,
                sizeBytes = transDirStat.bytes + transLegacyStat.bytes,
                itemCount = if (translationEntryCount > 0) translationEntryCount else (transDirStat.files + transLegacyStat.files),
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.FEED_AND_MEMORY_CACHE,
                sizeBytes = clampedFeedBytes,
                itemCount = if (clampedFeedBytes > 0L) 1 else 0,
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.UPDATE_PACKAGES,
                sizeBytes = updateStat.bytes,
                itemCount = updateStat.files,
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.OTHER_TEMP_CACHE,
                sizeBytes = otherCacheStat.bytes,
                itemCount = otherCacheStat.files,
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.OFFLINE_METADATA,
                sizeBytes = offlineStat.bytes,
                itemCount = offlineStat.files,
            ),
            StorageCategoryUsage(
                kind = StorageCategoryKind.APP_DATA_SYSTEM,
                sizeBytes = systemPrefsBytes + dbStat.bytes + remainingFilesStat.bytes,
                itemCount = prefsStat.files + dbStat.files + remainingFilesStat.files,
            ),
        )
        return StorageUsageSnapshot(categories = categories)
    }

    private fun combineStats(vararg stats: DirStat): DirStat =
        DirStat(bytes = stats.sumOf { it.bytes }, files = stats.sumOf { it.files })

    private fun measureExcluding(root: File?, excludedPaths: Set<String>): DirStat {
        if (root == null || !root.exists()) return DirStat(0L, 0)
        val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: return DirStat(0L, 0)
        if (root.isFile) {
            return if (rootCanon in excludedPaths) DirStat(0L, 0) else DirStat(root.length(), 1)
        }
        var totalBytes = 0L
        var totalFiles = 0
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                val canon = runCatching { child.canonicalPath }.getOrNull() ?: continue
                if (canon in excludedPaths) continue
                if (child.isDirectory) {
                    stack.addLast(child)
                } else {
                    totalBytes += child.length()
                    totalFiles++
                }
            }
        }
        return DirStat(totalBytes, totalFiles)
    }
}

/**
 * Inspects and selectively clears on-device caches using mutually exclusive canonical paths.
 */
class StorageUsageInspector(
    private val context: Context,
    private val translationEntryCountProvider: () -> Int,
    private val homeFeedCacheBytesProvider: () -> Long,
    private val imageMemoryBytesProvider: () -> Long,
    private val clearImageCaches: () -> Unit,
    private val clearTranslationCache: () -> Unit,
    private val clearFeedAndMemoryCaches: () -> Unit,
    private val clearUpdatePackages: () -> Unit,
) {
    private val app: Context = context.applicationContext

    suspend fun inspect(): StorageUsageSnapshot = withContext(Dispatchers.IO) {
        val dataDir = app.dataDir
        val prefsDir = dataDir?.resolve("shared_prefs")
        val dbDir = dataDir?.resolve("databases")
        StorageScannerCore.scanDirectories(
            cacheDir = app.cacheDir,
            codeCacheDir = app.codeCacheDir,
            externalCacheDir = app.externalCacheDir,
            filesDir = app.filesDir,
            sharedPrefsDir = prefsDir,
            databasesDir = dbDir,
            translationEntryCount = runCatching { translationEntryCountProvider() }.getOrDefault(0),
            homeFeedCacheBytes = runCatching { homeFeedCacheBytesProvider() }.getOrDefault(0L),
            memoryCacheBytes = runCatching { imageMemoryBytesProvider() }.getOrDefault(0L),
        )
    }

    suspend fun clearCategory(kind: StorageCategoryKind): StorageUsageSnapshot = withContext(Dispatchers.IO) {
        when (kind) {
            StorageCategoryKind.IMAGE_CACHE -> clearImageCaches()
            StorageCategoryKind.TRANSLATION_CACHE -> clearTranslationCache()
            StorageCategoryKind.FEED_AND_MEMORY_CACHE -> clearFeedAndMemoryCaches()
            StorageCategoryKind.UPDATE_PACKAGES -> clearUpdatePackages()
            StorageCategoryKind.OTHER_TEMP_CACHE -> clearOtherTempCaches()
            StorageCategoryKind.OFFLINE_METADATA -> {
                runCatching { app.filesDir.resolve("offline_works").deleteRecursively() }
            }
            StorageCategoryKind.APP_DATA_SYSTEM -> Unit
        }
        inspect()
    }

    suspend fun clearAllReleasable(): StorageUsageSnapshot = withContext(Dispatchers.IO) {
        clearImageCaches()
        clearFeedAndMemoryCaches()
        clearUpdatePackages()
        clearOtherTempCaches()
        inspect()
    }

    private fun clearOtherTempCaches() {
        val excluded = buildSet {
            app.cacheDir?.resolve("image_cache")?.canonicalPathOrNull()?.let(::add)
            app.cacheDir?.resolve("updates")?.canonicalPathOrNull()?.let(::add)
            app.cacheDir?.resolve("translation_cache.json")?.canonicalPathOrNull()?.let(::add)
        }
        app.cacheDir?.listFiles()?.forEach { child ->
            val canon = child.canonicalPathOrNull()
            if (canon != null && canon !in excluded) {
                runCatching { child.deleteRecursively() }
            }
        }
        runCatching { app.codeCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching { app.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() } }
        runCatching {
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
            WebStorage.getInstance().deleteAllData()
        }
    }

    private fun File.canonicalPathOrNull(): String? = runCatching { canonicalPath }.getOrNull()
}

/** Formats bytes using decimal/binary-friendly human units matching system storage UI. */
fun formatStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    return when {
        safe < 1024L -> "$safe B"
        safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
        safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
    }
}
