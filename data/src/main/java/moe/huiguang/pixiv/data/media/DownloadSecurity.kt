/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.media

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import moe.huiguang.pixiv.data.model.HistoryEntry
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

/**
 * Persisted cryptographic fingerprint for a single downloaded local file.
 * Stored locally (with `uri`) and exported without `uri` in the WebDAV hash manifest
 * so reinstalls can recover trusted file verification offline.
 */
data class VerifiedFileFingerprint(
    val uri: String = "",
    val sha256: String,
    val byteSize: Long,
    val mimeType: String,
    val lastModifiedSec: Long = 0L,
)

/**
 * Portable, URI-free integrity entry stored in WebDAV `download_manifest.json`.
 */
data class TrustedDownloadManifestEntry(
    val workId: String,
    val kind: String,
    val illustType: Int = 0,
    val title: String = "",
    val userName: String = "",
    val userId: String = "",
    val xRestrict: Int = 0,
    val aiType: Int = 0,
    val totalCount: Int = 1,
    val createdAt: Long = 0L,
    val sha256: String,
    val byteSize: Long,
    val mimeType: String,
    val pageIndex: Int = 0,
)

/**
 * File discovered in the download folder that does not match any verified local record
 * or trusted manifest hash. Isolated from `OfflineWorkStore` and `ReaderScreen`.
 */
data class DiscoveredExternalFile(
    val uri: String,
    val displayName: String,
    val relativePath: String = "",
    val byteSize: Long = 0L,
    val lastModifiedSec: Long = 0L,
    val mimeType: String = "",
    val inferredWorkId: String? = null,
    val inferredKind: String? = null,
    val inferredPageIndex: Int? = null,
)

/** Summary returned by an incremental or deep zero-Pixiv-network local sync check. */
data class DownloadSyncReport(
    val checkedCount: Int,
    val verifiedCount: Int,
    val missingCount: Int,
    val modifiedCount: Int,
    val restoredFromManifestCount: Int,
    val unverifiedFiles: List<DiscoveredExternalFile>,
    val truncated: Boolean,
    val syncedAtMillis: Long = System.currentTimeMillis(),
    val needsDirectoryAccess: Boolean = false,
)

enum class SingleFileVerifyStatus {
    VERIFIED,
    MISSING,
    MODIFIED,
    UNSAFE_FORMAT,
    TOO_LARGE,
    UNVERIFIED_NO_HASH,
}

data class SingleFileVerifyResult(
    val status: SingleFileVerifyStatus,
    val detectedMime: String = "",
    val sha256: String = "",
    val byteSize: Long = 0L,
    val lastModifiedSec: Long = 0L,
)

enum class ExternalOnlineVerifyOutcome {
    VERIFIED_IMPORTED,
    NOT_FOUND_ON_PIXIV,
    CONTENT_MISMATCH,
    RATE_LIMITED,
    UNSAFE_LOCAL_FILE,
    NETWORK_ERROR,
}

/**
 * Hardening utilities for downloaded media integrity, magic-byte MIME validation,
 * bounded reads, image pixel caps, and safe filename checks.
 */
object DownloadSecurity {
    const val MAX_NOVEL_TEXT_BYTES = 16L * 1024L * 1024L
    const val MAX_IMAGE_FILE_BYTES = 256L * 1024L * 1024L
    const val MAX_IMAGE_DIMENSION_PX = 32_768
    const val MAX_IMAGE_PIXELS = 200_000_000L
    const val MAX_SCAN_DEPTH = 4
    const val MAX_SCAN_FILES = 5_000
    const val ONLINE_VERIFY_COOLDOWN_MS = 5L * 60L * 1000L

    val ALLOWED_OPEN_MIMES: Set<String> = setOf(
        "image/jpeg",
        "image/png",
        "image/gif",
        "image/webp",
        "text/plain",
    )

    val DANGEROUS_MIMES: Set<String> = setOf(
        "application/vnd.android.package-archive",
        "text/html",
        "application/xhtml+xml",
        "image/svg+xml",
        "text/javascript",
        "application/javascript",
        "application/octet-stream",
    )

    private val DANGEROUS_EXTENSIONS = listOf(
        ".apk", ".apks", ".xapk",
        ".html", ".htm", ".xhtml", ".mht", ".mhtml",
        ".svg", ".svgz",
        ".js", ".mjs", ".cjs",
        ".sh", ".dex", ".jar", ".zip", ".exe", ".bat", ".cmd", ".ps1",
    )

