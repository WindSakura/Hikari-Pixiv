package moe.huiguang.pixiv.data.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.IllustDetail
import moe.huiguang.pixiv.data.model.IllustPage
import moe.huiguang.pixiv.data.model.NovelDetail
import moe.huiguang.pixiv.data.net.sanitizeUserFacingError
import moe.huiguang.pixiv.data.store.SettingsStore
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

sealed interface DownloadPageTarget {
    val pageIndex: Int

    data class RemoteImage(
        override val pageIndex: Int,
        val url: String,
    ) : DownloadPageTarget

    data class TextFile(
        override val pageIndex: Int = 0,
        val content: String,
        val extension: String = "txt",
    ) : DownloadPageTarget
}

data class DownloadWorkRequest(
    val workId: String,
    val kind: String,
    val illustType: Int = 0,
    val title: String,
    val userName: String,
    val userId: String = "",
    val thumbUrl: String = "",
    val xRestrict: Int = 0,
    val aiType: Int = 0,
    val typeLabel: String,
    val items: List<DownloadPageTarget>,
    val offlineIllust: IllustDetail? = null,
    val offlinePages: List<IllustPage> = emptyList(),
    val offlineNovel: NovelDetail? = null,
)

data class DownloadTaskSnapshot(
    val id: String,
    val request: DownloadWorkRequest,
    val status: DownloadTaskStatus,
    val completedIndices: Set<Int> = emptySet(),
    val progressFraction: Float = 0f,
    val bytesPerSecond: Long = 0L,
    val savedUris: List<String> = emptyList(),
    val lastSavedPath: String = "",
    val error: String = "",
    val createdAt: Long,
) {
    val completedCount: Int get() = completedIndices.size
    val totalCount: Int get() = request.items.size
}

/**
 * Process-scoped download coordinator backing all artwork/novel exports and
 * driving the Download Center screen (live progress, speed, pause/resume/cancel/retry,
 * subfolder rules, custom naming templates, concurrency limit, offline snapshots, and persisted history).
 */
