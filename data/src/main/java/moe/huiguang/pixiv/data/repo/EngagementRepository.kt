package moe.huiguang.pixiv.data.repo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.net.PixivException
import moe.huiguang.pixiv.data.store.FavoriteEntry
import moe.huiguang.pixiv.data.store.FavoriteStore
import java.util.concurrent.ConcurrentHashMap

enum class EngagementKind { FOLLOW, ILLUST, NOVEL }

sealed interface EngagementEvent {
    val kind: EngagementKind
    val id: String

    data class Succeeded(
        override val kind: EngagementKind,
        override val id: String,
        val active: Boolean,
        val userId: String = "",
        val fromAutoDownload: Boolean = false,
    ) : EngagementEvent

    data class Failed(
        override val kind: EngagementKind,
        override val id: String,
        val reason: String? = null,
    ) : EngagementEvent
}

/**
 * Single write gateway for author follows and work bookmarks.
 *
 * Uses optimistic UI updates backed by a serial rate-limited queue:
 *  - Rapid taps on the same target coalesce to the latest desired state.
 *  - Writes are spaced by [minGapMs] and back off on HTTP 429.
 *  - Failures roll back the optimistic state and emit an [EngagementEvent.Failed].
 */
class EngagementRepository(
    private val api: PixivApi,
    private val favorites: FavoriteStore,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val minGapMs: Long = DEFAULT_MIN_GAP_MS,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val defaultPrivateFollowProvider: () -> Boolean = { false },
    private val defaultPrivateBookmarkProvider: () -> Boolean = { false },
) {

    private data class WriteTask(
        val key: String,
        val kind: EngagementKind,
        val id: String,
        val previousState: Boolean,
        val targetState: Boolean,
        val entry: FavoriteEntry? = null,
        val epoch: Long = 0L,
        val fromAutoDownload: Boolean = false,
    )

    private val _followedAuthors = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val followedAuthors: StateFlow<Map<String, Boolean>> = _followedAuthors.asStateFlow()

    private val _bookmarkedIllusts = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val bookmarkedIllusts: StateFlow<Map<String, Boolean>> = _bookmarkedIllusts.asStateFlow()

    private val _bookmarkedNovels = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val bookmarkedNovels: StateFlow<Map<String, Boolean>> = _bookmarkedNovels.asStateFlow()

    private val _bookmarkAddRevision = MutableStateFlow(0L)
    val bookmarkAddRevision: StateFlow<Long> = _bookmarkAddRevision.asStateFlow()

    private val _events = MutableSharedFlow<EngagementEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<EngagementEvent> = _events.asSharedFlow()

    private val bookmarkIds = ConcurrentHashMap<String, String>()
    private val queueMutex = Mutex()
    private val pendingQueue = ArrayDeque<WriteTask>()
    private val activeKeys = ConcurrentHashMap.newKeySet<String>()
    private val signal = Channel<Unit>(Channel.CONFLATED)

    @Volatile
    private var lastRequestAtMs = 0L

    @Volatile
    private var cooldownUntilMs = 0L

    @Volatile
    private var sessionEpoch = 0L

    init {
        scope.launch { processLoop() }
    }

    fun isFollowed(userId: String): Boolean =
        _followedAuthors.value[userId] ?: false

    fun isBookmarked(id: String, novel: Boolean): Boolean =
        if (novel) _bookmarkedNovels.value[id] == true else _bookmarkedIllusts.value[id] == true

    fun bookmarkIdOf(id: String, novel: Boolean): String? =
        bookmarkIds[bookmarkKey(id, novel)]

    fun syncFollow(userId: String, followed: Boolean) {
        if (userId.isEmpty()) return
        val key = "follow:$userId"
        if (key in activeKeys) return
        _followedAuthors.update { it + (userId to followed) }
        favorites.setFollowed(userId, followed)
    }

    fun syncBookmark(id: String, novel: Boolean, bookmarkId: String?, entry: FavoriteEntry? = null) {
        if (id.isEmpty()) return
        val key = bookmarkKey(id, novel)
        if (key in activeKeys) return
        val active = !bookmarkId.isNullOrEmpty()
        if (active && bookmarkId != null) {
            bookmarkIds[key] = bookmarkId
        } else {
            bookmarkIds.remove(key)
        }
        updateBookmarkState(id, novel, active)
        if (entry != null) {
            favorites.setBookmarked(entry, active)
        }
    }

    fun toggleFollow(userId: String) {
        if (userId.isEmpty()) return
        val current = isFollowed(userId)
        val target = !current
        setFollowState(userId, previous = current, target = target)
    }

    /** Idempotently follows [userId] without toggling off an existing follow. */
    fun ensureFollowed(userId: String) {
        if (userId.isEmpty() || isFollowed(userId)) return
        setFollowState(userId, previous = false, target = true)
    }

    private fun setFollowState(userId: String, previous: Boolean, target: Boolean) {
        val key = "follow:$userId"
        _followedAuthors.update { it + (userId to target) }
        favorites.setFollowed(userId, target)
        enqueue(
            WriteTask(
                key = key,
                kind = EngagementKind.FOLLOW,
                id = userId,
                previousState = previous,
                targetState = target,
                epoch = sessionEpoch,
            ),
        )
    }

    fun toggleBookmark(entry: FavoriteEntry, fallbackBookmarked: Boolean = false) {
        val novel = entry.kind == "novel"
        val current = if (novel) {
            _bookmarkedNovels.value[entry.id]
        } else {
            _bookmarkedIllusts.value[entry.id]
        } ?: fallbackBookmarked
        val target = !current
        setBookmarkState(entry, previous = current, target = target, fromAutoDownload = false)
    }

    /** Idempotently bookmarks [entry] during automated download-to-bookmark flows. */
    fun ensureBookmarked(entry: FavoriteEntry, fromAutoDownload: Boolean = false) {
        val novel = entry.kind == "novel"
        if (entry.id.isEmpty() || isBookmarked(entry.id, novel)) return
        setBookmarkState(entry, previous = false, target = true, fromAutoDownload = fromAutoDownload)
    }

    private fun setBookmarkState(
        entry: FavoriteEntry,
        previous: Boolean,
        target: Boolean,
        fromAutoDownload: Boolean,
    ) {
        val novel = entry.kind == "novel"
        val key = bookmarkKey(entry.id, novel)
        updateBookmarkState(entry.id, novel, target)
        favorites.setBookmarked(entry, target)
        enqueue(
            WriteTask(
                key = key,
                kind = if (novel) EngagementKind.NOVEL else EngagementKind.ILLUST,
                id = entry.id,
                previousState = previous,
                targetState = target,
                entry = entry,
                epoch = sessionEpoch,
                fromAutoDownload = fromAutoDownload,
            ),
        )
    }

    fun clear() {
        sessionEpoch++
        _followedAuthors.value = emptyMap()
        _bookmarkedIllusts.value = emptyMap()
        _bookmarkedNovels.value = emptyMap()
        _bookmarkAddRevision.value = 0L
        bookmarkIds.clear()
        activeKeys.clear()
        api.clearCsrfCache()
        scope.launch {
            queueMutex.withLock {
                pendingQueue.clear()
            }
        }
    }

    private fun enqueue(task: WriteTask) {
        activeKeys.add(task.key)
        scope.launch {
            queueMutex.withLock {
                pendingQueue.removeAll { it.key == task.key }
                pendingQueue.addLast(task)
            }
            signal.trySend(Unit)
        }
    }

    private suspend fun processLoop() {
        for (ignored in signal) {
            while (true) {
                val task = queueMutex.withLock {
                    if (pendingQueue.isEmpty()) null else pendingQueue.removeFirst()
                } ?: break

                val now = System.currentTimeMillis()
                val cooldownWait = cooldownUntilMs - now
                if (cooldownWait > 0) delay(cooldownWait)

                val gapWait = (lastRequestAtMs + minGapMs) - System.currentTimeMillis()
                if (gapWait > 0) delay(gapWait)

                lastRequestAtMs = System.currentTimeMillis()
                executeTask(task)
            }
        }
    }

    private suspend fun executeTask(task: WriteTask) {
        if (task.epoch != sessionEpoch) {
            activeKeys.remove(task.key)
            return
        }
        var succeeded = false
        var errorReason: String? = null
        try {
            when (task.kind) {
                EngagementKind.FOLLOW -> {
                    succeeded = if (task.targetState) {
                        api.followUser(task.id, privateOnly = defaultPrivateFollowProvider())
                    } else {
                        api.unfollowUser(task.id)
                    }
                }

                EngagementKind.ILLUST, EngagementKind.NOVEL -> {
                    val novel = task.kind == EngagementKind.NOVEL
                    val bKey = bookmarkKey(task.id, novel)
                    if (task.targetState) {
                        val newId = api.addBookmark(
                            id = task.id,
                            novel = novel,
                            privateOnly = defaultPrivateBookmarkProvider(),
                        )
                        if (newId != null) {
                            if (task.epoch == sessionEpoch) {
                                bookmarkIds[bKey] = newId
                            }
                            succeeded = true
                        }
                    } else {
                        val ok = api.removeBookmark(task.id, bookmarkIds[bKey], novel = novel)
                        if (ok) {
                            bookmarkIds.remove(bKey)
                            succeeded = true
                        }
                    }
                }
            }
        } catch (e: PixivException) {
            if (e.code == 429) {
                cooldownUntilMs = System.currentTimeMillis() + cooldownMs
            }
            errorReason = e.message
        } catch (e: Exception) {
            errorReason = e.message
        }

        if (task.epoch != sessionEpoch) {
            activeKeys.remove(task.key)
            return
        }
        val superseded = queueMutex.withLock {
            pendingQueue.any { it.key == task.key }
        }
        if (!superseded) {
            activeKeys.remove(task.key)
            if (succeeded) {
                if ((task.kind == EngagementKind.ILLUST || task.kind == EngagementKind.NOVEL) && task.targetState) {
                    _bookmarkAddRevision.update { it + 1L }
                }
                _events.tryEmit(
                    EngagementEvent.Succeeded(
                        kind = task.kind,
                        id = task.id,
                        active = task.targetState,
                        userId = task.entry?.userId.orEmpty(),
                        fromAutoDownload = task.fromAutoDownload,
                    ),
                )
            } else {
                rollback(task)
                _events.tryEmit(EngagementEvent.Failed(task.kind, task.id, errorReason))
            }
        }
    }

    private fun rollback(task: WriteTask) {
        when (task.kind) {
            EngagementKind.FOLLOW -> {
                _followedAuthors.update { it + (task.id to task.previousState) }
                favorites.setFollowed(task.id, task.previousState)
            }

            EngagementKind.ILLUST, EngagementKind.NOVEL -> {
                val novel = task.kind == EngagementKind.NOVEL
                updateBookmarkState(task.id, novel, task.previousState)
                task.entry?.let { favorites.setBookmarked(it, task.previousState) }
            }
        }
    }

    private fun updateBookmarkState(id: String, novel: Boolean, active: Boolean) {
        if (novel) {
            _bookmarkedNovels.update { it + (id to active) }
        } else {
            _bookmarkedIllusts.update { it + (id to active) }
        }
    }

    private fun bookmarkKey(id: String, novel: Boolean): String =
        if (novel) "novel:$id" else "illust:$id"

    companion object {
        const val DEFAULT_MIN_GAP_MS = 1800L
        const val DEFAULT_COOLDOWN_MS = 15_000L
    }
}