    private val IMAGE_MIMES = setOf("image/jpeg", "image/png", "image/gif", "image/webp")
    private val PAGE_INDEX_REGEX = Regex("""[_-]p(\d+)(?:\.[A-Za-z0-9]+)?$""", RegexOption.IGNORE_CASE)
    private val WORK_ID_WITH_PAGE_REGEX = Regex("""(?:^|[^0-9])(\d{4,12})[_-]p\d+(?:\.[A-Za-z0-9]+)?$""", RegexOption.IGNORE_CASE)
    private val WORK_ID_FALLBACK_REGEX = Regex("""(?:^|[^0-9])(\d{5,12})(?:[^0-9]|$)""")
    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun isSafeExternalOpenMime(mime: String?): Boolean {
        val normalized = mime?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return normalized in ALLOWED_OPEN_MIMES && normalized !in DANGEROUS_MIMES
    }

    fun isImageMime(mime: String?): Boolean {
        val normalized = mime?.substringBefore(';')?.trim()?.lowercase() ?: return false
        return normalized in IMAGE_MIMES
    }

    /**
     * Checks for traversal segments, control characters, Unicode bidi overrides,
     * and executable / active-web extensions.
     */
    fun hasDangerousFilenameChars(name: String): Boolean {
        if (name.isBlank()) return true
        if (name.contains('/') || name.contains('\\') || name.contains("..")) return true
        for (ch in name) {
            val code = ch.code
            if (code < 0x20 || code == 0x7F) return true
            if (code in 0x202A..0x202E || code in 0x2066..0x2069 || code == 0x200E || code == 0x200F) {
                return true
            }
        }
        val lower = name.trim().lowercase()
        return DANGEROUS_EXTENSIONS.any { ext -> lower.endsWith(ext) }
    }

    /**
     * Sniffs MIME strictly from file header bytes. Returns dangerous MIME strings for
     * active web / binary containers so callers reject them explicitly instead of falling back.
     */
    fun detectMagicMime(header: ByteArray, length: Int = header.size): String? {
        val n = length.coerceIn(0, header.size)
        if (n == 0) return null

        // JPEG: FF D8 FF
        if (n >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) return "image/jpeg"

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (n >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() &&
            header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() &&
            header[7] == 0x0A.toByte()
        ) return "image/png"

        // GIF: GIF87a / GIF89a
        if (n >= 6 &&
            header[0] == 'G'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == '8'.code.toByte() &&
            (header[4] == '7'.code.toByte() || header[4] == '9'.code.toByte()) &&
            header[5] == 'a'.code.toByte()
        ) return "image/gif"

        // WebP: RIFF????WEBP
        if (n >= 12 &&
            header[0] == 'R'.code.toByte() &&
            header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() &&
            header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() &&
            header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() &&
            header[11] == 'P'.code.toByte()
        ) return "image/webp"

        // ZIP / APK: PK 03 04
        if (n >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte()) &&
            (header[3] == 0x04.toByte() || header[3] == 0x06.toByte() || header[3] == 0x08.toByte())
        ) return "application/vnd.android.package-archive"

        // ELF / PE / Java class binaries
        if (n >= 4 &&
            header[0] == 0x7F.toByte() &&
            header[1] == 'E'.code.toByte() &&
            header[2] == 'L'.code.toByte() &&
            header[3] == 'F'.code.toByte()
        ) return "application/octet-stream"
        if (n >= 2 && header[0] == 'M'.code.toByte() && header[1] == 'Z'.code.toByte()) {
            return "application/octet-stream"
        }