class DownloadManager(
    context: Context,
    private val downloader: ImageDownloader,
    private val settings: SettingsStore,
    private val offlineStore: OfflineWorkStore = OfflineWorkStore(context),
    private val onTaskEnqueued: ((DownloadWorkRequest) -> Unit)? = null,
    private val onTaskTerminal: ((DownloadTaskSnapshot) -> Unit)? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private data class QueuedWork(val id: String, val createdAt: Long, val request: DownloadWorkRequest)

    private val appContext = context.applicationContext
    private val stateMutex = Mutex()
    private val _currentTask = MutableStateFlow<DownloadTaskSnapshot?>(null)
    val currentTask: StateFlow<DownloadTaskSnapshot?> = _currentTask.asStateFlow()
    private val _offlineRevision = MutableStateFlow(0)
    val offlineRevision: StateFlow<Int> = _offlineRevision.asStateFlow()
    private val terminalEvents = MutableSharedFlow<DownloadTaskSnapshot>(extraBufferCapacity = 32)

    private val pendingQueue = ArrayDeque<QueuedWork>()
    private var activeJob: Job? = null

    suspend fun loadOfflineIllust(workId: String): OfflineIllustRecord? = withContext(Dispatchers.IO) {
        offlineStore.loadVerifiedIllust(workId) ?: recoverOfflineIllustFromHistory(workId)
    }

    suspend fun loadOfflineNovel(workId: String): OfflineNovelRecord? = withContext(Dispatchers.IO) {
        offlineStore.loadVerifiedNovel(workId) ?: recoverOfflineNovelFromHistory(workId)
    }

    fun enqueue(request: DownloadWorkRequest): String {
        val createdAt = System.currentTimeMillis()
        val id = "${request.kind}_${request.workId}_$createdAt"
        val queued = QueuedWork(id, createdAt, request)
        scope.launch { enqueueLocked(queued) }
        return id
    }

    suspend fun enqueueAndAwait(request: DownloadWorkRequest): DownloadTaskSnapshot {
        val createdAt = System.currentTimeMillis()
        val id = "${request.kind}_${request.workId}_$createdAt"
        val queued = QueuedWork(id, createdAt, request)
        enqueueLocked(queued)
        return terminalEvents.first { it.id == id }
    }

    private suspend fun enqueueLocked(queued: QueuedWork) {
        stateMutex.withLock {
            val active = _currentTask.value
            if (active != null &&
                (active.status == DownloadTaskStatus.DOWNLOADING || active.status == DownloadTaskStatus.PAUSED)
            ) {
                pendingQueue.addLast(queued)
            } else {
                startSnapshotLocked(
                    DownloadTaskSnapshot(
                        id = queued.id,
                        request = queued.request,
                        status = DownloadTaskStatus.DOWNLOADING,
                        createdAt = queued.createdAt,
                    ),
                )
            }
        }
        onTaskEnqueued?.invoke(queued.request)
    }

    fun pause() {
        scope.launch {
            stateMutex.withLock {
                val cur = _currentTask.value ?: return@withLock
                if (cur.status != DownloadTaskStatus.DOWNLOADING) return@withLock
                activeJob?.cancel()
                activeJob = null
                _currentTask.value = cur.copy(
                    status = DownloadTaskStatus.PAUSED,
                    bytesPerSecond = 0L,
                )
            }
        }
    }

    fun resume() {
        scope.launch {
            stateMutex.withLock {
                val cur = _currentTask.value ?: return@withLock
                if (cur.status != DownloadTaskStatus.PAUSED) return@withLock
                startSnapshotLocked(cur.copy(status = DownloadTaskStatus.DOWNLOADING, error = ""))
            }
        }
    }

    fun cancel() {
        scope.launch {
            stateMutex.withLock {
                val cur = _currentTask.value ?: return@withLock
                if (cur.status != DownloadTaskStatus.DOWNLOADING && cur.status != DownloadTaskStatus.PAUSED) {
                    return@withLock
                }
                activeJob?.cancel()
                activeJob = null
                val dropped = pendingQueue.toList()
                pendingQueue.clear()
                val cancelled = cur.copy(
                    status = DownloadTaskStatus.CANCELLED,
                    bytesPerSecond = 0L,
                )
                _currentTask.value = cancelled
                recordHistory(cancelled, DownloadHistoryRecord.STATUS_CANCELLED)
                terminalEvents.tryEmit(cancelled)
                dropped.forEach { q ->
                    terminalEvents.tryEmit(
                        DownloadTaskSnapshot(
                            id = q.id,
                            request = q.request,
                            status = DownloadTaskStatus.CANCELLED,
                            createdAt = q.createdAt,
                        ),
                    )
                }
            }
        }
    }

    fun retry() {
        scope.launch {
            stateMutex.withLock {
                val cur = _currentTask.value ?: return@withLock
                if (cur.status == DownloadTaskStatus.DOWNLOADING) return@withLock
                val restartAll = cur.status == DownloadTaskStatus.COMPLETED
                val next = if (restartAll) {
                    val now = System.currentTimeMillis()
                    cur.copy(
                        id = "${cur.request.kind}_${cur.request.workId}_$now",
                        status = DownloadTaskStatus.DOWNLOADING,
                        completedIndices = emptySet(),
                        progressFraction = 0f,
                        bytesPerSecond = 0L,
                        savedUris = emptyList(),
                        lastSavedPath = "",
                        error = "",
                        createdAt = now,
                    )
                } else {
                    cur.copy(
                        status = DownloadTaskStatus.DOWNLOADING,
                        bytesPerSecond = 0L,
                        error = "",
                    )
                }
                startSnapshotLocked(next)
            }
        }
    }

    private fun startSnapshotLocked(initial: DownloadTaskSnapshot) {
        _currentTask.value = initial
        activeJob = scope.launch {
            runTask(initial)
        }
    }

    private suspend fun runTask(initial: DownloadTaskSnapshot) {
        val req = initial.request
        req.offlineIllust?.let { d ->
            offlineStore.saveIllustMetadata(d, req.offlinePages)
        }
        req.offlineNovel?.let { n ->
            offlineStore.saveNovelMetadata(n)
        }
        val cfg = settings.current
        val concurrency = cfg.downloadConcurrency
            .coerceIn(SettingsStore.MIN_DOWNLOAD_CONCURRENCY, SettingsStore.MAX_DOWNLOAD_CONCURRENCY)
        val subfolder = DownloadNameFormatter.subfolderSegments(
            autoCreateFolder = cfg.downloadAutoFolder,
            rule = cfg.downloadFolderRule,
            workId = req.workId,
            title = req.title,
            userId = req.userId,
            userName = req.userName,
            typeLabel = req.typeLabel,
            timestampMs = initial.createdAt,
        )

        val completedSet = initial.completedIndices.toMutableSet()
        val uriList = initial.savedUris.toMutableList()
        var lastPath = initial.lastSavedPath
        val itemFractions = ConcurrentHashMap<Int, Float>()
        completedSet.forEach { itemFractions[it] = 1f }

        val windowBytes = AtomicLong(0L)
        val totalItems = req.items.size.coerceAtLeast(1)
        val updateMutex = Mutex()
        var firstError = ""

        val speedJob = scope.launch {
            var lastTickAt = System.currentTimeMillis()
            var smoothedBps = 0.0
            while (true) {
                delay(250L)
                val now = System.currentTimeMillis()
                val elapsedMs = (now - lastTickAt).coerceAtLeast(1L)
                lastTickAt = now
                val bytes = windowBytes.getAndSet(0L)
                val instantBps = bytes * 1000.0 / elapsedMs
                smoothedBps = if (smoothedBps <= 0.0) {
                    instantBps
                } else {
                    smoothedBps * 0.55 + instantBps * 0.45
                }
                val avgFraction = (0 until req.items.size)
                    .sumOf { idx -> (itemFractions[req.items[idx].pageIndex] ?: 0f).toDouble() }
                    .toFloat() / totalItems
                updateMutex.withLock {
                    val cur = _currentTask.value
                    if (cur != null && cur.id == initial.id && cur.status == DownloadTaskStatus.DOWNLOADING) {
                        _currentTask.value = cur.copy(
                            completedIndices = completedSet.toSet(),
                            progressFraction = avgFraction.coerceIn(0f, 1f),
                            bytesPerSecond = smoothedBps.toLong().coerceAtLeast(0L),
                            savedUris = uriList.toList(),
                            lastSavedPath = lastPath,
                        )
                    }
                }
            }
        }

        val remaining = req.items.filterNot { it.pageIndex in completedSet }
        val semaphore = Semaphore(concurrency)
        try {
            coroutineScope {
                remaining.map { target ->
                    async {
                        semaphore.withPermit {
                            val result = when (target) {
                                is DownloadPageTarget.RemoteImage -> {
                                    val ext = DownloadNameFormatter.extensionOfUrl(target.url)
                                    val fileName = DownloadNameFormatter.formatFileName(
                                        template = cfg.downloadNameFormat,
                                        workId = req.workId,
                                        pageIndex = target.pageIndex,
                                        title = req.title,
                                        userId = req.userId,
                                        userName = req.userName,
                                        extension = ext,
                                    )
                                    downloader.downloadWithProgress(
                                        context = appContext,
                                        url = target.url,
                                        fileName = fileName,
                                        subfolderSegments = subfolder,
                                    ) { delta, totalRead, contentLength ->
                                        windowBytes.addAndGet(delta)
                                        if (contentLength > 0L) {
                                            itemFractions[target.pageIndex] =
                                                (totalRead.toFloat() / contentLength).coerceIn(0f, 0.99f)
                                        }
                                    }
                                }

                                is DownloadPageTarget.TextFile -> {
                                    val fileName = DownloadNameFormatter.formatFileName(
                                        template = cfg.downloadNameFormat,
                                        workId = req.workId,
                                        pageIndex = target.pageIndex,
                                        title = req.title,
                                        userId = req.userId,
                                        userName = req.userName,
                                        extension = target.extension,
                                    )
                                    downloader.saveTextWithResult(
                                        context = appContext,
                                        fileName = fileName,
                                        text = target.content,
                                        subfolderSegments = subfolder,
                                    )
                                }
                            }
                            updateMutex.withLock {
                                completedSet += target.pageIndex
                                itemFractions[target.pageIndex] = 1f
                                result.contentUri?.let { uri ->
                                    if (uri !in uriList) uriList += uri
                                    if (req.kind == HistoryEntry.KIND_NOVEL) {
                                        req.offlineNovel?.let { n -> offlineStore.saveNovelMetadata(n, uri) }
                                    } else {
                                        offlineStore.recordIllustPageUris(
                                            workId = req.workId,
                                            fallbackDetail = req.offlineIllust,
                                            fallbackPages = req.offlinePages,
                                            newPageUris = mapOf(target.pageIndex to uri),
                                        )
                                    }
                                    _offlineRevision.value = _offlineRevision.value + 1
                                }
                                lastPath = result.displayPath
                                val cur = _currentTask.value
                                if (cur != null && cur.id == initial.id) {
                                    val frac = completedSet.size.toFloat() / totalItems
                                    _currentTask.value = cur.copy(
                                        completedIndices = completedSet.toSet(),
                                        progressFraction = frac.coerceIn(0f, 1f),
                                        savedUris = uriList.toList(),
                                        lastSavedPath = lastPath,
                                    )
                                }
                            }
                        }
                    }
                }.map { deferred ->
                    runCatching { deferred.await() }.onFailure { err ->
                        if (err is CancellationException) throw err
                        updateMutex.withLock {
                            if (firstError.isEmpty()) {
                                firstError = sanitizeUserFacingError(err.message, "Download failed")
                            }
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            speedJob.cancel()
            // Do not overwrite PAUSED or CANCELLED state already committed by caller.
            updateMutex.withLock {
                val cur = _currentTask.value
                if (cur != null && cur.id == initial.id) {
                    _currentTask.value = cur.copy(
                        completedIndices = completedSet.toSet(),
                        savedUris = uriList.toList(),
                        lastSavedPath = lastPath,
                        bytesPerSecond = 0L,
                    )
                }
            }
            throw e
        } finally {
            speedJob.cancel()
        }

        val (finishedTask, nextFromQueue) = stateMutex.withLock {
            val allDone = completedSet.size == req.items.size
            val finalStatus = if (allDone) DownloadTaskStatus.COMPLETED else DownloadTaskStatus.FAILED
            val finished = (_currentTask.value ?: initial).copy(
                completedIndices = completedSet.toSet(),
                progressFraction = if (allDone) 1f else (completedSet.size.toFloat() / totalItems).coerceIn(0f, 1f),
                bytesPerSecond = 0L,
                savedUris = uriList.toList(),
                lastSavedPath = lastPath,
                status = finalStatus,
                error = if (allDone) "" else firstError,
            )
            _currentTask.value = finished
            recordHistory(
                finished,
                if (allDone) DownloadHistoryRecord.STATUS_COMPLETED else DownloadHistoryRecord.STATUS_FAILED,
            )
            terminalEvents.tryEmit(finished)
            activeJob = null
            finished to (if (pendingQueue.isNotEmpty()) pendingQueue.removeFirst() else null)
        }
        _offlineRevision.value = _offlineRevision.value + 1
        onTaskTerminal?.invoke(finishedTask)

        if (nextFromQueue != null) {
            stateMutex.withLock {
                startSnapshotLocked(
                    DownloadTaskSnapshot(
                        id = nextFromQueue.id,
                        request = nextFromQueue.request,
                        status = DownloadTaskStatus.DOWNLOADING,
                        createdAt = nextFromQueue.createdAt,
                    ),
                )
            }
        }
    }

    private fun recordHistory(snapshot: DownloadTaskSnapshot, status: String) {
        val req = snapshot.request
        settings.recordDownloadHistory(
            DownloadHistoryRecord(
                id = snapshot.id,
                workId = req.workId,
                kind = req.kind,
                illustType = req.illustType,
                title = req.title,
                userName = req.userName,
                userId = req.userId,
                thumbUrl = req.thumbUrl,
                xRestrict = req.xRestrict,
                aiType = req.aiType,
                completedCount = snapshot.completedCount,
                totalCount = snapshot.totalCount,
                status = status,
                savedUris = snapshot.savedUris,
                lastPath = snapshot.lastSavedPath,
                error = snapshot.error,
                createdAt = snapshot.createdAt,
            ),
        )
    }

    private fun recoverOfflineIllustFromHistory(workId: String): OfflineIllustRecord? {
        val candidates = settings.current.downloadHistory.filter {
            it.workId == workId && it.kind != HistoryEntry.KIND_NOVEL && it.savedUris.isNotEmpty()
        }
        val record = candidates.firstOrNull { it.status == DownloadHistoryRecord.STATUS_COMPLETED }
            ?: candidates.firstOrNull()
            ?: return null
        val readable = record.savedUris.filter { OfflineWorkStore.isContentUriReadable(appContext, it) }
        if (readable.isEmpty()) return null
        val indexed = indexUrisByPage(readable) { queryDisplayName(it) }
        val maxIdx = indexed.keys.maxOrNull() ?: return null
        val firstUri = indexed[0] ?: indexed.values.first()
        val pages = (0..maxIdx).map { idx ->
            val u = indexed[idx] ?: ""
            IllustPage(
                regularUrl = u,
                originalUrl = u,
                width = 0,
                height = 0,
                smallUrl = u,
            )
        }
        val detail = IllustDetail(
            id = record.workId,
            title = record.title.ifBlank { record.workId },
            userId = record.userId,
            userName = record.userName,
            thumbUrl = record.thumbUrl.ifBlank { firstUri },
            previewUrl = firstUri,
            originalUrl = firstUri,
            pageCount = maxOf(record.totalCount, pages.size),
            illustType = record.illustType,
            xRestrict = record.xRestrict,
            width = 0,
            height = 0,
            tags = emptyList(),
            bookmarkCount = 0,
            likeCount = 0,
            viewCount = 0,
            createDate = "",
            smallUrl = firstUri,
            aiType = record.aiType,
        )
        offlineStore.recordIllustPageUris(workId, detail, pages, indexed)
        return OfflineIllustRecord(
            detail = detail,
            pages = pages,
            localPageUris = indexed,
            updatedAt = record.createdAt,
        )
    }

    private fun recoverOfflineNovelFromHistory(workId: String): OfflineNovelRecord? {
        val candidates = settings.current.downloadHistory.filter {
            it.workId == workId && it.kind == HistoryEntry.KIND_NOVEL && it.savedUris.isNotEmpty()
        }
        val record = candidates.firstOrNull { it.status == DownloadHistoryRecord.STATUS_COMPLETED }
            ?: candidates.firstOrNull()
            ?: return null
        val localUri = record.savedUris.firstOrNull { OfflineWorkStore.isContentUriReadable(appContext, it) }
            ?: return null
        val text = runCatching {
            appContext.contentResolver.openInputStream(Uri.parse(localUri))
                ?.bufferedReader()?.use { it.readText() }
        }.getOrNull().orEmpty()
        val detail = NovelDetail(
            id = record.workId,
            title = record.title.ifBlank { record.workId },
            userId = record.userId,
            userName = record.userName,
            coverUrl = record.thumbUrl,
            description = "",
            content = text,
            embeddedImages = emptyMap(),
            tags = emptyList(),
            xRestrict = record.xRestrict,
            isLoginOnly = false,
            characterCount = text.length,
            readingTime = 0,
            bookmarkCount = 0,
            likeCount = 0,
            viewCount = 0,
            createDate = "",
            aiType = record.aiType,
        )
        offlineStore.saveNovelMetadata(detail, localUri)
        return OfflineNovelRecord(
            detail = detail,
            localFileUri = localUri,
            updatedAt = record.createdAt,
        )
    }

    private fun queryDisplayName(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (col >= 0) cursor.getString(col) else null
                    } else null
                }
        }.getOrNull()
    }

    companion object {
        private val PAGE_INDEX_IN_NAME = Regex("""[_-]p(\d+)(?:\.[A-Za-z0-9]+)?$""")

        internal fun parsePageIndexFromFileName(name: String?): Int? {
            if (name.isNullOrBlank()) return null
            val match = PAGE_INDEX_IN_NAME.find(name) ?: return null
            return match.groupValues.getOrNull(1)?.toIntOrNull()
        }

        internal fun indexUrisByPage(
            uris: List<String>,
            resolveDisplayName: (String) -> String?,
        ): Map<Int, String> {
            val indexed = linkedMapOf<Int, String>()
            val unindexed = mutableListOf<String>()
            uris.forEach { uri ->
                val pageIdx = parsePageIndexFromFileName(resolveDisplayName(uri))
                if (pageIdx != null && pageIdx >= 0 && pageIdx !in indexed) {
                    indexed[pageIdx] = uri
                } else {
                    unindexed += uri
                }
            }
            var nextSlot = 0
            unindexed.forEach { uri ->
                while (nextSlot in indexed) nextSlot++
                indexed[nextSlot] = uri
                nextSlot++
            }
            return indexed
        }

        fun formatSpeed(bytesPerSecond: Long): String {
            if (bytesPerSecond <= 0L) return "0 B/s"
            val kb = bytesPerSecond / 1024.0
            if (kb < 1024.0) {
                return if (kb < 1.0) "${bytesPerSecond} B/s" else String.format(Locale.US, "%.0f KB/s", kb)
            }
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.1f MB/s", mb)
        }
    }
}
