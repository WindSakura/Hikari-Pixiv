/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.media

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.PixivException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Destination info for a completed save or download operation. */
data class DownloadSavedFile(
    val displayPath: String,
    val contentUri: String? = null,
    val sha256: String = "",
    val byteSize: Long = 0L,
    val mimeType: String = "",
)

/**
 * Saves artwork and exported novels into either the phone's public Downloads
 * subfolder (`/storage/emulated/0/Download/Hikari/`) via `MediaStore.Downloads`,
 * or a user-chosen SAF directory tree (`downloadTreeUriProvider`).
 */
class ImageDownloader(
    private val client: OkHttpClient = PixivApi().client,
    private val downloadTreeUriProvider: () -> String = { "" },
) {

    /** @return the human-readable destination path. */
    suspend fun download(
        context: Context,
        url: String,
        fileName: String,
        subfolderSegments: List<String> = emptyList(),
    ): String = downloadWithProgress(
        context = context,
        url = url,
        fileName = fileName,
        subfolderSegments = subfolderSegments,
    ).displayPath

    /** Downloads [url] with streaming byte callbacks and cooperative cancellation. */
    suspend fun downloadWithProgress(
        context: Context,
        url: String,
        fileName: String,
        subfolderSegments: List<String> = emptyList(),
        onProgress: (deltaBytes: Long, bytesRead: Long, contentLength: Long) -> Unit = { _, _, _ -> },
    ): DownloadSavedFile = withContext(Dispatchers.IO) {
        if (!isAllowedMediaUrl(url)) {
            throw PixivException("Blocked untrusted media URL")
        }
        val coroutineCtx = currentCoroutineContext()
        coroutineCtx.ensureActive()
        val request = Request.Builder().url(url).get().build()
        val downloadClient = client.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .build()
        val call = downloadClient.newCall(request)
        try {
            call.execute().use { response ->
                coroutineCtx.ensureActive()
                if (!response.isSuccessful) throw PixivException("HTTP ${response.code}")
                val expectedLength = response.body.contentLength()
                val mime = mimeOf(fileName)
                response.body.byteStream().use { input ->
                    val digest = MessageDigest.getInstance("SHA-256")
                    var byteSize = 0L
                    val saved = writeStream(context, fileName, mime, subfolderSegments) { output ->
                        val copied = copyStream(input, output, digest) { delta, total ->
                            coroutineCtx.ensureActive()
                            onProgress(delta, total, expectedLength)
                        }
                        if (copied == 0L || (expectedLength > 0L && copied != expectedLength)) {
                            throw PixivException("incomplete body")
                        }
                        byteSize = copied
                    }
                    saved.copy(
                        sha256 = digest.digest().joinToString("") { "%02x".format(it) },
                        byteSize = byteSize,
                        mimeType = mime,
                    )
                }
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }
    }

    /** Writes plain text (a novel) alongside the images, as UTF-8. */
    suspend fun saveText(
        context: Context,
        fileName: String,
        text: String,
        subfolderSegments: List<String> = emptyList(),
    ): String = saveTextWithResult(
        context = context,
        fileName = fileName,
        text = text,
        subfolderSegments = subfolderSegments,
    ).displayPath

    /** Writes plain text (a novel) and returns both path and shareable content URI. */
    suspend fun saveTextWithResult(
        context: Context,
        fileName: String,
        text: String,
        subfolderSegments: List<String> = emptyList(),
    ): DownloadSavedFile = withContext(Dispatchers.IO) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) throw PixivException("empty text")
        val sha256 = DownloadSecurity.computeSha256Hex(bytes)
        val saved = writeStream(context, fileName, "text/plain", subfolderSegments) { it.write(bytes) }
        saved.copy(
            sha256 = sha256,
            byteSize = bytes.size.toLong(),
            mimeType = "text/plain",
        )
    }

    private fun copyStream(
        input: InputStream,
        output: OutputStream,
        digest: MessageDigest,
        onChunk: (delta: Long, total: Long) -> Unit,
    ): Long {
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
            output.write(buffer, 0, read)
            total += read
            onChunk(read.toLong(), total)
        }
        return total
    }

    private fun writeStream(
        context: Context,
        fileName: String,
        mime: String,
        subfolderSegments: List<String>,
        writer: (OutputStream) -> Unit,
    ): DownloadSavedFile {
        val cleanSegments = subfolderSegments
            .map { safeName(it, "other") }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        val customTreeUri = downloadTreeUriProvider().trim()
        if (customTreeUri.isNotEmpty()) {
            return writeToTree(context, Uri.parse(customTreeUri), fileName, mime, cleanSegments, writer)
        }
        val resolver = context.contentResolver
        val relativeDir = buildMediaStoreRelativeDir(cleanSegments)
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw PixivException("MediaStore refused the insert")

        try {
            resolver.openOutputStream(uri)?.use(writer)
                ?: throw PixivException("could not open the destination")
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Throwable) {
            // Never leave a half-written pending entry behind.
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        val suffix = if (cleanSegments.isEmpty()) "" else cleanSegments.joinToString("/") + "/"
        return DownloadSavedFile(
            displayPath = "$DEFAULT_DOWNLOAD_PATH$suffix$fileName",
            contentUri = uri.toString(),
        )
    }

    private fun writeToTree(
        context: Context,
        treeUri: Uri,
        fileName: String,
        mime: String,
        subfolderSegments: List<String>,
        writer: (OutputStream) -> Unit,
    ): DownloadSavedFile {
        val resolver = context.contentResolver
        val destUri = try {
            val targetParentUri = resolveOrCreateTreeFolder(resolver, treeUri, subfolderSegments)
            DocumentsContract.createDocument(resolver, targetParentUri, mime, fileName)
                ?: throw PixivException("Could not create file in selected folder")
        } catch (e: SecurityException) {
            throw PixivException("Storage permission lost: ${e.message ?: "re-select folder"}")
        }
        try {
            resolver.openOutputStream(destUri)?.use(writer)
                ?: throw PixivException("could not open the destination")
        } catch (e: SecurityException) {
            runCatching { DocumentsContract.deleteDocument(resolver, destUri) }
            throw PixivException("Storage permission lost: ${e.message ?: "re-select folder"}")
        } catch (e: Throwable) {
            runCatching { DocumentsContract.deleteDocument(resolver, destUri) }
            throw e
        }
        val suffix = if (subfolderSegments.isEmpty()) "" else subfolderSegments.joinToString("/") + "/"
        return DownloadSavedFile(
            displayPath = "${formatTreeUriPath(treeUri.toString())}$suffix$fileName",
            contentUri = destUri.toString(),
        )
    }

    private fun resolveOrCreateTreeFolder(
        resolver: ContentResolver,
        treeUri: Uri,
        segments: List<String>,
    ): Uri {
        var currentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        var currentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
        for (segment in segments) {
            val existingDocId = findChildDirectoryId(resolver, treeUri, currentDocId, segment)
            if (existingDocId != null) {
                currentDocId = existingDocId
                currentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId)
            } else {
                val createdUri = DocumentsContract.createDocument(
                    resolver,
                    currentDocUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    segment,
                ) ?: throw PixivException("Could not create folder $segment")
                currentDocUri = createdUri
                currentDocId = DocumentsContract.getDocumentId(createdUri)
            }
        }
        return currentDocUri
    }

    private fun findChildDirectoryId(
        resolver: ContentResolver,
        treeUri: Uri,
        parentDocId: String,
        targetName: String,
    ): String? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        return runCatching {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR && name == targetName) {
                        return@use if (idIdx >= 0) cursor.getString(idIdx) else null
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun buildMediaStoreRelativeDir(segments: List<String>): String =
        if (segments.isEmpty()) DEFAULT_MEDIA_STORE_DIR
        else "$DEFAULT_MEDIA_STORE_DIR/${segments.joinToString("/")}"

    companion object {
        const val DEFAULT_SUBDIR = "Hikari"
        val DEFAULT_MEDIA_STORE_DIR: String get() = "${Environment.DIRECTORY_DOWNLOADS}/$DEFAULT_SUBDIR"
        const val DEFAULT_DOWNLOAD_PATH = "/storage/emulated/0/Download/$DEFAULT_SUBDIR/"

        internal fun decodeTreeDocumentId(uriString: String): String? {
            if (uriString.isBlank()) return null
            val raw = uriString.substringAfter("/tree/", "").substringBefore('/')
            if (raw.isEmpty()) return null
            return runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrNull()
        }

        fun isDefaultDownloadUri(uriString: String): Boolean {
            val docId = decodeTreeDocumentId(uriString)?.trimEnd('/') ?: return false
            return docId == "primary:Download" ||
                docId == "primary:Download/$DEFAULT_SUBDIR" ||
                docId == "downloads"
        }

        fun formatTreeUriPath(uriString: String): String {
            if (uriString.isBlank() || isDefaultDownloadUri(uriString)) return DEFAULT_DOWNLOAD_PATH
            val docId = decodeTreeDocumentId(uriString) ?: return uriString
            if (docId.startsWith("primary:")) {
                val sub = docId.removePrefix("primary:").trim('/')
                return if (sub.isEmpty()) "/storage/emulated/0/" else "/storage/emulated/0/$sub/"
            }
            val cleaned = docId.replace(':', '/').trim('/')
            return if (cleaned.isEmpty()) DEFAULT_DOWNLOAD_PATH else "$cleaned/"
        }

        private fun mimeOf(fileName: String): String = when {
            fileName.endsWith(".png", true) -> "image/png"
            fileName.endsWith(".gif", true) -> "image/gif"
            fileName.endsWith(".webp", true) -> "image/webp"
            fileName.endsWith(".txt", true) -> "text/plain"
            else -> "image/jpeg"
        }

        /** Strips characters that are illegal in a file name, and caps the length. */
        fun safeName(raw: String, fallback: String): String {
            val cleaned = raw
                .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_")
                .trim()
                .take(80)
            return cleaned.ifEmpty { fallback }
        }

        /** `https://i.pximg.net/.../100000000_p0.jpg` -> `pixiv_100000000_p0.jpg` */
        fun fileNameFor(url: String, fallbackId: String, page: Int): String {
            val last = url.substringAfterLast('/').substringBefore('?')
            val safe = last.replace(Regex("[^A-Za-z0-9._-]"), "_")
            return if (safe.isNotEmpty() && safe.contains('.')) {
                "pixiv_$safe"
            } else {
                "pixiv_${fallbackId}_p$page.jpg"
            }
        }

        /**
         * Ensures media downloads only ever target official Pixiv / Pixivision CDN hosts
         * over HTTPS (loopback HTTP is disabled unless explicitly enabled for unit tests).
         */
        fun isAllowedMediaUrl(url: String, allowLoopbackForTest: Boolean = false): Boolean {
            val parsed = url.toHttpUrlOrNull() ?: return false
            val host = parsed.host.lowercase().trimEnd('.')
            if (allowLoopbackForTest && (host == "127.0.0.1" || host == "localhost" || host == "::1")) {
                return true
            }
            if (!parsed.isHttps) return false
            return host == "pximg.net" || host.endsWith(".pximg.net") ||
                host == "pixiv.net" || host.endsWith(".pixiv.net") ||
                host == "pixivision.net" || host.endsWith(".pixivision.net")
        }
    }
}