        // Check UTF-8 text and reject active markup headers (HTML / SVG / XML).
        if (!isSafeUtf8TextSample(header, n)) return null
        val start = if (n >= 3 &&
            header[0] == 0xEF.toByte() &&
            header[1] == 0xBB.toByte() &&
            header[2] == 0xBF.toByte()
        ) 3 else 0
        val sampleText = String(header, start, (n - start).coerceAtMost(512), Charsets.UTF_8)
            .trimStart()
            .lowercase()
        if (sampleText.startsWith("<!doctype html") ||
            sampleText.startsWith("<html") ||
            sampleText.startsWith("<head") ||
            sampleText.startsWith("<body") ||
            sampleText.startsWith("<script")
        ) return "text/html"
        if (sampleText.startsWith("<svg") || sampleText.startsWith("<?xml")) {
            return if (sampleText.contains("<svg")) "image/svg+xml" else "text/html"
        }
        return "text/plain"
    }

    /**
     * Checks that a prefix byte slice is valid UTF-8 without NUL or binary control bytes.
     * Trailing incomplete multi-byte code points at the buffer boundary are permitted.
     */
    fun isSafeUtf8TextSample(bytes: ByteArray, length: Int = bytes.size): Boolean {
        val n = length.coerceIn(0, bytes.size)
        if (n <= 0) return false
        var i = 0
        if (n >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            i = 3
            if (i >= n) return false
        }
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) {
                if (b == 0x00 || (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D) || b == 0x7F) {
                    return false
                }
                i++
            } else {
                val needed = when {
                    b in 0xC2..0xDF -> 2
                    b in 0xE0..0xEF -> 3
                    b in 0xF0..0xF4 -> 4
                    else -> return false
                }
                if (i + needed > n) {
                    // Truncated at sample boundary: validate the available continuation bytes.
                    for (j in i + 1 until n) {
                        val cont = bytes[j].toInt() and 0xFF
                        if (cont !in 0x80..0xBF) return false
                    }
                    return true
                }
                for (j in 1 until needed) {
                    val cont = bytes[i + j].toInt() and 0xFF
                    if (cont !in 0x80..0xBF) return false
                }
                // Reject overlong encodings and UTF-16 surrogates.
                val b1 = bytes[i + 1].toInt() and 0xFF
                if (needed == 3 && ((b == 0xE0 && b1 < 0xA0) || (b == 0xED && b1 >= 0xA0))) return false
                if (needed == 4 && ((b == 0xF0 && b1 < 0x90) || (b == 0xF4 && b1 >= 0x90))) return false
                i += needed
            }
        }
        return true
    }

    fun computeSha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.toHex()
    }

    fun computeSha256Hex(input: InputStream, maxBytes: Long = Long.MAX_VALUE): Pair<String, Long> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalStateException("file_too_large")
            }
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHex() to total
    }

    /** Constant-time hex SHA-256 equality check. */
    fun hashesEqual(expectedHex: String, actualHex: String): Boolean {
        val a = expectedHex.trim().lowercase().toByteArray(Charsets.US_ASCII)
        val b = actualHex.trim().lowercase().toByteArray(Charsets.US_ASCII)
        return a.isNotEmpty() && MessageDigest.isEqual(a, b)
    }

    /**
     * Reads up to [maxBytes] of strict UTF-8 text without NUL/control bytes.
     * Returns `null` if the stream exceeds [maxBytes], is empty, or fails UTF-8 decoding.
     */
    fun readBoundedUtf8Text(input: InputStream, maxBytes: Long = MAX_NOVEL_TEXT_BYTES): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buffer, 0, read)
        }
        val bytes = out.toByteArray()
        if (bytes.isEmpty()) return null
        val start = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0
        if (start >= bytes.size) return null
        for (i in start until bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 0x00 || (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D) || b == 0x7F) {
                return null
            }
        }
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching {
            decoder.decode(ByteBuffer.wrap(bytes, start, bytes.size - start)).toString()
        }.getOrNull()
    }

    /** Normalizes line endings and strips BOM for deterministic novel body comparison. */
    fun normalizeNovelTextForCompare(text: String): String =
        text.removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()

    /**
     * Advisory-only hint extracted from a filename for user confirmation dialogs.
     * NEVER trust this output to authorize opening or auto-fetching a Pixiv work.
     */
    fun inferWorkIdentityFromFileName(fileName: String): Triple<String?, String?, Int?> {
        if (fileName.isBlank()) return Triple(null, null, null)
        val kind = if (fileName.endsWith(".txt", ignoreCase = true)) {
            HistoryEntry.KIND_NOVEL
        } else {
            HistoryEntry.KIND_ILLUST
        }
        val pageIndex = PAGE_INDEX_REGEX.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val idFromPage = WORK_ID_WITH_PAGE_REGEX.find(fileName)?.groupValues?.getOrNull(1)
        val workId = idFromPage ?: WORK_ID_FALLBACK_REGEX.findAll(fileName)
            .map { it.groupValues[1] }
            .lastOrNull()
        return Triple(workId, kind, pageIndex)
    }

    /**
     * Checks whether decoded local image bounds are consistent with the remote Pixiv preview.
     *
     * For single-page works or page 0, requires exact pixel match or a downscaled copy matching
     * the remote aspect ratio within 3%. For secondary pages of multi-page works (`pageIndex > 0`),
     * accepts any valid positive dimensions as long as `pageIndex` is in range.
     */
    fun isImageDimensionsCompatible(
        localWidth: Int,
        localHeight: Int,
        remoteWidth: Int,
        remoteHeight: Int,
        pageIndex: Int?,
        remotePageCount: Int,
    ): Boolean {
        if (localWidth <= 0 || localHeight <= 0) return false
        if (pageIndex != null && remotePageCount > 0 && (pageIndex < 0 || pageIndex >= remotePageCount)) {
            return false
        }
        val checkFirstPageDimensions = remoteWidth > 0 &&
            remoteHeight > 0 &&
            (pageIndex == null || pageIndex == 0 || remotePageCount <= 1)
        if (!checkFirstPageDimensions) return true
        if (localWidth == remoteWidth && localHeight == remoteHeight) return true
        if (localWidth > remoteWidth || localHeight > remoteHeight) return false
        val localRatio = localWidth.toDouble() / localHeight.toDouble()
        val remoteRatio = remoteWidth.toDouble() / remoteHeight.toDouble()
        return kotlin.math.abs(localRatio - remoteRatio) / remoteRatio <= 0.03
    }

    /**
     * Performs full JIT integrity validation on a single `content://` URI before opening:
     * scheme check, magic-byte MIME sniff, image dimension/pixel cap or text UTF-8 check,
     * bounded streaming SHA-256, and constant-time comparison when [expectedSha256] is provided.
     */
    fun verifyContentUri(
        context: Context,
        uriString: String,
        expectedSha256: String? = null,
        expectedSize: Long? = null,
        expectNovelText: Boolean? = null,
    ): SingleFileVerifyResult {
        if (uriString.isBlank()) return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)
        if (!"content".equals(uri.scheme, ignoreCase = true)) {
            return SingleFileVerifyResult(SingleFileVerifyStatus.UNSAFE_FORMAT)
        }
        val resolver = context.contentResolver
        val (metaSize, metaModifiedSec) = queryContentMetadata(resolver, uri)

        val maxAllowedBytes = when (expectNovelText) {
            true -> MAX_NOVEL_TEXT_BYTES
            false -> MAX_IMAGE_FILE_BYTES
            null -> MAX_IMAGE_FILE_BYTES
        }
        if (metaSize > maxAllowedBytes) {
            return SingleFileVerifyResult(
                status = SingleFileVerifyStatus.TOO_LARGE,
                byteSize = metaSize,
                lastModifiedSec = metaModifiedSec,
            )
        }

        // First pass: header sniff + MIME policy enforcement.
        val headerBuf = ByteArray(4096)
        val headerLen = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                var offset = 0
                while (offset < headerBuf.size) {
                    val r = input.read(headerBuf, offset, headerBuf.size - offset)
                    if (r < 0) break
                    offset += r
                }
                offset
            }
        }.getOrNull() ?: return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)

        if (headerLen <= 0) {
            return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)
        }

        val detectedMime = detectMagicMime(headerBuf, headerLen)
            ?: return SingleFileVerifyResult(SingleFileVerifyStatus.UNSAFE_FORMAT)
        if (!isSafeExternalOpenMime(detectedMime)) {
            return SingleFileVerifyResult(SingleFileVerifyStatus.UNSAFE_FORMAT, detectedMime = detectedMime)
        }
        if (expectNovelText == true && detectedMime != "text/plain") {
            return SingleFileVerifyResult(SingleFileVerifyStatus.UNSAFE_FORMAT, detectedMime = detectedMime)
        }
        if (expectNovelText == false && !isImageMime(detectedMime)) {
            return SingleFileVerifyResult(SingleFileVerifyStatus.UNSAFE_FORMAT, detectedMime = detectedMime)
        }
        if (detectedMime == "text/plain" && metaSize > MAX_NOVEL_TEXT_BYTES) {
            return SingleFileVerifyResult(
                status = SingleFileVerifyStatus.TOO_LARGE,
                detectedMime = detectedMime,
                byteSize = metaSize,
                lastModifiedSec = metaModifiedSec,
            )
        }

        // Enforce dimension & pixel caps on images before trusting them for display/open.
        if (isImageMime(detectedMime)) {
            val boundsOk = runCatching {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, opts)
                }
                val w = opts.outWidth
                val h = opts.outHeight
                w > 0 && h > 0 &&
                    w <= MAX_IMAGE_DIMENSION_PX &&
                    h <= MAX_IMAGE_DIMENSION_PX &&
                    w.toLong() * h.toLong() <= MAX_IMAGE_PIXELS
            }.getOrDefault(false)
            if (!boundsOk) {
                return SingleFileVerifyResult(
                    status = SingleFileVerifyStatus.UNSAFE_FORMAT,
                    detectedMime = detectedMime,
                    byteSize = metaSize,
                    lastModifiedSec = metaModifiedSec,
                )
            }
        }

        // Fast-fail if expected byte size disagrees with actual reported size.
        val hashLimit = if (detectedMime == "text/plain") MAX_NOVEL_TEXT_BYTES else MAX_IMAGE_FILE_BYTES
        val hashResult = runCatching {
            resolver.openInputStream(uri)?.use { input ->
                computeSha256Hex(input, maxBytes = hashLimit)
            }
        }.getOrElse { err ->
            return if (err.message == "file_too_large") {
                SingleFileVerifyResult(
                    status = SingleFileVerifyStatus.TOO_LARGE,
                    detectedMime = detectedMime,
                    byteSize = metaSize,
                    lastModifiedSec = metaModifiedSec,
                )
            } else {
                SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)
            }
        } ?: return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)

        val (actualSha256, actualSize) = hashResult
        if (actualSize <= 0L) {
            return SingleFileVerifyResult(SingleFileVerifyStatus.MISSING)
        }
        val finalSize = if (actualSize > 0L) actualSize else metaSize
        if (expectedSize != null && expectedSize > 0L && finalSize != expectedSize) {
            return SingleFileVerifyResult(
                status = SingleFileVerifyStatus.MODIFIED,
                detectedMime = detectedMime,
                sha256 = actualSha256,
                byteSize = finalSize,
                lastModifiedSec = metaModifiedSec,
            )
        }
        if (expectedSha256.isNullOrBlank()) {
            return SingleFileVerifyResult(
                status = SingleFileVerifyStatus.UNVERIFIED_NO_HASH,
                detectedMime = detectedMime,
                sha256 = actualSha256,
                byteSize = finalSize,
                lastModifiedSec = metaModifiedSec,
            )
        }
        val matched = hashesEqual(expectedSha256, actualSha256)
        return SingleFileVerifyResult(
            status = if (matched) SingleFileVerifyStatus.VERIFIED else SingleFileVerifyStatus.MODIFIED,
            detectedMime = detectedMime,
            sha256 = actualSha256,
            byteSize = finalSize,
            lastModifiedSec = metaModifiedSec,
        )
    }

    /** Lightweight metadata lookup without reading or hashing file contents. */
    fun queryContentMetadata(
        resolver: android.content.ContentResolver,
        uri: Uri,
    ): Pair<Long, Long> {
        val isSafDocument = uri.authority?.contains("documents") == true ||
            uri.toString().contains("/document/")
        val projection = if (isSafDocument) {
            arrayOf(
                OpenableColumns.SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            )
        } else {
            arrayOf(
                OpenableColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
            )
        }
        return runCatching {
            resolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use 0L to 0L
                val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                val modSec = if (isSafDocument) {
                    val docModCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    if (docModCol >= 0 && !cursor.isNull(docModCol) && cursor.getLong(docModCol) > 0L) {
                        cursor.getLong(docModCol) / 1000L
                    } else 0L
                } else {
                    val dateModCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    if (dateModCol >= 0 && !cursor.isNull(dateModCol) && cursor.getLong(dateModCol) > 0L) {
                        cursor.getLong(dateModCol)
                    } else 0L
                }
                size to modSec
            } ?: (0L to 0L)
        }.getOrDefault(0L to 0L)
    }

    private fun ByteArray.toHex(): String {
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }
}
