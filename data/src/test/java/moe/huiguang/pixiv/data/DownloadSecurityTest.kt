package moe.huiguang.pixiv.data

import moe.huiguang.pixiv.data.media.DownloadSecurity
import moe.huiguang.pixiv.data.model.HistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class DownloadSecurityTest {

    @Test
    fun detectMagicMime_identifiesAllowedImageHeadersAndRejectsDangerousFormats() {
        assertEquals("image/jpeg", DownloadSecurity.detectMagicMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals(
            "image/png",
            DownloadSecurity.detectMagicMime(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)),
        )
        assertEquals("image/gif", DownloadSecurity.detectMagicMime("GIF89a1234".toByteArray()))
        assertEquals("image/webp", DownloadSecurity.detectMagicMime("RIFF\u0001\u0002\u0003\u0004WEBP".toByteArray()))
        assertEquals("text/plain", DownloadSecurity.detectMagicMime("第一章 夜空の光\n本文".toByteArray(Charsets.UTF_8)))

        val apk = DownloadSecurity.detectMagicMime(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime(apk))
        val html = DownloadSecurity.detectMagicMime("<!DOCTYPE html><html><body>phish</body></html>".toByteArray())
        assertFalse(DownloadSecurity.isSafeExternalOpenMime(html))
        val svg = DownloadSecurity.detectMagicMime("<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".toByteArray())
        assertFalse(DownloadSecurity.isSafeExternalOpenMime(svg))
        val elf = DownloadSecurity.detectMagicMime(byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime(elf))
        assertNull(DownloadSecurity.detectMagicMime(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
    }

    @Test
    fun isSafeUtf8TextSample_handlesCjkBoundaryAndRejectsBinaryControlChars() {
        val cjk = "星屑の記憶".toByteArray(Charsets.UTF_8)
        assertTrue(DownloadSecurity.isSafeUtf8TextSample(cjk))
        // Truncate right in the middle of a 3-byte UTF-8 sequence (header buffer boundary).
        assertTrue(DownloadSecurity.isSafeUtf8TextSample(cjk, length = 4))
        assertFalse(DownloadSecurity.isSafeUtf8TextSample(byteArrayOf('a'.code.toByte(), 0x00, 'b'.code.toByte())))
        assertFalse(DownloadSecurity.isSafeUtf8TextSample(byteArrayOf(0xFF.toByte(), 0xFE.toByte())))
        assertFalse(DownloadSecurity.isSafeUtf8TextSample(ByteArray(0)))
    }

    @Test
    fun hasDangerousFilenameChars_catchesTraversalBidiAndActiveExtensions() {
        assertFalse(DownloadSecurity.hasDangerousFilenameChars("Mochizuki_12345678_p0.jpg"))
        assertFalse(DownloadSecurity.hasDangerousFilenameChars("星屑の記憶_98765432.txt"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("../secret.jpg"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("sub/file.jpg"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("evil\u202Egpj.apk"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("fake_novel.html"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("payload.svg"))
        assertTrue(DownloadSecurity.hasDangerousFilenameChars("installer.apk"))
    }

    @Test
    fun computeSha256Hex_andBoundedRead_enforceCapsAndNormalization() {
        val sample = "\uFEFF第一章\r\n第二行  \r".toByteArray(Charsets.UTF_8)
        val expectedHash = DownloadSecurity.computeSha256Hex(sample)
        val (streamHash, size) = DownloadSecurity.computeSha256Hex(ByteArrayInputStream(sample), maxBytes = 1024L)
        assertEquals(expectedHash, streamHash)
        assertEquals(sample.size.toLong(), size)
        assertTrue(DownloadSecurity.hashesEqual(expectedHash.uppercase(), streamHash))
        assertFalse(DownloadSecurity.hashesEqual(expectedHash, "0".repeat(64)))

        val text = DownloadSecurity.readBoundedUtf8Text(ByteArrayInputStream(sample), maxBytes = 1024L)
        assertNotNull(text)
        assertEquals("第一章\n第二行", DownloadSecurity.normalizeNovelTextForCompare(text!!))
        assertNull(DownloadSecurity.readBoundedUtf8Text(ByteArrayInputStream(sample), maxBytes = 5L))
        assertNull(DownloadSecurity.readBoundedUtf8Text(ByteArrayInputStream(byteArrayOf('h'.code.toByte(), 0x00, 'i'.code.toByte()))))
    }

    @Test
    fun inferWorkIdentityFromFileName_extractsAdvisoryHints() {
        assertEquals(
            Triple("12345678", HistoryEntry.KIND_ILLUST, 2),
            DownloadSecurity.inferWorkIdentityFromFileName("artist_12345678_p2.png"),
        )
        assertEquals(
            Triple("87654321", HistoryEntry.KIND_NOVEL, null),
            DownloadSecurity.inferWorkIdentityFromFileName("2026_87654321.txt"),
        )
        assertEquals(
            Triple(null, HistoryEntry.KIND_ILLUST, null),
            DownloadSecurity.inferWorkIdentityFromFileName("random_wallpaper.jpg"),
        )
    }

    @Test
    fun isSafeExternalOpenMime_enforcesAllowlist() {
        assertTrue(DownloadSecurity.isSafeExternalOpenMime("image/jpeg"))
        assertTrue(DownloadSecurity.isSafeExternalOpenMime("text/plain; charset=utf-8"))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime("application/vnd.android.package-archive"))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime("text/html"))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime("image/svg+xml"))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime("application/octet-stream"))
        assertFalse(DownloadSecurity.isSafeExternalOpenMime(null))
    }

    @Test
    fun isImageDimensionsCompatible_validatesBoundsRatioAndPageRange() {
        assertTrue(DownloadSecurity.isImageDimensionsCompatible(1000, 2000, 1000, 2000, pageIndex = 0, remotePageCount = 1))
        assertTrue(DownloadSecurity.isImageDimensionsCompatible(500, 1000, 1000, 2000, pageIndex = null, remotePageCount = 1))
        assertFalse(DownloadSecurity.isImageDimensionsCompatible(2000, 1000, 1000, 2000, pageIndex = 0, remotePageCount = 1))
        assertFalse(DownloadSecurity.isImageDimensionsCompatible(1500, 3000, 1000, 2000, pageIndex = 0, remotePageCount = 1))
        assertFalse(DownloadSecurity.isImageDimensionsCompatible(0, 1000, 1000, 2000, pageIndex = 0, remotePageCount = 1))
        assertFalse(DownloadSecurity.isImageDimensionsCompatible(800, 800, 1000, 2000, pageIndex = 5, remotePageCount = 3))
        assertTrue(DownloadSecurity.isImageDimensionsCompatible(800, 800, 1000, 2000, pageIndex = 1, remotePageCount = 3))
    }
}
