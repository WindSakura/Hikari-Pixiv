package moe.huiguang.pixiv.ui.profile

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class AccountCoverCacheTest {

    private lateinit var tempDir: File
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val hitCount = AtomicInteger(0)

    private val fakePngBytes = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(),
    )
    private val fakePngBytesV2 = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), '2'.code.toByte(),
    )
    @Volatile
    private var serveV2 = false

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("account_cover_cache_test").toFile()
        hitCount.set(0)
        serveV2 = false
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/cover") { ex ->
            hitCount.incrementAndGet()
            val body = if (ex.requestURI.path.endsWith("bad.png")) {
                "<html>not an image</html>".toByteArray()
            } else if (serveV2) {
                fakePngBytesV2
            } else {
                fakePngBytes
            }
            ex.sendResponseHeaders(200, body.size.toLong())
            ex.responseBody.use { it.write(body) }
            ex.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
        tempDir.deleteRecursively()
    }

    @Test
    fun cachesDownloadsSkipsDuplicateRefreshesAndClearsCleanly() = runBlocking {
        val cache = AccountCoverCache(tempDir, OkHttpClient(), allowLoopbackForTest = true)
        val url1 = "$baseUrl/cover/1.png"

        assertTrue(cache.syncIfNeeded("42", url1, forceRefresh = false))
        assertEquals(1, hitCount.get())
        val firstUri = cache.cachedFileUri("42")
        assertNotNull(firstUri)
        assertEquals(url1, cache.cachedRemoteUrl("42"))

        // Reload from index.json -> still cached without extra HTTP request.
        val reloaded = AccountCoverCache(tempDir, OkHttpClient(), allowLoopbackForTest = true)
        assertEquals(firstUri, reloaded.cachedFileUri("42"))
        assertFalse(reloaded.syncIfNeeded("42", url1, forceRefresh = false))
        assertEquals(1, hitCount.get())

        // Force refresh with identical bytes checks server but keeps existing file URI (no churn).
        assertFalse(reloaded.syncIfNeeded("42", url1, forceRefresh = true))
        assertEquals(2, hitCount.get())
        assertEquals(firstUri, reloaded.cachedFileUri("42"))

        // Force refresh when server bytes change rotates the file URI.
        serveV2 = true
        Thread.sleep(15L)
        assertTrue(reloaded.syncIfNeeded("42", url1, forceRefresh = true))
        assertEquals(3, hitCount.get())
        val secondUri = reloaded.cachedFileUri("42")
        assertNotNull(secondUri)
        assertNotEquals(firstUri, secondUri)

        // Invalid image payload is rejected without clobbering existing cached file.
        assertFalse(reloaded.syncIfNeeded("42", "$baseUrl/cover/bad.png", forceRefresh = true))
        assertEquals(secondUri, reloaded.cachedFileUri("42"))

        // Empty remote URL clears the cached cover.
        assertTrue(reloaded.syncIfNeeded("42", ""))
        assertNull(reloaded.cachedFileUri("42"))
        assertNull(reloaded.cachedRemoteUrl("42"))
    }

    @Test
    fun hashesUidInIndexAndFilenamesAndMigratesLegacyEntries() = runBlocking {
        val cache = AccountCoverCache(tempDir, OkHttpClient(), allowLoopbackForTest = true)
        val url1 = "$baseUrl/cover/1.png"
        assertTrue(cache.syncIfNeeded("42987654", url1, forceRefresh = false))
        val indexText = File(tempDir, "index.tsv").readText(Charsets.UTF_8)
        assertFalse(indexText.contains("42987654"))
        val fileNames = tempDir.listFiles()?.map { it.name }.orEmpty()
        assertTrue(fileNames.none { it.contains("42987654") })

        // Legacy plaintext-UID index entry loads and migrates to hashed filename without leaking raw UID.
        val legacyDir = Files.createTempDirectory("account_cover_legacy_test").toFile()
        try {
            val legacyUid = "76543210"
            val legacyFile = File(legacyDir, "cover_${legacyUid}_100.img")
            legacyFile.writeBytes(fakePngBytes)
            File(legacyDir, "index.tsv").writeText(
                "$legacyUid\t${java.net.URLEncoder.encode(url1, "UTF-8")}\t${legacyFile.name}",
                Charsets.UTF_8,
            )
            val legacyCache = AccountCoverCache(legacyDir, OkHttpClient(), allowLoopbackForTest = true)
            assertNotNull(legacyCache.cachedFileUri(legacyUid))
            assertTrue(legacyCache.syncIfNeeded(legacyUid, url1, forceRefresh = false))
            assertFalse(legacyFile.exists())
            assertFalse(File(legacyDir, "index.tsv").readText(Charsets.UTF_8).contains(legacyUid))
            legacyCache.clear(legacyUid)
            assertNull(legacyCache.cachedFileUri(legacyUid))
        } finally {
            legacyDir.deleteRecursively()
        }
    }
}
