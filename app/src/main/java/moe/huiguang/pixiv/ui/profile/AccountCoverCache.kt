/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.profile

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import moe.huiguang.pixiv.data.media.DownloadSecurity
import moe.huiguang.pixiv.data.media.ImageDownloader
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Dedicated persistent on-device cache for signed-in accounts' profile cover images.
 *
 * Stored under `filesDir/account_covers/` so browsing LRU eviction in Coil's disk cache
 * never drops the user's own header banner. Reads are O(1) from an in-memory index loaded
 * once on creation; writes validate image magic bytes, cap size, and use unique filenames
 * so Coil refreshes immediately when a cover changes.
 */
class AccountCoverCache(
    private val cacheDir: File,
    private val client: OkHttpClient,
    private val allowLoopbackForTest: Boolean = false,
) {
    constructor(context: Context, client: OkHttpClient) : this(
        cacheDir = File(context.applicationContext.filesDir, "account_covers"),
        client = client,
    )

    private data class CoverEntry(val url: String, val fileName: String)

    private val indexFile = File(cacheDir, "index.tsv")
    private val ioLock = Any()
    private val syncMutex = Mutex()
    private val entries = ConcurrentHashMap<String, CoverEntry>()

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    init {
        loadIndex()
    }

    /** Returns a `file://` URI for [userId]'s cached cover image if present and non-empty. */
    fun cachedFileUri(userId: String): String? {
        val uid = userId.trim()
        if (uid.isEmpty()) return null
        val entry = entries[hashUid(uid)] ?: entries[uid] ?: return null
        val file = File(cacheDir, entry.fileName)
        return if (file.isFile && file.length() > 0L) file.toURI().toString() else null
    }

    /** Returns the remote URL corresponding to the cached cover for [userId]. */
    fun cachedRemoteUrl(userId: String): String? {
        val uid = userId.trim()
        if (uid.isEmpty()) return null
        return (entries[hashUid(uid)] ?: entries[uid])?.url
    }

    /**
     * Ensures [userId]'s local cover matches [remoteUrl].
     *
     * Returns `true` if the local cache changed (downloaded, replaced, or cleared).
     * When [forceRefresh] is `false` and the URL + file are already cached, performs 0 network I/O.
     */
    suspend fun syncIfNeeded(
        userId: String,
        remoteUrl: String,
        forceRefresh: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        val uid = userId.trim()
        if (uid.isEmpty()) return@withContext false
        val uidKey = hashUid(uid)
        val cleanUrl = remoteUrl.trim()
        syncMutex.withLock {
            if (cleanUrl.isEmpty()) {
                return@withLock clearInternal(uid)
            }
            if (!ImageDownloader.isAllowedMediaUrl(cleanUrl, allowLoopbackForTest = allowLoopbackForTest)) {
                return@withLock false
            }
            val existing = entries[uidKey]
            val legacyExisting = if (existing == null) entries[uid] else null
            val effectiveExisting = existing ?: legacyExisting
            if (!forceRefresh && effectiveExisting != null && effectiveExisting.url == cleanUrl) {
                val file = File(cacheDir, effectiveExisting.fileName)
                if (file.isFile && file.length() > 0L) {
                    if (legacyExisting != null) {
                        val migratedName = "cover_${uidKey}_${System.currentTimeMillis()}.img"
                        val migratedFile = File(cacheDir, migratedName)
                        val copied = runCatching {
                            file.copyTo(migratedFile, overwrite = true)
                            true
                        }.getOrDefault(false)
                        if (copied) {
                            synchronized(ioLock) {
                                entries.remove(uid)
                                entries[uidKey] = CoverEntry(url = cleanUrl, fileName = migratedName)
                                saveIndexLocked()
                            }
                            runCatching { file.delete() }
                            _revision.value = _revision.value + 1
                            return@withLock true
                        }
                    }
                    return@withLock false
                }
            }

            val bytes = downloadBoundedImage(cleanUrl) ?: return@withLock false
            val detectedMime = DownloadSecurity.detectMagicMime(bytes, minOf(bytes.size, 4096))
            if (!DownloadSecurity.isImageMime(detectedMime)) {
                return@withLock false
            }

            // Skip disk rewrite & revision bump when a forced refresh returns identical bytes.
            if (existing != null && existing.url == cleanUrl) {
                val existingFile = File(cacheDir, existing.fileName)
                if (existingFile.isFile && existingFile.length() == bytes.size.toLong()) {
                    val existingHash = runCatching {
                        DownloadSecurity.computeSha256Hex(existingFile.readBytes())
                    }.getOrNull()
                    if (existingHash != null && DownloadSecurity.hashesEqual(existingHash, DownloadSecurity.computeSha256Hex(bytes))) {
                        return@withLock false
                    }
                }
            }

            val newFileName = "cover_${uidKey}_${System.currentTimeMillis()}.img"
            val destFile = File(cacheDir, newFileName)
            val tmpFile = File(cacheDir, "$newFileName.tmp")
            val written = runCatching {
                cacheDir.mkdirs()
                tmpFile.writeBytes(bytes)
                if (!tmpFile.renameTo(destFile)) {
                    tmpFile.copyTo(destFile, overwrite = true)
                    tmpFile.delete()
                }
                true
            }.getOrElse {
                runCatching { tmpFile.delete() }
                false
            }
            if (!written) return@withLock false

            val oldFileNames = synchronized(ioLock) {
                val prevHashed = entries.put(uidKey, CoverEntry(url = cleanUrl, fileName = newFileName))
                val prevLegacy = if (uid != uidKey) entries.remove(uid) else null
                saveIndexLocked()
                listOfNotNull(prevHashed?.fileName, prevLegacy?.fileName)
            }
            oldFileNames.forEach { oldFileName ->
                if (oldFileName.isNotBlank() && oldFileName != newFileName) {
                    runCatching { File(cacheDir, oldFileName).delete() }
                }
            }
            _revision.value = _revision.value + 1
            true
        }
    }

    fun clear(userId: String) {
        if (userId.isBlank()) return
        clearInternal(userId.trim())
    }

    fun clearAll() {
        val removed = synchronized(ioLock) {
            if (entries.isEmpty() && !cacheDir.exists()) return
            val names = entries.values.map { it.fileName }
            entries.clear()
            runCatching { indexFile.delete() }
            names
        }
        removed.forEach { name ->
            runCatching { File(cacheDir, name).delete() }
        }
        runCatching {
            cacheDir.listFiles()?.forEach { it.delete() }
        }
        _revision.value = _revision.value + 1
    }

    private fun clearInternal(uid: String): Boolean {
        val uidKey = hashUid(uid)
        val removed = synchronized(ioLock) {
            val prevHashed = entries.remove(uidKey)
            val prevLegacy = if (uid != uidKey) entries.remove(uid) else null
            if (prevHashed == null && prevLegacy == null) return false
            saveIndexLocked()
            listOfNotNull(prevHashed, prevLegacy)
        }
        removed.forEach { old ->
            runCatching { File(cacheDir, old.fileName).delete() }
        }
        _revision.value = _revision.value + 1
        return true
    }

    private fun hashUid(uid: String): String {
        val hash = DownloadSecurity.computeSha256Hex("hikari.cover.v1:$uid".toByteArray(Charsets.UTF_8))
        return hash.take(20)
    }

    private fun downloadBoundedImage(url: String): ByteArray? = runCatching {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val declaredLen = resp.body.contentLength()
            if (declaredLen > MAX_COVER_BYTES) return@use null
            val input = resp.body.byteStream()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                if (total > MAX_COVER_BYTES) return@use null
                out.write(buf, 0, read)
            }
            val bytes = out.toByteArray()
            if (bytes.isEmpty()) null else bytes
        }
    }.getOrNull()

    private fun loadIndex() {
        if (!indexFile.isFile) return
        runCatching {
            indexFile.readLines(Charsets.UTF_8).forEach { line ->
                val parts = line.split('\t')
                if (parts.size != 3) return@forEach
                val uid = URLDecoder.decode(parts[0], "UTF-8").trim()
                val url = URLDecoder.decode(parts[1], "UTF-8").trim()
                val fileName = URLDecoder.decode(parts[2], "UTF-8").trim()
                if (uid.isEmpty() || url.isEmpty() || fileName.isEmpty() || fileName.contains('/') || fileName.contains('\\')) {
                    return@forEach
                }
                val file = File(cacheDir, fileName)
                if (file.isFile && file.length() > 0L) {
                    entries[uid] = CoverEntry(url = url, fileName = fileName)
                }
            }
        }
    }

    private fun saveIndexLocked() {
        runCatching {
            cacheDir.mkdirs()
            val payload = entries.entries.joinToString("\n") { (uid, entry) ->
                val u = URLEncoder.encode(uid, "UTF-8")
                val r = URLEncoder.encode(entry.url, "UTF-8")
                val f = URLEncoder.encode(entry.fileName, "UTF-8")
                "$u\t$r\t$f"
            }
            val tmp = File(cacheDir, "index.tsv.tmp")
            tmp.writeText(payload, Charsets.UTF_8)
            if (!tmp.renameTo(indexFile)) {
                tmp.copyTo(indexFile, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        const val MAX_COVER_BYTES = 20L * 1024L * 1024L
    }
}
