package moe.huiguang.pixiv.data.sync

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.runBlocking
import moe.huiguang.pixiv.data.model.ReadingMark
import moe.huiguang.pixiv.data.net.WebDavClient
import moe.huiguang.pixiv.data.store.FavoriteStore
import moe.huiguang.pixiv.data.store.KeyValueStore
import moe.huiguang.pixiv.data.store.ReadingStore
import moe.huiguang.pixiv.data.store.SettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class InMemoryStore : KeyValueStore {
    private val map = ConcurrentHashMap<String, Any>()
    override fun getString(key: String): String? = map[key] as? String
    override fun putString(key: String, value: String) { map[key] = value }
    override fun getBoolean(key: String, default: Boolean): Boolean = (map[key] as? Boolean) ?: default
    override fun putBoolean(key: String, value: Boolean) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

class WebDavSyncEngineTest {

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private lateinit var remoteFiles: ConcurrentHashMap<String, String>

    @Before
    fun setUp() {
        remoteFiles = ConcurrentHashMap()
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dav/") { ex ->
            val path = ex.requestURI.path.trimEnd('/')
            val bodyBytes = ex.requestBody.readBytes()
            when (ex.requestMethod) {
                "MKCOL" -> ex.sendResponseHeaders(201, -1)
                "PUT" -> {
                    remoteFiles[path] = String(bodyBytes, Charsets.UTF_8)
                    ex.sendResponseHeaders(201, -1)
                }
                "GET" -> {
                    val content = remoteFiles[path]
                    if (content == null) {
                        ex.sendResponseHeaders(404, -1)
                    } else {
                        val bytes = content.toByteArray(Charsets.UTF_8)
                        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                        ex.sendResponseHeaders(200, bytes.size.toLong())
                        ex.responseBody.use { it.write(bytes) }
                    }
                }
                "DELETE" -> {
                    remoteFiles.remove(path)
                    ex.sendResponseHeaders(204, -1)
                }
                "PROPFIND" -> {
                    val prefix = "$path/"
                    val responses = remoteFiles.keys
                        .filter { it.startsWith(prefix) && !it.removePrefix(prefix).contains('/') }
                        .joinToString("") { filePath ->
                            "<d:response><d:href>$filePath</d:href><d:propstat><d:prop><d:getcontentlength>${remoteFiles[filePath]?.length ?: 0}</d:getcontentlength></d:prop></d:propstat></d:response>"
                        }
                    val bytes = """<?xml version="1.0" encoding="utf-8"?><d:multistatus xmlns:d="DAV:">$responses</d:multistatus>"""
                        .toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/xml; charset=utf-8")
                    ex.sendResponseHeaders(207, bytes.size.toLong())
                    ex.responseBody.use { it.write(bytes) }
                }
                else -> ex.sendResponseHeaders(405, -1)
            }
            ex.close()
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}/dav/"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun mergePropagatesIndependentEditsAndRemovalsAcrossRestarts() = runBlocking {
        val cfg = WebDavConfig(baseUrl, "u", "p")
        val a = InMemoryStore()
        val b = InMemoryStore()
        suspend fun sync(kv: InMemoryStore, mode: SyncMode = SyncMode.SMART_MERGE) {
            WebDavSyncEngine(WebDavClient(), SettingsStore(kv), ReadingStore(kv), FavoriteStore(kv)).sync(cfg, mode)
        }
        SettingsStore(a).apply {
            toggleFavoriteTag("art")
            toggleBlockedTag("art")
            toggleBlockedTag("blue")
            setReaderFontSize(20)
        }
        sync(a)
        sync(b)
        SettingsStore(a).apply {
            setReaderFontSize(21)
            toggleFavoriteTag("art")
        }
        SettingsStore(b).apply {
            setReaderHorizontalMargin(30)
            removeBlockedTags(setOf("blue", "absent"))
        }
        sync(a)
        sync(b)
        sync(a)
        for (kv in listOf(a, b)) {
            val state = SettingsStore(kv).current
            assertEquals(21, state.reader.fontSize)
            assertEquals(30, state.reader.horizontalMargin)
            assertTrue(state.favoriteTags.isEmpty())
            assertEquals(listOf("art"), state.blockedTags)
        }
        SettingsStore(a).toggleFavoriteTag("art")
        sync(a)
        sync(b)
        assertEquals(listOf("art"), SettingsStore(b).current.favoriteTags)
        SettingsStore(b).setReaderFontSize(18)
        sync(b, SyncMode.DOWNLOAD_OVERWRITE)
        assertEquals(21, SettingsStore(b).current.reader.fontSize)
    }

    @Test
    fun untimedBackupFillsUntouchedFieldsWithoutRevivingDeletedTags() {
        val store = SettingsStore(InMemoryStore())
        store.setReaderFontSize(21)
        store.toggleBlockedTag("test")
        store.toggleBlockedTag("test")
        store.applySyncSettingsJson(org.json.JSONObject("""{"reader":{"fontSize":16,"horizontalMargin":30}}"""), merge = true)
        store.applySyncTags(org.json.JSONObject("""{"blockedTags":["test","legacy"]}"""), merge = true)
        assertEquals(21, store.current.reader.fontSize)
        assertEquals(30, store.current.reader.horizontalMargin)
        assertEquals(listOf("legacy"), store.current.blockedTags)
    }

    @Test
    fun immersiveOffSurvivesRestartAndSmartMergeWhileBackupCanRestoreIt() = runBlocking {
        val kv = InMemoryStore()
        val settings = SettingsStore(kv)
        val engine = WebDavSyncEngine(WebDavClient(), settings, ReadingStore(kv), FavoriteStore(kv))
        val cfg = WebDavConfig(baseUrl, "u", "p")
        settings.setImmersiveViewing(true)
        engine.sync(cfg, SyncMode.UPLOAD_OVERWRITE)
        settings.setImmersiveViewing(false)
        assertFalse(SettingsStore(kv).current.immersiveViewing)
        engine.sync(cfg, SyncMode.SMART_MERGE)
        assertFalse(SettingsStore(kv).current.immersiveViewing)
        val snapshot = engine.listBackups(cfg).single()
        settings.setImmersiveViewing(false)
        engine.restoreBackup(cfg, snapshot.fileName)
        assertTrue(SettingsStore(kv).current.immersiveViewing)
    }

    @Test(expected = IllegalStateException::class)
    fun syncAccountTokens_withoutPassphraseIsRefused(): Unit = runBlocking {
        val store = InMemoryStore()
        val engine = WebDavSyncEngine(
            client = WebDavClient(),
            settings = SettingsStore(store),
            reading = ReadingStore(store),
            favorites = FavoriteStore(store),
        )
        val cfg = WebDavConfig(
            serverUrl = baseUrl,
            username = "u",
            password = "p",
            passphrase = "",
            syncAccountTokens = true,
        )
        engine.sync(cfg, SyncMode.SMART_MERGE)
    }

    @Test
    fun smartMerge_syncsEncryptedSecretsAndMergesTagsAndReading() = runBlocking {
        val kvA = InMemoryStore()
        val settingsA = SettingsStore(kvA)
        val readingA = ReadingStore(kvA)
        val favA = FavoriteStore(kvA)
        settingsA.toggleFavoriteTag("original")
        settingsA.saveOAuthSession("acc-A", "ref-A", 2000L, "10001")
        settingsA.setTranslationLlmApiKey("sk-secret-key")
        readingA.saveAuto(ReadingMark("n1", "Novel 1", blockIndex = 5, totalBlocks = 20, updatedAt = 100L, bookmarked = false))
        favA.setSeriesFollowed("s1", true)

        val engineA = WebDavSyncEngine(WebDavClient(), settingsA, readingA, favA)
        val cfg = WebDavConfig(
            serverUrl = baseUrl,
            username = "u",
            password = "p",
            remoteDir = "huiguang",
            passphrase = "strong-passphrase-123",
            encryptAllData = true,
            syncAccountTokens = true,
        )

        val uploadRes = engineA.sync(cfg, SyncMode.SMART_MERGE)
        assertTrue("secrets" in uploadRes.encryptedModules)
        assertTrue("settings" in uploadRes.encryptedModules)
        val rawSecrets = remoteFiles["/dav/huiguang/secrets.enc.json"]!!
        assertTrue(SyncCrypto.isEncryptedEnvelope(rawSecrets))
        assertFalse(rawSecrets.contains("ref-A"))
        assertFalse(rawSecrets.contains("sk-secret-key"))

        // Second device with different local tag & newer reading mark
        val kvB = InMemoryStore()
        val settingsB = SettingsStore(kvB)
        val readingB = ReadingStore(kvB)
        val favB = FavoriteStore(kvB)
        settingsB.toggleFavoriteTag("landscape")
        readingB.saveAuto(ReadingMark("n1", "Novel 1", blockIndex = 12, totalBlocks = 20, updatedAt = 500L, bookmarked = false))
        val engineB = WebDavSyncEngine(WebDavClient(), settingsB, readingB, favB)

        val mergeRes = engineB.sync(cfg, SyncMode.SMART_MERGE)
        assertTrue(mergeRes.accountsChanged)
        assertEquals(setOf("landscape", "original"), settingsB.current.favoriteTags.toSet())
        assertEquals(12, readingB.mark("n1")?.blockIndex)
        assertTrue(favB.isSeriesFollowed("s1"))
        assertEquals("ref-A", settingsB.current.session?.refreshToken)
        assertEquals("sk-secret-key", settingsB.current.translationLlmApiKey)
        assertTrue(mergeRes.backupCreated != null)

        // Wrong passphrase must fail before mutating a third device
        val kvC = InMemoryStore()
        val settingsC = SettingsStore(kvC)
        val engineC = WebDavSyncEngine(WebDavClient(), settingsC, ReadingStore(kvC), FavoriteStore(kvC))
        var threw = false
        try {
            engineC.sync(cfg.copy(passphrase = "wrong-pass"), SyncMode.DOWNLOAD_OVERWRITE)
        } catch (_: SyncDecryptionException) {
            threw = true
        }
        assertTrue(threw)
        assertEquals(null, settingsC.current.session)
        assertTrue(settingsC.current.favoriteTags.isEmpty())

        // Report what the server actually stored, irrespective of the local upload preference.
        val downloaded = engineC.sync(cfg.copy(encryptAllData = false), SyncMode.DOWNLOAD_OVERWRITE)
        assertEquals(uploadRes.encryptedModules.toSet(), downloaded.encryptedModules.toSet())
        engineA.sync(cfg.copy(encryptAllData = false), SyncMode.UPLOAD_OVERWRITE)
        val partial = engineC.sync(cfg, SyncMode.DOWNLOAD_OVERWRITE)
        assertEquals(listOf("secrets"), partial.encryptedModules)
    }
}
