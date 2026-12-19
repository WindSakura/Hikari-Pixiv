package moe.huiguang.pixiv.data.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.huiguang.pixiv.data.media.DownloadFolderRule
import moe.huiguang.pixiv.data.media.DownloadHistoryRecord
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.model.RecommendFilterConfig
import moe.huiguang.pixiv.data.model.RecommendQualityLevel
import moe.huiguang.pixiv.data.model.SearchAiFilter
import moe.huiguang.pixiv.data.model.SearchDateRange
import moe.huiguang.pixiv.data.model.SearchHistoryEntry
import moe.huiguang.pixiv.data.model.SearchMode
import moe.huiguang.pixiv.data.model.SearchRatingFilter
import moe.huiguang.pixiv.data.model.SearchSortOrder
import moe.huiguang.pixiv.data.net.OAuthTokenResponse
import moe.huiguang.pixiv.data.net.Session
import moe.huiguang.pixiv.data.net.SessionHolder
import moe.huiguang.pixiv.data.net.StoredAccount
import moe.huiguang.pixiv.data.net.TranslationConfig
import moe.huiguang.pixiv.data.net.TranslationProvider
import moe.huiguang.pixiv.data.net.TranslationScope
import moe.huiguang.pixiv.data.net.TranslationTargetLanguage
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** Display languages the app ships with; `SYSTEM` follows the device locale. */
enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    SIMPLIFIED_CHINESE("zh-CN"),
    TRADITIONAL_CHINESE_HK("zh-HK"),
    ENGLISH("en"),
    JAPANESE("ja"),
    ;

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            if (tag.isNullOrEmpty()) SYSTEM
            else entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: SYSTEM
    }
}

/** Light / dark override; `SYSTEM` keeps following the OS. */
enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        fun fromKey(value: String?): ThemeMode =
            entries.firstOrNull { it.key == value } ?: SYSTEM
    }
}

/** Reader canvas palette; `SYSTEM` tracks the app light/dark theme. */
enum class PaperTheme(val key: String) {
    SYSTEM("system"),
    IVORY("ivory"),
    SAGE("sage"),
    DARK("dark"),
    ;

    companion object {
        fun fromKey(value: String?): PaperTheme =
            entries.firstOrNull { it.key == value } ?: SYSTEM
    }
}

/** Pure local script conversion mode for novel reader text. */
enum class ChineseScriptMode(val key: String) {
    ORIGINAL("original"),
    SIMPLIFIED("simplified"),
    TRADITIONAL("traditional"),
    ;

    companion object {
        fun fromKey(value: String?): ChineseScriptMode =
            entries.firstOrNull { it.key == value } ?: ORIGINAL
    }
}

/** Typography font family choice for the novel reader. */
enum class ReaderFontFamily(val key: String) {
    SYSTEM("system"),
    SERIF("serif"),
    SANS_SERIF("sans_serif"),
    ;

    companion object {
        fun fromKey(value: String?): ReaderFontFamily =
            entries.firstOrNull { it.key == value } ?: SYSTEM
    }
}

/** Per-category filtering policy configured under Settings -> Content -> Content Filter. */
enum class ContentFilterPolicy(val key: String) {
    FILTER("filter"),
    SHOW("show"),
    BLUR("blur"),
    ;

    companion object {
        fun fromKey(value: String?): ContentFilterPolicy? =
            entries.firstOrNull { it.key == value }
    }
}

/** Content warning badge types ordered by visual display priority: BLOCKED > R18G > R18 > AI. */
enum class ContentBadgeKind {
    R18G,
    R18,
    AI,
    BLOCKED,
}

/** Combined filtering & masking rules evaluated by feeds, cards, and detail screens. */
data class ContentFilter(
    val r18: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val r18g: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val ai: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val blockedTags: Set<String> = emptySet(),
) {
    private val normalizedBlockedTags: Set<String> =
        if (blockedTags.isEmpty()) emptySet()
        else blockedTags.mapTo(HashSet(blockedTags.size)) { it.trim().lowercase() }

    fun hasBlockedTag(tags: List<String>): Boolean =
        normalizedBlockedTags.isNotEmpty() && tags.any { it.trim().lowercase() in normalizedBlockedTags }

    fun shouldHide(xRestrict: Int, aiType: Int, tags: List<String> = emptyList()): Boolean =
        (xRestrict == 2 && r18g == ContentFilterPolicy.FILTER) ||
            (xRestrict == 1 && r18 == ContentFilterPolicy.FILTER) ||
            (aiType == 2 && ai == ContentFilterPolicy.FILTER) ||
            hasBlockedTag(tags)

    fun withoutBlockedTag(tag: String): ContentFilter {
        val target = tag.trim()
        if (target.isEmpty() || blockedTags.isEmpty()) return this
        val remaining = blockedTags.filterNot { it.trim().equals(target, ignoreCase = true) }.toSet()
        return if (remaining.size == blockedTags.size) this else copy(blockedTags = remaining)
    }

    fun shouldBlur(
        xRestrict: Int,
        aiType: Int,
        tags: List<String> = emptyList(),
        maskBlockedTags: Boolean = false,
    ): Boolean =
        (xRestrict == 2 && r18g == ContentFilterPolicy.BLUR) ||
            (xRestrict == 1 && r18 == ContentFilterPolicy.BLUR) ||
            (aiType == 2 && ai == ContentFilterPolicy.BLUR) ||
            (maskBlockedTags && hasBlockedTag(tags))

    /** Active warning badges sorted by priority: Blocked tag (when masked), R-18G, R-18, AI. */
    fun activeBadges(
        xRestrict: Int,
        aiType: Int,
        tags: List<String> = emptyList(),
        maskBlockedTags: Boolean = false,
    ): List<ContentBadgeKind> = buildList {
        if (maskBlockedTags && hasBlockedTag(tags)) add(ContentBadgeKind.BLOCKED)
        if (xRestrict == 2 && r18g != ContentFilterPolicy.FILTER) add(ContentBadgeKind.R18G)
        if (xRestrict == 1 && r18 != ContentFilterPolicy.FILTER) add(ContentBadgeKind.R18)
        if (aiType == 2 && ai != ContentFilterPolicy.FILTER) add(ContentBadgeKind.AI)
    }

    val allowR18Search: Boolean
        get() = r18 != ContentFilterPolicy.FILTER || r18g != ContentFilterPolicy.FILTER
}

/** Image quality tier aligned with Pixiv presets: square_medium (LOW), medium (MEDIUM), large (HIGH), original (ORIGINAL). */
enum class ImageQuality(val key: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    ORIGINAL("original"),
    ;

    companion object {
        fun fromKey(value: String?, default: ImageQuality): ImageQuality =
            entries.firstOrNull { it.key == value } ?: default

        /** Waterfall and list cards forbid ORIGINAL to avoid decoding huge raw assets while scrolling. */
        fun coerceCardQuality(quality: ImageQuality): ImageQuality =
            if (quality == ORIGINAL) HIGH else quality
    }
}

/** Reader typography, persisted so the next novel opens with the same look. */
data class ReaderStyle(
    val fontSize: Int = 17,
    /** 300 / 400 / 500 / 700. */
    val weight: Int = 400,
    val indent: Boolean = true,
    val paperTheme: PaperTheme = PaperTheme.SYSTEM,
    val lineSpacing: Float = 1.9f,
    val paged: Boolean = false,
    val scriptMode: ChineseScriptMode = ChineseScriptMode.ORIGINAL,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SYSTEM,
    val paragraphSpacing: Int = 14,
    val horizontalMargin: Int = 24,
    val verticalMargin: Int = 16,
    val volumeKeyPaging: Boolean = false,
    val showRuby: Boolean = true,
)

/** Everything the UI needs to observe in one snapshot. */
data class SettingsState(
    val session: Session? = null,
    val sessionUserName: String = "",
    val accounts: List<StoredAccount> = emptyList(),
    val r18Filter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val r18gFilter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val aiFilter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val recommendQuality: RecommendQualityLevel = RecommendQualityLevel.STANDARD,
    val hideBookmarkedInRecommend: Boolean = false,
    val waterfallQuality: ImageQuality = ImageQuality.LOW,
    val listQuality: ImageQuality = ImageQuality.MEDIUM,
    val detailQuality: ImageQuality = ImageQuality.MEDIUM,
    val bottomBarScrollToTop: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val contourGlow: Boolean = true,
    val sharedViewEnabled: Boolean = true,
    val leftHanded: Boolean = false,
    val welcomeAccepted: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val searchHistory: List<SearchHistoryEntry> = emptyList(),
    val favoriteTags: List<String> = emptyList(),
    val blockedTags: List<String> = emptyList(),
    val downloadTreeUri: String = "",
    val downloadNameFormat: String = "",
    val downloadAutoFolder: Boolean = true,
    val downloadFolderRule: DownloadFolderRule = DownloadFolderRule.BY_ARTIST_WORK,
    val downloadConcurrency: Int = 3,
    val downloadHistory: List<DownloadHistoryRecord> = emptyList(),
    val processTextEnabled: Boolean = true,
    val externalAppLinksEnabled: Boolean = true,
    val workShareFormat: String = "",
    val authorShareFormat: String = "",
    val skippedUpdateTag: String = "",
    val viewerVertical: Boolean = true,
    val developerModeEnabled: Boolean = false,
    val showFollowingAuthorWorks: Boolean = true,
    val notifFollowedYou: Boolean = true,
    val notifMyPixivApproved: Boolean = true,
    val notifFollowingWorks: Boolean = true,
    val notifSeriesUpdates: Boolean = true,
    val notifPixivision: Boolean = true,
    val notifDownload: Boolean = true,
    val notifAppUpdate: Boolean = true,
    val notifPollIntervalMinutes: Int = SettingsStore.DEFAULT_NOTIF_POLL_INTERVAL_MINUTES,
    val notifWifiOnly: Boolean = false,
    val notifQuietHours: Boolean = false,
    val autoFollowOnBookmark: Boolean = false,
    val autoDownloadOnBookmark: Boolean = false,
    val autoBookmarkOnDownload: Boolean = false,
    val defaultPrivateFollow: Boolean = false,
    val defaultPrivateBookmark: Boolean = false,
    val bookmarksWaterfall: Boolean = false,
    val bookmarksCategoryMask: Int = 7,
    val homeRecommendedFilter: Int = 7,
    val homeRankingTab: Int = 0,
    val homeFollowingFilter: Int = 7,
    val homeBookmarksFilter: Int = 7,
    val homeBookmarkPrivate: Boolean = false,
    val searchSortOrder: SearchSortOrder = SearchSortOrder.NEWEST,
    val searchRatingFilter: SearchRatingFilter = SearchRatingFilter.ALL,
    val searchDateRange: SearchDateRange = SearchDateRange.ALL,
    val searchAiFilter: SearchAiFilter = SearchAiFilter.ALL,
    val searchMinBookmarks: Int = 0,
    val searchHistoryFilter: Int = 0,
    val historyFilter: Int = 0,
    val downloadHistoryFilter: Int = 0,
    val translationProvider: TranslationProvider = TranslationProvider.OFF,
    val translationTargetLanguage: TranslationTargetLanguage = TranslationTargetLanguage.FOLLOW_APP,
    val translationLlmBaseUrl: String = "",
    val translationLlmApiKey: String = "",
    val translationLlmModel: String = "",
    val translationLlmPrompt: String = "",
    val translationNovelEngine: TranslationProvider = TranslationProvider.CUSTOM_LLM,
    val translationTitleEngine: TranslationProvider = TranslationProvider.GOOGLE,
    val translationCaptionEngine: TranslationProvider = TranslationProvider.GOOGLE,
    val translationCommentEngine: TranslationProvider = TranslationProvider.GOOGLE,
    val translateNovelTitle: Boolean = false,
    val autoTranslate: Boolean = false,
    val immersiveViewing: Boolean = false,
    val reader: ReaderStyle = ReaderStyle(),
) {
    val translationConfig: TranslationConfig
        get() = TranslationConfig(
            provider = translationProvider,
            targetLanguage = translationTargetLanguage,
            llmBaseUrl = translationLlmBaseUrl,
            llmApiKey = translationLlmApiKey,
            llmModel = translationLlmModel,
            llmSystemPrompt = translationLlmPrompt,
            autoTranslate = autoTranslate,
            novelEngine = translationNovelEngine,
            titleEngine = translationTitleEngine,
            captionEngine = translationCaptionEngine,
            commentEngine = translationCommentEngine,
            translateNovelTitle = translateNovelTitle,
        )
    val activeAccount: StoredAccount?
        get() = session?.userId?.let { uid -> accounts.firstOrNull { it.userId == uid } }
    val revealR18: Boolean get() = r18Filter == ContentFilterPolicy.SHOW
    val contentFilter: ContentFilter
        get() = ContentFilter(
            r18 = r18Filter,
            r18g = r18gFilter,
            ai = aiFilter,
            blockedTags = blockedTags.toSet(),
        )
    val recommendFilter: RecommendFilterConfig
        get() = RecommendFilterConfig(level = recommendQuality, hideBookmarked = hideBookmarkedInRecommend)
    val anyPixivNotificationEnabled: Boolean
        get() = notifFollowedYou || notifMyPixivApproved || notifFollowingWorks || notifSeriesUpdates || notifPixivision
    val requiresSignedInNotificationPoll: Boolean
        get() = notifFollowedYou || notifMyPixivApproved || notifFollowingWorks || notifSeriesUpdates
}

/**
 * Persisted session, browsing preferences and lookup history.
 *
 * Stores OAuth2 tokens (and legacy session cookies if present) — never the
 * account password, which is only entered in the user's system browser.
 */
class SettingsStore(private val store: KeyValueStore) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    val current: SettingsState get() = _state.value

    @Volatile
    var onSessionInvalidated: (() -> Unit)? = null

    init {
        publishSession(_state.value.session)
        SessionHolder.onTokensRefreshed = null
        SessionHolder.onOAuthTokenResponse = { tokens ->
            saveOAuthAccount(tokens)
        }
        SessionHolder.onOAuthInvalidated = {
            invalidateActiveSession()
        }
    }

    // --------------------------------------------------------------- session

    fun saveSession(cookie: String, userId: String) {
        val existing = _state.value.accounts.firstOrNull { it.userId == userId }
        val updatedAccount = (existing ?: StoredAccount(userId = userId)).copy(
            cookie = cookie,
            accessToken = "",
            refreshToken = "",
            expiresAtMillis = 0L,
        )
        val nextAccounts = upsertAccount(_state.value.accounts, updatedAccount)
        persistAccounts(nextAccounts)
        persistActiveSessionKeys(updatedAccount)
        val next = updatedAccount.toSession()
        publishSession(next)
        _state.value = _state.value.copy(
            session = next,
            sessionUserName = updatedAccount.name,
            accounts = nextAccounts,
        )
    }

    fun saveOAuthSession(
        accessToken: String,
        refreshToken: String,
        expiresAtMillis: Long,
        userId: String,
    ) {
        saveOAuthAccount(
            OAuthTokenResponse(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresInSeconds = ((expiresAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L),
                expiresAtMillis = expiresAtMillis,
                userId = userId,
            ),
        )
    }

    /**
     * Upserts an OAuth2 account into [SettingsState.accounts] and activates it,
     * preserving any previously known profile metadata omitted by a partial refresh.
     */
    fun saveOAuthAccount(tokens: OAuthTokenResponse) {
        val existing = _state.value.accounts.firstOrNull { it.userId == tokens.userId }
        val resolvedName = tokens.userName.trim().ifEmpty { existing?.name.orEmpty() }
        val resolvedAccount = tokens.userAccount.trim().ifEmpty { existing?.account.orEmpty() }
        val resolvedMail = tokens.mailAddress.trim().ifEmpty { existing?.mailAddress.orEmpty() }
        val resolvedAvatar = tokens.avatarUrl.trim().ifEmpty { existing?.avatarUrl.orEmpty() }
        val metadataSynced = tokens.hasUserMetadata || existing?.metadataSynced == true
        val updatedAccount = StoredAccount(
            userId = tokens.userId,
            cookie = "",
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            expiresAtMillis = tokens.expiresAtMillis,
            name = resolvedName,
            account = resolvedAccount,
            mailAddress = resolvedMail,
            avatarUrl = resolvedAvatar,
            isPremium = if (tokens.hasUserMetadata) tokens.isPremium else (existing?.isPremium ?: false),
            xRestrict = if (tokens.hasUserMetadata) tokens.xRestrict else (existing?.xRestrict ?: 0),
            isMailAuthorized = if (tokens.hasUserMetadata) tokens.isMailAuthorized else (existing?.isMailAuthorized ?: false),
            metadataSynced = metadataSynced,
        )
        store.remove(KEY_PENDING_PKCE_VERIFIER)
        val nextAccounts = upsertAccount(_state.value.accounts, updatedAccount)
        persistAccounts(nextAccounts)
        persistActiveSessionKeys(updatedAccount)
        val next = updatedAccount.toSession()
        publishSession(next)
        _state.value = _state.value.copy(
            session = next,
            sessionUserName = updatedAccount.name,
            accounts = nextAccounts,
        )
    }

    fun savePendingPkceVerifier(verifier: String) {
        store.putString(KEY_PENDING_PKCE_VERIFIER, verifier)
    }

    fun peekPendingPkceVerifier(): String? =
        store.getString(KEY_PENDING_PKCE_VERIFIER)?.takeIf { it.isNotBlank() }

    fun clearPendingPkceVerifier() {
        store.remove(KEY_PENDING_PKCE_VERIFIER)
    }

    fun setSessionUserName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val activeUid = _state.value.session?.userId
        if (activeUid != null) {
            updateAccountProfile(userId = activeUid, name = trimmed)
        } else if (trimmed != _state.value.sessionUserName) {
            store.putString(KEY_USER_NAME, trimmed)
            _state.value = _state.value.copy(sessionUserName = trimmed)
        }
    }

    /** Updates cached display metadata (nickname, avatar, handle) for a stored account. */
    fun updateAccountProfile(
        userId: String,
        name: String = "",
        avatarUrl: String = "",
        account: String = "",
    ) {
        val cleanName = name.trim()
        val cleanAvatar = avatarUrl.trim()
        val cleanAccount = account.trim()
        if (cleanName.isEmpty() && cleanAvatar.isEmpty() && cleanAccount.isEmpty()) return

        val currentAccounts = _state.value.accounts
        val index = currentAccounts.indexOfFirst { it.userId == userId }
        if (index < 0) {
            if (userId == _state.value.session?.userId && cleanName.isNotEmpty() && cleanName != _state.value.sessionUserName) {
                store.putString(KEY_USER_NAME, cleanName)
                _state.value = _state.value.copy(sessionUserName = cleanName)
            }
            return
        }
        val existing = currentAccounts[index]
        val updated = existing.copy(
            name = cleanName.ifEmpty { existing.name },
            avatarUrl = cleanAvatar.ifEmpty { existing.avatarUrl },
            account = cleanAccount.ifEmpty { existing.account },
        )
        if (updated == existing && (userId != _state.value.session?.userId || updated.name == _state.value.sessionUserName)) {
            return
        }
        val nextAccounts = currentAccounts.toMutableList().apply { set(index, updated) }
        persistAccounts(nextAccounts)
        val isActive = userId == _state.value.session?.userId
        if (isActive && updated.name.isNotEmpty()) {
            store.putString(KEY_USER_NAME, updated.name)
        }
        _state.value = _state.value.copy(
            accounts = nextAccounts,
            sessionUserName = if (isActive) updated.name else _state.value.sessionUserName,
        )
    }

    /**
     * Switches the active session to a previously saved account in [SettingsState.accounts].
     * Returns `true` when the active account actually changed.
     */
    fun switchAccount(userId: String): Boolean {
        val target = _state.value.accounts.firstOrNull { it.userId == userId } ?: return false
        if (_state.value.session?.userId == userId) return false
        persistActiveSessionKeys(target)
        clearNotificationBaselines()
        val nextSession = target.toSession()
        publishSession(nextSession)
        _state.value = _state.value.copy(
            session = nextSession,
            sessionUserName = target.name,
        )
        return true
    }

    /**
     * Removes [userId] from [SettingsState.accounts].
     *
     * When removing the currently active account, activates the first remaining
     * saved account if any exist, otherwise clears the session back to guest mode.
     * Returns `true` if the account existed and was removed.
     */
    fun removeAccount(userId: String): Boolean {
        val currentAccounts = _state.value.accounts
        if (currentAccounts.none { it.userId == userId }) return false
        val nextAccounts = currentAccounts.filterNot { it.userId == userId }
        persistAccounts(nextAccounts)
        val removingActive = _state.value.session?.userId == userId
        if (!removingActive) {
            _state.value = _state.value.copy(accounts = nextAccounts)
            return true
        }
        val fallback = nextAccounts.firstOrNull()
        clearNotificationBaselines()
        if (fallback != null) {
            persistActiveSessionKeys(fallback)
            val nextSession = fallback.toSession()
            publishSession(nextSession)
            _state.value = _state.value.copy(
                session = nextSession,
                sessionUserName = fallback.name,
                accounts = nextAccounts,
            )
        } else {
            clearActiveSessionKeys()
            publishSession(null)
            _state.value = _state.value.copy(
                session = null,
                sessionUserName = "",
                accounts = emptyList(),
            )
        }
        return true
    }

    /**
     * Called when the active OAuth2 refresh token is rejected with `invalid_grant`.
     * Drops only the expired active account and falls back to guest mode without
     * silently switching to another saved account, then triggers [onSessionInvalidated].
     */
    fun invalidateActiveSession() {
        val activeUid = _state.value.session?.userId
        val nextAccounts = if (activeUid != null) {
            _state.value.accounts.filterNot { it.userId == activeUid }
        } else {
            _state.value.accounts
        }
        persistAccounts(nextAccounts)
        clearActiveSessionKeys()
        clearNotificationBaselines()
        publishSession(null)
        _state.value = _state.value.copy(
            session = null,
            sessionUserName = "",
            accounts = nextAccounts,
        )
        onSessionInvalidated?.invoke()
    }

    /** Clears all stored accounts and active session credentials. */
    fun logout() {
        store.remove(KEY_ACCOUNTS)
        clearActiveSessionKeys()
        clearNotificationBaselines()
        publishSession(null)
        _state.value = _state.value.copy(session = null, sessionUserName = "", accounts = emptyList())
    }

    private fun upsertAccount(list: List<StoredAccount>, account: StoredAccount): List<StoredAccount> {
        val existingIdx = list.indexOfFirst { it.userId == account.userId }
        return if (existingIdx >= 0) {
            list.toMutableList().apply { set(existingIdx, account) }
        } else {
            list + account
        }
    }

    private fun persistActiveSessionKeys(account: StoredAccount) {
        store.putString(KEY_USER_ID, account.userId)
        if (account.name.isNotEmpty()) {
            store.putString(KEY_USER_NAME, account.name)
        } else {
            store.remove(KEY_USER_NAME)
        }
        if (account.isOAuth) {
            store.remove(KEY_COOKIE)
            store.putString(KEY_OAUTH_ACCESS_TOKEN, account.accessToken)
            store.putString(KEY_OAUTH_REFRESH_TOKEN, account.refreshToken)
            store.putString(KEY_OAUTH_EXPIRES_AT, account.expiresAtMillis.toString())
        } else {
            store.remove(KEY_OAUTH_ACCESS_TOKEN)
            store.remove(KEY_OAUTH_REFRESH_TOKEN)
            store.remove(KEY_OAUTH_EXPIRES_AT)
            if (account.cookie.isNotEmpty()) {
                store.putString(KEY_COOKIE, account.cookie)
            } else {
                store.remove(KEY_COOKIE)
            }
        }
    }

    private fun clearActiveSessionKeys() {
        store.remove(KEY_COOKIE)
        store.remove(KEY_OAUTH_ACCESS_TOKEN)
        store.remove(KEY_OAUTH_REFRESH_TOKEN)
        store.remove(KEY_OAUTH_EXPIRES_AT)
        store.remove(KEY_PENDING_PKCE_VERIFIER)
        store.remove(KEY_USER_ID)
        store.remove(KEY_USER_NAME)
    }

    private fun persistAccounts(accounts: List<StoredAccount>) {
        if (accounts.isEmpty()) {
            store.remove(KEY_ACCOUNTS)
        } else {
            store.putString(KEY_ACCOUNTS, encodeAccounts(accounts))
        }
    }

    private fun publishSession(session: Session?) {
        SessionHolder.cookie = session?.cookie?.takeIf { it.isNotBlank() }
        SessionHolder.accessToken = session?.accessToken?.takeIf { it.isNotBlank() }
        SessionHolder.refreshToken = session?.refreshToken?.takeIf { it.isNotBlank() }
        SessionHolder.expiresAtMillis = session?.expiresAtMillis ?: 0L
        SessionHolder.userId = session?.userId?.takeIf { it.isNotBlank() }
    }

    // ------------------------------------------------------------ preference

    fun setRevealR18(value: Boolean) {
        setR18Filter(if (value) ContentFilterPolicy.SHOW else ContentFilterPolicy.BLUR)
    }

    fun setR18Filter(policy: ContentFilterPolicy) {
        store.putString(KEY_R18_POLICY, policy.key)
        store.putBoolean(KEY_REVEAL_R18, policy == ContentFilterPolicy.SHOW)
        _state.value = _state.value.copy(r18Filter = policy)
    }

    fun setR18gFilter(policy: ContentFilterPolicy) {
        store.putString(KEY_R18G_POLICY, policy.key)
        _state.value = _state.value.copy(r18gFilter = policy)
    }

    fun setAiFilter(policy: ContentFilterPolicy) {
        store.putString(KEY_AI_POLICY, policy.key)
        _state.value = _state.value.copy(aiFilter = policy)
    }

    fun setRecommendQuality(level: RecommendQualityLevel) {
        store.putString(KEY_RECOMMEND_QUALITY, level.key)
        _state.value = _state.value.copy(recommendQuality = level)
    }

    fun setHideBookmarkedInRecommend(hide: Boolean) {
        store.putBoolean(KEY_HIDE_BOOKMARKED_IN_RECOMMEND, hide)
        _state.value = _state.value.copy(hideBookmarkedInRecommend = hide)
    }

    fun setWaterfallQuality(quality: ImageQuality) {
        val safe = ImageQuality.coerceCardQuality(quality)
        store.putString(KEY_WATERFALL_QUALITY, safe.key)
        _state.value = _state.value.copy(waterfallQuality = safe)
    }

    fun setListQuality(quality: ImageQuality) {
        val safe = ImageQuality.coerceCardQuality(quality)
        store.putString(KEY_LIST_QUALITY, safe.key)
        _state.value = _state.value.copy(listQuality = safe)
    }

    fun setDetailQuality(quality: ImageQuality) {
        store.putString(KEY_DETAIL_QUALITY, quality.key)
        _state.value = _state.value.copy(detailQuality = quality)
    }

    fun setDeveloperModeEnabled(enabled: Boolean) {
        store.putBoolean(KEY_DEVELOPER_MODE, enabled)
        _state.value = _state.value.copy(developerModeEnabled = enabled)
    }

    fun setShowFollowingAuthorWorks(enabled: Boolean) {
        store.putBoolean(KEY_SHOW_FOLLOWING_AUTHOR_WORKS, enabled)
        _state.value = _state.value.copy(showFollowingAuthorWorks = enabled)
    }

    fun setNotifFollowedYou(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_FOLLOWED_YOU, enabled)
        _state.value = _state.value.copy(notifFollowedYou = enabled)
    }

    fun setNotifMyPixivApproved(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_MYPIXIV_APPROVED, enabled)
        _state.value = _state.value.copy(notifMyPixivApproved = enabled)
    }

    fun setNotifFollowingWorks(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_FOLLOWING_WORKS, enabled)
        _state.value = _state.value.copy(notifFollowingWorks = enabled)
    }

    fun setNotifSeriesUpdates(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_SERIES_UPDATES, enabled)
        _state.value = _state.value.copy(notifSeriesUpdates = enabled)
    }

    fun setNotifPixivision(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_PIXIVISION, enabled)
        _state.value = _state.value.copy(notifPixivision = enabled)
    }

    fun setNotifDownload(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_DOWNLOAD, enabled)
        _state.value = _state.value.copy(notifDownload = enabled)
    }

    fun setNotifAppUpdate(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_APP_UPDATE, enabled)
        _state.value = _state.value.copy(notifAppUpdate = enabled)
    }

    fun setNotifPollIntervalMinutes(minutes: Int) {
        val safe = coerceNotifPollInterval(minutes)
        store.putString(KEY_NOTIF_POLL_INTERVAL_MINUTES, safe.toString())
        _state.value = _state.value.copy(notifPollIntervalMinutes = safe)
    }

    fun setNotifWifiOnly(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_WIFI_ONLY, enabled)
        _state.value = _state.value.copy(notifWifiOnly = enabled)
    }

    fun setNotifQuietHours(enabled: Boolean) {
        store.putBoolean(KEY_NOTIF_QUIET_HOURS, enabled)
        _state.value = _state.value.copy(notifQuietHours = enabled)
    }

    fun lastForegroundFollowFeedAt(): Long = readLong(KEY_NOTIF_LAST_FOREGROUND_FOLLOW_AT)

    fun markForegroundFollowFeedActive(nowMs: Long = System.currentTimeMillis()) {
        store.putString(KEY_NOTIF_LAST_FOREGROUND_FOLLOW_AT, nowMs.toString())
    }

    fun lastPixivisionPollAt(): Long = readLong(KEY_NOTIF_LAST_PIXIVISION_AT)

    fun markPixivisionPolled(nowMs: Long = System.currentTimeMillis()) {
        store.putString(KEY_NOTIF_LAST_PIXIVISION_AT, nowMs.toString())
    }

    fun lastLocalSeriesPollAt(): Long = readLong(KEY_NOTIF_LAST_LOCAL_SERIES_AT)

    fun markLocalSeriesPolled(nowMs: Long = System.currentTimeMillis()) {
        store.putString(KEY_NOTIF_LAST_LOCAL_SERIES_AT, nowMs.toString())
    }

    fun setAutoFollowOnBookmark(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_FOLLOW_ON_BOOKMARK, enabled)
        _state.value = _state.value.copy(autoFollowOnBookmark = enabled)
    }

    fun setAutoDownloadOnBookmark(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_DOWNLOAD_ON_BOOKMARK, enabled)
        _state.value = _state.value.copy(autoDownloadOnBookmark = enabled)
    }

    fun setAutoBookmarkOnDownload(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_BOOKMARK_ON_DOWNLOAD, enabled)
        _state.value = _state.value.copy(autoBookmarkOnDownload = enabled)
    }

    fun setDefaultPrivateFollow(enabled: Boolean) {
        store.putBoolean(KEY_DEFAULT_PRIVATE_FOLLOW, enabled)
        _state.value = _state.value.copy(defaultPrivateFollow = enabled)
    }

    fun setDefaultPrivateBookmark(enabled: Boolean) {
        store.putBoolean(KEY_DEFAULT_PRIVATE_BOOKMARK, enabled)
        _state.value = _state.value.copy(defaultPrivateBookmark = enabled)
    }

    fun setBookmarksWaterfall(waterfall: Boolean) {
        store.putBoolean(KEY_BOOKMARKS_WATERFALL, waterfall)
        _state.value = _state.value.copy(bookmarksWaterfall = waterfall)
    }

    fun setBookmarksCategoryMask(mask: Int) {
        val safe = mask and 7
        if (safe == 0) return
        store.putString(KEY_BOOKMARKS_CATEGORY_MASK, safe.toString())
        _state.value = _state.value.copy(bookmarksCategoryMask = safe)
    }

    fun setHomeRecommendedFilter(mask: Int) {
        val safe = mask and 7
        if (safe == 0) return
        store.putString(KEY_HOME_RECOMMENDED_FILTER, safe.toString())
        _state.value = _state.value.copy(homeRecommendedFilter = safe)
    }

    fun setHomeRankingTab(tab: Int) {
        val safe = tab.coerceIn(0, 5)
        store.putString(KEY_HOME_RANKING_TAB, safe.toString())
        _state.value = _state.value.copy(homeRankingTab = safe)
    }

    fun setHomeFollowingFilter(mask: Int) {
        val safe = mask and 7
        if (safe == 0) return
        store.putString(KEY_HOME_FOLLOWING_FILTER, safe.toString())
        _state.value = _state.value.copy(homeFollowingFilter = safe)
    }

    fun setHomeBookmarksFilter(mask: Int) {
        val safe = mask and 7
        if (safe == 0) return
        store.putString(KEY_HOME_BOOKMARKS_FILTER, safe.toString())
        _state.value = _state.value.copy(homeBookmarksFilter = safe)
    }

    fun setHomeBookmarkPrivate(privateOnly: Boolean) {
        store.putBoolean(KEY_HOME_BOOKMARK_PRIVATE, privateOnly)
        _state.value = _state.value.copy(homeBookmarkPrivate = privateOnly)
    }

    fun setSearchSortOrder(order: SearchSortOrder) {
        store.putString(KEY_SEARCH_SORT_ORDER, order.name)
        _state.value = _state.value.copy(searchSortOrder = order)
    }

    fun setSearchRatingFilter(rating: SearchRatingFilter) {
        store.putString(KEY_SEARCH_RATING_FILTER, rating.name)
        _state.value = _state.value.copy(searchRatingFilter = rating)
    }

    fun setSearchDateRange(range: SearchDateRange) {
        store.putString(KEY_SEARCH_DATE_RANGE, range.name)
        _state.value = _state.value.copy(searchDateRange = range)
    }

    fun setSearchAiFilter(filter: SearchAiFilter) {
        store.putString(KEY_SEARCH_AI_FILTER, filter.name)
        _state.value = _state.value.copy(searchAiFilter = filter)
    }

    fun setSearchMinBookmarks(minBookmarks: Int) {
        val safe = minBookmarks.coerceAtLeast(0)
        store.putString(KEY_SEARCH_MIN_BOOKMARKS, safe.toString())
        _state.value = _state.value.copy(searchMinBookmarks = safe)
    }

    fun setSearchHistoryFilter(filter: Int) {
        val safe = filter.coerceIn(0, 3)
        store.putString(KEY_SEARCH_HISTORY_FILTER, safe.toString())
        _state.value = _state.value.copy(searchHistoryFilter = safe)
    }

    fun setHistoryFilter(filter: Int) {
        val safe = filter.coerceIn(0, 3)
        store.putString(KEY_HISTORY_FILTER, safe.toString())
        _state.value = _state.value.copy(historyFilter = safe)
    }

    fun setDownloadHistoryFilter(filter: Int) {
        val safe = filter.coerceIn(0, 2)
        store.putString(KEY_DOWNLOAD_HISTORY_FILTER, safe.toString())
        _state.value = _state.value.copy(downloadHistoryFilter = safe)
    }

    private fun coerceCategoryMask(mask: Int): Int =
        (mask and 7).takeIf { it != 0 } ?: 7

    private fun coerceNotifPollInterval(minutes: Int): Int =
        if (minutes in NOTIF_POLL_INTERVAL_OPTIONS) minutes else DEFAULT_NOTIF_POLL_INTERVAL_MINUTES

    private fun readInt(key: String, default: Int): Int =
        store.getString(key)?.toIntOrNull() ?: default

    private fun readLong(key: String, default: Long = 0L): Long =
        store.getString(key)?.toLongOrNull() ?: default

    /**
     * Compares incoming newest [currentIds] against stored seen IDs for [baselineKey].
     * First call for a user initializes the baseline silently (returning empty) so
     * enabling polling never floods historical items.
     */
    @Synchronized
    fun collectUnseenIdsAndUpdate(baselineKey: String, currentIds: List<String>, maxKeep: Int = 80): List<String> {
        val clean = currentIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (clean.isEmpty()) return emptyList()
        val hasBaseline = store.getString(baselineKey) != null
        val prev = loadStringList(baselineKey)
        val merged = (clean + prev).distinct().take(maxKeep)
        store.putString(baselineKey, encodeStringList(merged))
        if (!hasBaseline) return emptyList()
        val prevSet = prev.toSet()
        return clean.filter { it !in prevSet }
    }

    fun clearNotificationBaselines() {
        store.remove(KEY_NOTIF_SEEN_FOLLOWERS)
        store.remove(KEY_NOTIF_SEEN_MYPIXIV)
        store.remove(KEY_NOTIF_SEEN_FOLLOW_WORKS)
        store.remove(KEY_NOTIF_SEEN_SERIES_EPISODES)
        store.remove(KEY_NOTIF_SEEN_PIXIVISION)
        store.remove(KEY_NOTIF_LAST_PIXIVISION_AT)
        store.remove(KEY_NOTIF_LAST_LOCAL_SERIES_AT)
        store.remove(KEY_NOTIF_LAST_FOREGROUND_FOLLOW_AT)
    }

    fun setBottomBarScrollToTop(enabled: Boolean) {
        store.putBoolean(KEY_BOTTOM_BAR_SCROLL_TO_TOP, enabled)
        _state.value = _state.value.copy(bottomBarScrollToTop = enabled)
    }

    fun setLanguage(value: AppLanguage) {
        store.putString(KEY_LANGUAGE, value.tag)
        _state.value = _state.value.copy(language = value)
    }

    fun setThemeMode(value: ThemeMode) {
        store.putString(KEY_THEME, value.key)
        _state.value = _state.value.copy(themeMode = value)
    }

    fun setContourGlow(value: Boolean) {
        store.putBoolean(KEY_CONTOUR_GLOW, value)
        _state.value = _state.value.copy(contourGlow = value)
    }

    fun setSharedViewEnabled(value: Boolean) {
        store.putBoolean(KEY_SHARED_VIEW_ENABLED, value)
        _state.value = _state.value.copy(sharedViewEnabled = value)
    }

    fun setLeftHanded(value: Boolean) {
        store.putBoolean(KEY_LEFT_HANDED, value)
        _state.value = _state.value.copy(leftHanded = value)
    }

    fun setWelcomeAccepted(value: Boolean) {
        store.putBoolean(KEY_WELCOME_ACCEPTED, value)
        _state.value = _state.value.copy(welcomeAccepted = value)
    }

    fun setDownloadTreeUri(uri: String) {
        val cleaned = uri.trim()
        if (cleaned.isEmpty()) store.remove(KEY_DOWNLOAD_TREE_URI)
        else store.putString(KEY_DOWNLOAD_TREE_URI, cleaned)
        _state.value = _state.value.copy(downloadTreeUri = cleaned)
    }

    fun setProcessTextEnabled(enabled: Boolean) {
        store.putBoolean(KEY_PROCESS_TEXT_ENABLED, enabled)
        _state.value = _state.value.copy(processTextEnabled = enabled)
    }

    fun setExternalAppLinksEnabled(enabled: Boolean) {
        store.putBoolean(KEY_EXTERNAL_APP_LINKS_ENABLED, enabled)
        _state.value = _state.value.copy(externalAppLinksEnabled = enabled)
    }

    fun setDownloadNameFormat(template: String) {
        if (template.isEmpty()) store.remove(KEY_DOWNLOAD_NAME_FORMAT)
        else store.putString(KEY_DOWNLOAD_NAME_FORMAT, template)
        _state.value = _state.value.copy(downloadNameFormat = template)
    }

    fun resetDownloadNameFormat() {
        store.remove(KEY_DOWNLOAD_NAME_FORMAT)
        _state.value = _state.value.copy(downloadNameFormat = "")
    }

    fun setDownloadAutoFolder(enabled: Boolean) {
        store.putBoolean(KEY_DOWNLOAD_AUTO_FOLDER, enabled)
        _state.value = _state.value.copy(downloadAutoFolder = enabled)
    }

    fun setDownloadFolderRule(rule: DownloadFolderRule) {
        store.putString(KEY_DOWNLOAD_FOLDER_RULE, rule.key)
        _state.value = _state.value.copy(downloadFolderRule = rule)
    }

    fun setDownloadConcurrency(count: Int) {
        val clamped = count.coerceIn(MIN_DOWNLOAD_CONCURRENCY, MAX_DOWNLOAD_CONCURRENCY)
        store.putString(KEY_DOWNLOAD_CONCURRENCY, clamped.toString())
        _state.value = _state.value.copy(downloadConcurrency = clamped)
    }

    fun setWorkShareFormat(template: String) {
        if (template.isEmpty()) store.remove(KEY_WORK_SHARE_FORMAT)
        else store.putString(KEY_WORK_SHARE_FORMAT, template)
        _state.value = _state.value.copy(workShareFormat = template)
    }

    fun resetWorkShareFormat() {
        store.remove(KEY_WORK_SHARE_FORMAT)
        _state.value = _state.value.copy(workShareFormat = "")
    }

    fun setAuthorShareFormat(template: String) {
        if (template.isEmpty()) store.remove(KEY_AUTHOR_SHARE_FORMAT)
        else store.putString(KEY_AUTHOR_SHARE_FORMAT, template)
        _state.value = _state.value.copy(authorShareFormat = template)
    }

    fun resetAuthorShareFormat() {
        store.remove(KEY_AUTHOR_SHARE_FORMAT)
        _state.value = _state.value.copy(authorShareFormat = "")
    }

    fun setSkippedUpdateTag(tag: String) {
        val cleaned = tag.trim()
        if (cleaned.isEmpty()) store.remove(KEY_SKIPPED_UPDATE_TAG)
        else store.putString(KEY_SKIPPED_UPDATE_TAG, cleaned)
        _state.value = _state.value.copy(skippedUpdateTag = cleaned)
    }

    fun resetReaderStyle() {
        store.remove(KEY_READER_FONT)
        store.remove(KEY_READER_WEIGHT)
        store.remove(KEY_READER_INDENT)
        store.remove(KEY_READER_PAPER)
        store.remove(KEY_READER_LINE_SPACING)
        store.remove(KEY_READER_FONT_FAMILY)
        store.remove(KEY_READER_PARAGRAPH_SPACING)
        store.remove(KEY_READER_HORIZONTAL_MARGIN)
        store.remove(KEY_READER_VERTICAL_MARGIN)
        store.remove(KEY_READER_VOLUME_KEY_PAGING)
        _state.value = _state.value.copy(
            reader = ReaderStyle(
                paged = _state.value.reader.paged,
                scriptMode = _state.value.reader.scriptMode,
                showRuby = _state.value.reader.showRuby,
            ),
        )
    }

    fun setReaderFontSize(size: Int) {
        val clamped = size.coerceIn(MIN_FONT, MAX_FONT)
        store.putString(KEY_READER_FONT, clamped.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(fontSize = clamped))
    }

    fun setReaderWeight(weight: Int) {
        store.putString(KEY_READER_WEIGHT, weight.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(weight = weight))
    }

    fun setReaderIndent(indent: Boolean) {
        store.putBoolean(KEY_READER_INDENT, indent)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(indent = indent))
    }

    fun setReaderPaperTheme(theme: PaperTheme) {
        store.putString(KEY_READER_PAPER, theme.key)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(paperTheme = theme))
    }

    fun setReaderLineSpacing(multiplier: Float) {
        val clamped = multiplier.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING)
        store.putString(KEY_READER_LINE_SPACING, clamped.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(lineSpacing = clamped))
    }

    fun setReaderPaged(paged: Boolean) {
        store.putBoolean(KEY_READER_PAGED, paged)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(paged = paged))
    }

    fun setReaderScriptMode(mode: ChineseScriptMode) {
        store.putString(KEY_READER_SCRIPT_MODE, mode.key)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(scriptMode = mode))
    }

    fun setReaderFontFamily(family: ReaderFontFamily) {
        store.putString(KEY_READER_FONT_FAMILY, family.key)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(fontFamily = family))
    }

    fun setReaderParagraphSpacing(dp: Int) {
        val clamped = dp.coerceIn(MIN_PARAGRAPH_SPACING, MAX_PARAGRAPH_SPACING)
        store.putString(KEY_READER_PARAGRAPH_SPACING, clamped.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(paragraphSpacing = clamped))
    }

    fun setReaderHorizontalMargin(dp: Int) {
        val clamped = dp.coerceIn(MIN_HORIZONTAL_MARGIN, MAX_HORIZONTAL_MARGIN)
        store.putString(KEY_READER_HORIZONTAL_MARGIN, clamped.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(horizontalMargin = clamped))
    }

    fun setReaderVerticalMargin(dp: Int) {
        val clamped = dp.coerceIn(MIN_VERTICAL_MARGIN, MAX_VERTICAL_MARGIN)
        store.putString(KEY_READER_VERTICAL_MARGIN, clamped.toString())
        _state.value = _state.value.copy(reader = _state.value.reader.copy(verticalMargin = clamped))
    }

    fun setReaderVolumeKeyPaging(enabled: Boolean) {
        store.putBoolean(KEY_READER_VOLUME_KEY_PAGING, enabled)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(volumeKeyPaging = enabled))
    }

    fun setReaderShowRuby(show: Boolean) {
        store.putBoolean(KEY_READER_SHOW_RUBY, show)
        _state.value = _state.value.copy(reader = _state.value.reader.copy(showRuby = show))
    }

    fun setViewerVertical(vertical: Boolean) {
        store.putBoolean(KEY_VIEWER_VERTICAL, vertical)
        _state.value = _state.value.copy(viewerVertical = vertical)
    }

    fun setTranslationProvider(provider: TranslationProvider) {
        store.putString(KEY_TRANSLATION_PROVIDER, provider.key)
        _state.value = _state.value.copy(translationProvider = provider)
    }

    fun setTranslationTargetLanguage(target: TranslationTargetLanguage) {
        store.putString(KEY_TRANSLATION_TARGET_LANG, target.key)
        _state.value = _state.value.copy(translationTargetLanguage = target)
    }

    fun setTranslationLlmBaseUrl(baseUrl: String) {
        val trimmed = baseUrl.trim()
        if (trimmed.isEmpty()) store.remove(KEY_TRANSLATION_LLM_BASE_URL)
        else store.putString(KEY_TRANSLATION_LLM_BASE_URL, trimmed)
        _state.value = _state.value.copy(translationLlmBaseUrl = trimmed)
    }

    fun setTranslationLlmApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) store.remove(KEY_TRANSLATION_LLM_API_KEY)
        else store.putString(KEY_TRANSLATION_LLM_API_KEY, trimmed)
        _state.value = _state.value.copy(translationLlmApiKey = trimmed)
    }

    fun setTranslationLlmModel(model: String) {
        val trimmed = model.trim()
        if (trimmed.isEmpty()) store.remove(KEY_TRANSLATION_LLM_MODEL)
        else store.putString(KEY_TRANSLATION_LLM_MODEL, trimmed)
        _state.value = _state.value.copy(translationLlmModel = trimmed)
    }

    fun setTranslationLlmPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) store.remove(KEY_TRANSLATION_LLM_PROMPT)
        else store.putString(KEY_TRANSLATION_LLM_PROMPT, trimmed)
        _state.value = _state.value.copy(translationLlmPrompt = trimmed)
    }

    fun setAutoTranslate(enabled: Boolean) {
        store.putBoolean(KEY_AUTO_TRANSLATE, enabled)
        _state.value = _state.value.copy(autoTranslate = enabled)
    }

    fun setImmersiveViewing(enabled: Boolean) {
        store.putBoolean(KEY_IMMERSIVE_VIEWING, enabled)
        _state.value = _state.value.copy(immersiveViewing = enabled)
    }

    fun setTranslationEngine(scope: TranslationScope, provider: TranslationProvider) {
        when (scope) {
            TranslationScope.NOVEL_BODY -> {
                store.putString(KEY_TRANSLATION_NOVEL_ENGINE, provider.key)
                _state.value = _state.value.copy(translationNovelEngine = provider)
            }
            TranslationScope.TITLE -> {
                store.putString(KEY_TRANSLATION_TITLE_ENGINE, provider.key)
                _state.value = _state.value.copy(translationTitleEngine = provider)
            }
            TranslationScope.CAPTION -> {
                store.putString(KEY_TRANSLATION_CAPTION_ENGINE, provider.key)
                _state.value = _state.value.copy(translationCaptionEngine = provider)
            }
            TranslationScope.COMMENT -> {
                store.putString(KEY_TRANSLATION_COMMENT_ENGINE, provider.key)
                _state.value = _state.value.copy(translationCommentEngine = provider)
            }
        }
    }

    fun setTranslateNovelTitle(enabled: Boolean) {
        store.putBoolean(KEY_TRANSLATE_NOVEL_TITLE, enabled)
        _state.value = _state.value.copy(translateNovelTitle = enabled)
    }

    // --------------------------------------------------------------- history

    /** Newest first, de-duplicated by (pid, kind), capped at [MAX_HISTORY]. */
    fun addHistory(entry: HistoryEntry) {
        if (entry.pid.isBlank() || entry.title.isBlank()) return
        val next = (listOf(entry) + _state.value.history.filterNot {
            it.pid == entry.pid && it.kind == entry.kind
        }).take(MAX_HISTORY)
        store.putString(KEY_HISTORY, encodeHistory(next))
        _state.value = _state.value.copy(history = next)
    }

    fun removeHistory(pid: String, kind: String) {
        val next = _state.value.history.filterNot { it.pid == pid && it.kind == kind }
        if (next.size == _state.value.history.size) return
        if (next.isEmpty()) store.remove(KEY_HISTORY) else store.putString(KEY_HISTORY, encodeHistory(next))
        _state.value = _state.value.copy(history = next)
    }

    fun clearHistory() {
        store.remove(KEY_HISTORY)
        _state.value = _state.value.copy(history = emptyList())
    }

    // -------------------------------------------------------- search history

    /** Records a searched keyword or tag separately from work browsing history (newest first). */
    fun addSearchHistory(
        query: String,
        mode: SearchMode = SearchMode.KEYWORD,
        at: Long = System.currentTimeMillis(),
    ) {
        val normalized = query.trim()
        if (normalized.isEmpty()) return
        val modeKey = mode.key
        val entry = SearchHistoryEntry(query = normalized, mode = modeKey, at = at)
        val next = (listOf(entry) + _state.value.searchHistory.filterNot {
            it.query.equals(normalized, ignoreCase = true)
        }).take(MAX_SEARCH_HISTORY)
        store.putString(KEY_SEARCH_HISTORY, encodeSearchHistory(next))
        _state.value = _state.value.copy(searchHistory = next)
    }

    fun removeSearchHistory(query: String) {
        val normalized = query.trim()
        if (normalized.isEmpty()) return
        val next = _state.value.searchHistory.filterNot {
            it.query.equals(normalized, ignoreCase = true)
        }
        if (next.size == _state.value.searchHistory.size) return
        if (next.isEmpty()) store.remove(KEY_SEARCH_HISTORY)
        else store.putString(KEY_SEARCH_HISTORY, encodeSearchHistory(next))
        _state.value = _state.value.copy(searchHistory = next)
    }

    fun clearSearchHistory() {
        store.remove(KEY_SEARCH_HISTORY)
        _state.value = _state.value.copy(searchHistory = emptyList())
    }

    fun recordDownloadHistory(entry: DownloadHistoryRecord) {
        val next = (listOf(entry) + _state.value.downloadHistory.filterNot { it.id == entry.id })
            .take(MAX_DOWNLOAD_HISTORY)
        store.putString(KEY_DOWNLOAD_HISTORY, encodeDownloadHistory(next))
        _state.value = _state.value.copy(downloadHistory = next)
    }

    fun removeDownloadHistory(id: String) {
        val next = _state.value.downloadHistory.filterNot { it.id == id }
        if (next.size == _state.value.downloadHistory.size) return
        if (next.isEmpty()) store.remove(KEY_DOWNLOAD_HISTORY)
        else store.putString(KEY_DOWNLOAD_HISTORY, encodeDownloadHistory(next))
        _state.value = _state.value.copy(downloadHistory = next)
    }

    fun clearDownloadHistory() {
        store.remove(KEY_DOWNLOAD_HISTORY)
        _state.value = _state.value.copy(downloadHistory = emptyList())
    }

    /** Toggles bookmarking [tag] locally; returns `true` when [tag] is now favorited. */
    fun toggleFavoriteTag(tag: String): Boolean =
        toggleTagPreference(KEY_FAVORITE_TAGS, _state.value.favoriteTags, tag) { next ->
            _state.value = _state.value.copy(favoriteTags = next)
        }

    /** Toggles blocking [tag] locally; returns `true` when [tag] is now blocked. */
    fun toggleBlockedTag(tag: String): Boolean =
        toggleTagPreference(KEY_BLOCKED_TAGS, _state.value.blockedTags, tag) { next ->
            _state.value = _state.value.copy(blockedTags = next)
        }

    private inline fun toggleTagPreference(
        key: String,
        currentList: List<String>,
        tag: String,
        apply: (List<String>) -> Unit,
    ): Boolean {
        val normalized = tag.trim()
        if (normalized.isEmpty()) return false
        val alreadyPresent = normalized in currentList
        val next = if (alreadyPresent) {
            currentList.filterNot { it == normalized }
        } else {
            listOf(normalized) + currentList
        }
        if (next.isEmpty()) store.remove(key)
        else store.putString(key, encodeStringList(next))
        apply(next)
        return !alreadyPresent
    }

    private fun load(): SettingsState {
        val cookie = store.getString(KEY_COOKIE).orEmpty()
        val accessToken = store.getString(KEY_OAUTH_ACCESS_TOKEN).orEmpty()
        val refreshToken = store.getString(KEY_OAUTH_REFRESH_TOKEN).orEmpty()
        val expiresAtMillis = store.getString(KEY_OAUTH_EXPIRES_AT)?.toLongOrNull() ?: 0L
        val userId = store.getString(KEY_USER_ID)
        val savedUserName = store.getString(KEY_USER_NAME).orEmpty()
        val legacySession = when {
            !userId.isNullOrBlank() && (accessToken.isNotBlank() || refreshToken.isNotBlank()) -> Session(
                cookie = cookie,
                userId = userId,
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtMillis = expiresAtMillis,
            )
            !userId.isNullOrBlank() && cookie.isNotBlank() -> Session(cookie = cookie, userId = userId)
            else -> null
        }
        val persistedAccounts = loadAccounts()
        val accounts = when {
            persistedAccounts.isNotEmpty() -> {
                if (legacySession != null && persistedAccounts.none { it.userId == legacySession.userId }) {
                    persistedAccounts + StoredAccount(
                        userId = legacySession.userId,
                        cookie = legacySession.cookie,
                        accessToken = legacySession.accessToken,
                        refreshToken = legacySession.refreshToken,
                        expiresAtMillis = legacySession.expiresAtMillis,
                        name = savedUserName,
                    )
                } else {
                    persistedAccounts
                }
            }
            legacySession != null -> listOf(
                StoredAccount(
                    userId = legacySession.userId,
                    cookie = legacySession.cookie,
                    accessToken = legacySession.accessToken,
                    refreshToken = legacySession.refreshToken,
                    expiresAtMillis = legacySession.expiresAtMillis,
                    name = savedUserName,
                ),
            )
            else -> emptyList()
        }
        val activeAccount = if (legacySession != null) {
            accounts.firstOrNull { it.userId == legacySession.userId }
        } else {
            null
        }
        val session = activeAccount?.toSession() ?: legacySession
        val resolvedUserName = when {
            session == null -> ""
            !activeAccount?.name.isNullOrBlank() -> activeAccount.name
            else -> savedUserName
        }
        val legacyRevealR18 = store.getBoolean(KEY_REVEAL_R18, true)
        val legacyDefaultPolicy = if (legacyRevealR18) ContentFilterPolicy.SHOW else ContentFilterPolicy.BLUR
        val r18Filter = ContentFilterPolicy.fromKey(store.getString(KEY_R18_POLICY)) ?: legacyDefaultPolicy
        val r18gFilter = ContentFilterPolicy.fromKey(store.getString(KEY_R18G_POLICY)) ?: r18Filter
        val aiFilter = ContentFilterPolicy.fromKey(store.getString(KEY_AI_POLICY)) ?: ContentFilterPolicy.SHOW
        val recommendQuality = RecommendQualityLevel.fromKey(store.getString(KEY_RECOMMEND_QUALITY))
        val hideBookmarkedInRecommend = store.getBoolean(KEY_HIDE_BOOKMARKED_IN_RECOMMEND, false)
        return SettingsState(
            session = session,
            sessionUserName = resolvedUserName,
            accounts = accounts,
            r18Filter = r18Filter,
            r18gFilter = r18gFilter,
            aiFilter = aiFilter,
            recommendQuality = recommendQuality,
            hideBookmarkedInRecommend = hideBookmarkedInRecommend,
            waterfallQuality = ImageQuality.coerceCardQuality(
                ImageQuality.fromKey(store.getString(KEY_WATERFALL_QUALITY), ImageQuality.LOW),
            ),
            listQuality = ImageQuality.coerceCardQuality(
                ImageQuality.fromKey(store.getString(KEY_LIST_QUALITY), ImageQuality.MEDIUM),
            ),
            detailQuality = ImageQuality.fromKey(store.getString(KEY_DETAIL_QUALITY), ImageQuality.MEDIUM),
            bottomBarScrollToTop = store.getBoolean(KEY_BOTTOM_BAR_SCROLL_TO_TOP, true),
            language = AppLanguage.fromTag(store.getString(KEY_LANGUAGE)),
            themeMode = ThemeMode.fromKey(store.getString(KEY_THEME)),
            contourGlow = store.getBoolean(KEY_CONTOUR_GLOW, true),
            sharedViewEnabled = store.getBoolean(KEY_SHARED_VIEW_ENABLED, true),
            leftHanded = store.getBoolean(KEY_LEFT_HANDED, false),
            welcomeAccepted = store.getBoolean(KEY_WELCOME_ACCEPTED, false),
            history = loadHistory(),
            searchHistory = loadSearchHistory(),
            favoriteTags = loadStringList(KEY_FAVORITE_TAGS),
            blockedTags = loadStringList(KEY_BLOCKED_TAGS),
            downloadTreeUri = store.getString(KEY_DOWNLOAD_TREE_URI).orEmpty(),
            downloadNameFormat = store.getString(KEY_DOWNLOAD_NAME_FORMAT).orEmpty(),
            downloadAutoFolder = store.getBoolean(KEY_DOWNLOAD_AUTO_FOLDER, true),
            downloadFolderRule = DownloadFolderRule.fromKey(store.getString(KEY_DOWNLOAD_FOLDER_RULE)),
            downloadConcurrency = store.getString(KEY_DOWNLOAD_CONCURRENCY)?.toIntOrNull()
                ?.coerceIn(MIN_DOWNLOAD_CONCURRENCY, MAX_DOWNLOAD_CONCURRENCY) ?: DEFAULT_DOWNLOAD_CONCURRENCY,
            downloadHistory = loadDownloadHistory(),
            processTextEnabled = store.getBoolean(KEY_PROCESS_TEXT_ENABLED, true),
            externalAppLinksEnabled = store.getBoolean(KEY_EXTERNAL_APP_LINKS_ENABLED, true),
            workShareFormat = store.getString(KEY_WORK_SHARE_FORMAT).orEmpty(),
            authorShareFormat = store.getString(KEY_AUTHOR_SHARE_FORMAT).orEmpty(),
            skippedUpdateTag = store.getString(KEY_SKIPPED_UPDATE_TAG).orEmpty(),
            viewerVertical = store.getBoolean(KEY_VIEWER_VERTICAL, true),
            developerModeEnabled = store.getBoolean(KEY_DEVELOPER_MODE, false),
            showFollowingAuthorWorks = store.getBoolean(KEY_SHOW_FOLLOWING_AUTHOR_WORKS, true),
            notifFollowedYou = store.getBoolean(KEY_NOTIF_FOLLOWED_YOU, true),
            notifMyPixivApproved = store.getBoolean(KEY_NOTIF_MYPIXIV_APPROVED, true),
            notifFollowingWorks = store.getBoolean(KEY_NOTIF_FOLLOWING_WORKS, true),
            notifSeriesUpdates = store.getBoolean(KEY_NOTIF_SERIES_UPDATES, true),
            notifPixivision = store.getBoolean(KEY_NOTIF_PIXIVISION, true),
            notifDownload = store.getBoolean(KEY_NOTIF_DOWNLOAD, true),
            notifAppUpdate = store.getBoolean(KEY_NOTIF_APP_UPDATE, true),
            notifPollIntervalMinutes = coerceNotifPollInterval(
                readInt(KEY_NOTIF_POLL_INTERVAL_MINUTES, DEFAULT_NOTIF_POLL_INTERVAL_MINUTES),
            ),
            notifWifiOnly = store.getBoolean(KEY_NOTIF_WIFI_ONLY, false),
            notifQuietHours = store.getBoolean(KEY_NOTIF_QUIET_HOURS, false),
            autoFollowOnBookmark = store.getBoolean(KEY_AUTO_FOLLOW_ON_BOOKMARK, false),
            autoDownloadOnBookmark = store.getBoolean(KEY_AUTO_DOWNLOAD_ON_BOOKMARK, false),
            autoBookmarkOnDownload = store.getBoolean(KEY_AUTO_BOOKMARK_ON_DOWNLOAD, false),
            defaultPrivateFollow = store.getBoolean(KEY_DEFAULT_PRIVATE_FOLLOW, false),
            defaultPrivateBookmark = store.getBoolean(KEY_DEFAULT_PRIVATE_BOOKMARK, false),
            bookmarksWaterfall = store.getBoolean(KEY_BOOKMARKS_WATERFALL, false),
            bookmarksCategoryMask = coerceCategoryMask(readInt(KEY_BOOKMARKS_CATEGORY_MASK, 7)),
            homeRecommendedFilter = coerceCategoryMask(readInt(KEY_HOME_RECOMMENDED_FILTER, 7)),
            homeRankingTab = readInt(KEY_HOME_RANKING_TAB, 0).coerceIn(0, 5),
            homeFollowingFilter = coerceCategoryMask(readInt(KEY_HOME_FOLLOWING_FILTER, 7)),
            homeBookmarksFilter = coerceCategoryMask(readInt(KEY_HOME_BOOKMARKS_FILTER, 7)),
            homeBookmarkPrivate = store.getBoolean(KEY_HOME_BOOKMARK_PRIVATE, false),
            searchSortOrder = store.getString(KEY_SEARCH_SORT_ORDER)
                ?.let { raw -> SearchSortOrder.entries.firstOrNull { it.name == raw } }
                ?: SearchSortOrder.NEWEST,
            searchRatingFilter = store.getString(KEY_SEARCH_RATING_FILTER)
                ?.let { raw -> SearchRatingFilter.entries.firstOrNull { it.name == raw } }
                ?: SearchRatingFilter.ALL,
            searchDateRange = store.getString(KEY_SEARCH_DATE_RANGE)
                ?.let { raw -> SearchDateRange.entries.firstOrNull { it.name == raw } }
                ?: SearchDateRange.ALL,
            searchAiFilter = store.getString(KEY_SEARCH_AI_FILTER)
                ?.let { raw -> SearchAiFilter.entries.firstOrNull { it.name == raw } }
                ?: SearchAiFilter.ALL,
            searchMinBookmarks = readInt(KEY_SEARCH_MIN_BOOKMARKS, 0).coerceAtLeast(0),
            searchHistoryFilter = readInt(KEY_SEARCH_HISTORY_FILTER, 0).coerceIn(0, 3),
            historyFilter = readInt(KEY_HISTORY_FILTER, 0).coerceIn(0, 3),
            downloadHistoryFilter = readInt(KEY_DOWNLOAD_HISTORY_FILTER, 0).coerceIn(0, 2),
            translationProvider = TranslationProvider.fromKey(store.getString(KEY_TRANSLATION_PROVIDER)),
            translationTargetLanguage = TranslationTargetLanguage.fromKey(store.getString(KEY_TRANSLATION_TARGET_LANG)),
            translationLlmBaseUrl = store.getString(KEY_TRANSLATION_LLM_BASE_URL).orEmpty(),
            translationLlmApiKey = store.getString(KEY_TRANSLATION_LLM_API_KEY).orEmpty(),
            translationLlmModel = store.getString(KEY_TRANSLATION_LLM_MODEL).orEmpty(),
            translationLlmPrompt = store.getString(KEY_TRANSLATION_LLM_PROMPT).orEmpty(),
            translationNovelEngine = store.getString(KEY_TRANSLATION_NOVEL_ENGINE)
                ?.let(TranslationProvider::fromKey)
                ?: TranslationProvider.CUSTOM_LLM,
            translationTitleEngine = store.getString(KEY_TRANSLATION_TITLE_ENGINE)
                ?.let(TranslationProvider::fromKey)
                ?: TranslationProvider.GOOGLE,
            translationCaptionEngine = store.getString(KEY_TRANSLATION_CAPTION_ENGINE)
                ?.let(TranslationProvider::fromKey)
                ?: TranslationProvider.GOOGLE,
            translationCommentEngine = store.getString(KEY_TRANSLATION_COMMENT_ENGINE)
                ?.let(TranslationProvider::fromKey)
                ?: TranslationProvider.GOOGLE,
            translateNovelTitle = store.getBoolean(KEY_TRANSLATE_NOVEL_TITLE, false),
            autoTranslate = store.getBoolean(KEY_AUTO_TRANSLATE, false),
            immersiveViewing = store.getBoolean(KEY_IMMERSIVE_VIEWING, false),
            reader = ReaderStyle(
                fontSize = store.getString(KEY_READER_FONT)?.toIntOrNull()?.coerceIn(MIN_FONT, MAX_FONT) ?: 17,
                weight = store.getString(KEY_READER_WEIGHT)?.toIntOrNull() ?: 400,
                indent = store.getBoolean(KEY_READER_INDENT, true),
                paperTheme = PaperTheme.fromKey(store.getString(KEY_READER_PAPER)),
                lineSpacing = store.getString(KEY_READER_LINE_SPACING)?.toFloatOrNull()
                    ?.coerceIn(MIN_LINE_SPACING, MAX_LINE_SPACING) ?: 1.9f,
                paged = store.getBoolean(KEY_READER_PAGED, false),
                scriptMode = ChineseScriptMode.fromKey(store.getString(KEY_READER_SCRIPT_MODE)),
                fontFamily = ReaderFontFamily.fromKey(store.getString(KEY_READER_FONT_FAMILY)),
                paragraphSpacing = store.getString(KEY_READER_PARAGRAPH_SPACING)?.toIntOrNull()
                    ?.coerceIn(MIN_PARAGRAPH_SPACING, MAX_PARAGRAPH_SPACING) ?: 14,
                horizontalMargin = store.getString(KEY_READER_HORIZONTAL_MARGIN)?.toIntOrNull()
                    ?.coerceIn(MIN_HORIZONTAL_MARGIN, MAX_HORIZONTAL_MARGIN) ?: 24,
                verticalMargin = store.getString(KEY_READER_VERTICAL_MARGIN)?.toIntOrNull()
                    ?.coerceIn(MIN_VERTICAL_MARGIN, MAX_VERTICAL_MARGIN) ?: 16,
                volumeKeyPaging = store.getBoolean(KEY_READER_VOLUME_KEY_PAGING, false),
                showRuby = store.getBoolean(KEY_READER_SHOW_RUBY, true),
            ),
        )
    }

    private fun loadAccounts(): List<StoredAccount> {
        val raw = store.getString(KEY_ACCOUNTS) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val uid = o.optString("uid").trim()
                    if (uid.isEmpty()) continue
                    val cookie = o.optString("cookie")
                    val access = o.optString("access")
                    val refresh = o.optString("refresh")
                    if (cookie.isBlank() && access.isBlank() && refresh.isBlank()) continue
                    if (any { it.userId == uid }) continue
                    add(
                        StoredAccount(
                            userId = uid,
                            cookie = cookie,
                            accessToken = access,
                            refreshToken = refresh,
                            expiresAtMillis = o.optLong("expiresAt", 0L),
                            name = o.optString("name"),
                            account = o.optString("account"),
                            mailAddress = o.optString("mail"),
                            avatarUrl = o.optString("avatar"),
                            isPremium = o.optBoolean("premium", false),
                            xRestrict = o.optInt("xr", 0),
                            isMailAuthorized = o.optBoolean("mailAuth", false),
                            metadataSynced = o.optBoolean("metaSynced", false),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeAccounts(accounts: List<StoredAccount>): String {
        val array = JSONArray()
        accounts.forEach { a ->
            array.put(
                JSONObject().apply {
                    put("uid", a.userId)
                    if (a.cookie.isNotEmpty()) put("cookie", a.cookie)
                    if (a.accessToken.isNotEmpty()) put("access", a.accessToken)
                    if (a.refreshToken.isNotEmpty()) put("refresh", a.refreshToken)
                    if (a.expiresAtMillis != 0L) put("expiresAt", a.expiresAtMillis)
                    if (a.name.isNotEmpty()) put("name", a.name)
                    if (a.account.isNotEmpty()) put("account", a.account)
                    if (a.mailAddress.isNotEmpty()) put("mail", a.mailAddress)
                    if (a.avatarUrl.isNotEmpty()) put("avatar", a.avatarUrl)
                    if (a.isPremium) put("premium", true)
                    if (a.xRestrict != 0) put("xr", a.xRestrict)
                    if (a.isMailAuthorized) put("mailAuth", true)
                    if (a.metadataSynced) put("metaSynced", true)
                },
            )
        }
        return array.toString()
    }

    private fun loadSearchHistory(): List<SearchHistoryEntry> {
        val raw = store.getString(KEY_SEARCH_HISTORY) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                val seen = HashSet<String>()
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val query = o.optString("q").trim()
                    if (query.isEmpty() || !seen.add(query.lowercase())) continue
                    val mode = SearchMode.fromKey(o.optString("m")).key
                    add(
                        SearchHistoryEntry(
                            query = query,
                            mode = mode,
                            at = o.optLong("at"),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeSearchHistory(entries: List<SearchHistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("q", e.query)
                    if (e.mode != "keyword") put("m", e.mode)
                    if (e.at != 0L) put("at", e.at)
                },
            )
        }
        return array.toString()
    }

    private fun loadHistory(): List<HistoryEntry> {
        val raw = store.getString(KEY_HISTORY) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val pid = o.optString("pid")
                    if (pid.isEmpty()) continue
                    add(
                        HistoryEntry(
                            pid = pid,
                            kind = o.optString("kind", HistoryEntry.KIND_ILLUST),
                            title = o.optString("title"),
                            thumbUrl = o.optString("thumb"),
                            at = o.optLong("at"),
                            userName = o.optString("user"),
                            illustType = o.optInt("type", 0),
                            xRestrict = o.optInt("xr", 0),
                            aiType = o.optInt("ai", 0),
                            tags = stringListFromJson(o.optJSONArray("tags")),
                        ),
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun encodeHistory(entries: List<HistoryEntry>): String {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("pid", e.pid)
                    put("kind", e.kind)
                    put("title", e.title)
                    put("thumb", e.thumbUrl)
                    put("at", e.at)
                    put("user", e.userName)
                    put("type", e.illustType)
                    if (e.xRestrict != 0) put("xr", e.xRestrict)
                    if (e.aiType != 0) put("ai", e.aiType)
                    if (e.tags.isNotEmpty()) put("tags", JSONArray().apply { e.tags.forEach(::put) })
                },
            )
        }
        return array.toString()
    }

    private fun loadStringList(key: String): List<String> {
        val raw = store.getString(key) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val value = array.optString(i).trim()
                    if (value.isNotEmpty() && value !in this) add(value)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadDownloadHistory(): List<DownloadHistoryRecord> {
        val raw = store.getString(KEY_DOWNLOAD_HISTORY) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val workId = o.optString("workId")
                    if (id.isEmpty() || workId.isEmpty()) continue
                    add(
                        DownloadHistoryRecord(
                            id = id,
                            workId = workId,
                            kind = o.optString("kind", HistoryEntry.KIND_ILLUST),
                            illustType = o.optInt("type", 0),
                            title = o.optString("title"),
                            userName = o.optString("user"),
                            userId = o.optString("uid"),
                            thumbUrl = o.optString("thumb"),
                            xRestrict = o.optInt("xr", 0),
                            aiType = o.optInt("ai", 0),
                            completedCount = o.optInt("done", 0),
                            totalCount = o.optInt("total", 0),
                            status = o.optString("status", DownloadHistoryRecord.STATUS_COMPLETED),
                            savedUris = stringListFromJson(o.optJSONArray("uris")),
                            lastPath = o.optString("path"),
                            error = o.optString("error"),
                            createdAt = o.optLong("at"),
                        ),
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeDownloadHistory(entries: List<DownloadHistoryRecord>): String {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("workId", e.workId)
                    put("kind", e.kind)
                    put("type", e.illustType)
                    put("title", e.title)
                    put("user", e.userName)
                    if (e.userId.isNotEmpty()) put("uid", e.userId)
                    if (e.thumbUrl.isNotEmpty()) put("thumb", e.thumbUrl)
                    if (e.xRestrict != 0) put("xr", e.xRestrict)
                    if (e.aiType != 0) put("ai", e.aiType)
                    put("done", e.completedCount)
                    put("total", e.totalCount)
                    put("status", e.status)
                    if (e.savedUris.isNotEmpty()) put("uris", JSONArray().apply { e.savedUris.forEach(::put) })
                    if (e.lastPath.isNotEmpty()) put("path", e.lastPath)
                    if (e.error.isNotEmpty()) put("error", e.error)
                    put("at", e.createdAt)
                },
            )
        }
        return array.toString()
    }

    private fun stringListFromJson(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i)
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun encodeStringList(items: List<String>): String =
        JSONArray().apply { items.forEach { put(it) } }.toString()

    companion object {
        private const val KEY_COOKIE = "session_cookie"
        private const val KEY_ACCOUNTS = "stored_accounts"
        private const val KEY_OAUTH_ACCESS_TOKEN = "oauth_access_token"
        private const val KEY_OAUTH_REFRESH_TOKEN = "oauth_refresh_token"
        private const val KEY_OAUTH_EXPIRES_AT = "oauth_expires_at"
        private const val KEY_PENDING_PKCE_VERIFIER = "pending_pkce_verifier"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "session_user_name"
        private const val KEY_REVEAL_R18 = "reveal_r18"
        private const val KEY_R18_POLICY = "r18_policy"
        private const val KEY_R18G_POLICY = "r18g_policy"
        private const val KEY_AI_POLICY = "ai_policy"
        private const val KEY_RECOMMEND_QUALITY = "recommend_quality"
        private const val KEY_HIDE_BOOKMARKED_IN_RECOMMEND = "hide_bookmarked_in_recommend"
        private const val KEY_WATERFALL_QUALITY = "waterfall_quality"
        private const val KEY_LIST_QUALITY = "list_quality"
        private const val KEY_DETAIL_QUALITY = "detail_quality"
        private const val KEY_BOTTOM_BAR_SCROLL_TO_TOP = "bottom_bar_scroll_to_top"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_CONTOUR_GLOW = "contour_glow"
        private const val KEY_SHARED_VIEW_ENABLED = "shared_view_enabled"
        private const val KEY_LEFT_HANDED = "left_handed"
        private const val KEY_WELCOME_ACCEPTED = "welcome_accepted"
        private const val KEY_HISTORY = "history"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_FAVORITE_TAGS = "favorite_tags"
        private const val KEY_BLOCKED_TAGS = "blocked_tags"
        private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
        private const val KEY_DOWNLOAD_NAME_FORMAT = "download_name_format"
        private const val KEY_DOWNLOAD_AUTO_FOLDER = "download_auto_folder"
        private const val KEY_DOWNLOAD_FOLDER_RULE = "download_folder_rule"
        private const val KEY_DOWNLOAD_CONCURRENCY = "download_concurrency"
        private const val KEY_DOWNLOAD_HISTORY = "download_history"
        private const val KEY_PROCESS_TEXT_ENABLED = "process_text_enabled"
        private const val KEY_EXTERNAL_APP_LINKS_ENABLED = "external_app_links_enabled"
        private const val KEY_WORK_SHARE_FORMAT = "work_share_format"
        private const val KEY_AUTHOR_SHARE_FORMAT = "author_share_format"
        private const val KEY_SKIPPED_UPDATE_TAG = "skipped_update_tag"
        private const val KEY_READER_FONT = "reader_font_size"
        private const val KEY_READER_WEIGHT = "reader_font_weight"
        private const val KEY_READER_INDENT = "reader_indent"
        private const val KEY_READER_PAPER = "reader_paper_theme"
        private const val KEY_READER_LINE_SPACING = "reader_line_spacing"
        private const val KEY_READER_PAGED = "reader_paged"
        private const val KEY_READER_SCRIPT_MODE = "reader_script_mode"
        private const val KEY_READER_FONT_FAMILY = "reader_font_family"
        private const val KEY_READER_PARAGRAPH_SPACING = "reader_paragraph_spacing"
        private const val KEY_READER_HORIZONTAL_MARGIN = "reader_horizontal_margin"
        private const val KEY_READER_VERTICAL_MARGIN = "reader_vertical_margin"
        private const val KEY_READER_VOLUME_KEY_PAGING = "reader_volume_key_paging"
        private const val KEY_READER_SHOW_RUBY = "reader_show_ruby"
        private const val KEY_VIEWER_VERTICAL = "viewer_vertical"
        private const val KEY_DEVELOPER_MODE = "developer_mode"
        private const val KEY_SHOW_FOLLOWING_AUTHOR_WORKS = "show_following_author_works"
        private const val KEY_NOTIF_FOLLOWED_YOU = "notif_followed_you"
        private const val KEY_NOTIF_MYPIXIV_APPROVED = "notif_mypixiv_approved"
        private const val KEY_NOTIF_FOLLOWING_WORKS = "notif_following_works"
        private const val KEY_NOTIF_SERIES_UPDATES = "notif_series_updates"
        private const val KEY_NOTIF_PIXIVISION = "notif_pixivision"
        private const val KEY_NOTIF_DOWNLOAD = "notif_download"
        private const val KEY_NOTIF_APP_UPDATE = "notif_app_update"
        private const val KEY_NOTIF_POLL_INTERVAL_MINUTES = "notif_poll_interval_minutes"
        private const val KEY_NOTIF_WIFI_ONLY = "notif_wifi_only"
        private const val KEY_NOTIF_QUIET_HOURS = "notif_quiet_hours"
        private const val KEY_NOTIF_LAST_PIXIVISION_AT = "notif_last_pixivision_at"
        private const val KEY_NOTIF_LAST_LOCAL_SERIES_AT = "notif_last_local_series_at"
        private const val KEY_NOTIF_LAST_FOREGROUND_FOLLOW_AT = "notif_last_foreground_follow_at"
        private const val KEY_AUTO_FOLLOW_ON_BOOKMARK = "auto_follow_on_bookmark"
        private const val KEY_AUTO_DOWNLOAD_ON_BOOKMARK = "auto_download_on_bookmark"
        private const val KEY_AUTO_BOOKMARK_ON_DOWNLOAD = "auto_bookmark_on_download"
        private const val KEY_DEFAULT_PRIVATE_FOLLOW = "default_private_follow"
        private const val KEY_DEFAULT_PRIVATE_BOOKMARK = "default_private_bookmark"
        private const val KEY_BOOKMARKS_WATERFALL = "bookmarks_waterfall"
        private const val KEY_BOOKMARKS_CATEGORY_MASK = "bookmarks_category_mask"
        private const val KEY_HOME_RECOMMENDED_FILTER = "home_recommended_filter"
        private const val KEY_HOME_RANKING_TAB = "home_ranking_tab"
        private const val KEY_HOME_FOLLOWING_FILTER = "home_following_filter"
        private const val KEY_HOME_BOOKMARKS_FILTER = "home_bookmarks_filter"
        private const val KEY_HOME_BOOKMARK_PRIVATE = "home_bookmark_private"
        private const val KEY_SEARCH_SORT_ORDER = "search_sort_order"
        private const val KEY_SEARCH_RATING_FILTER = "search_rating_filter"
        private const val KEY_SEARCH_DATE_RANGE = "search_date_range"
        private const val KEY_SEARCH_AI_FILTER = "search_ai_filter"
        private const val KEY_SEARCH_MIN_BOOKMARKS = "search_min_bookmarks"
        private const val KEY_SEARCH_HISTORY_FILTER = "search_history_filter"
        private const val KEY_HISTORY_FILTER = "history_filter"
        private const val KEY_DOWNLOAD_HISTORY_FILTER = "download_history_filter"
        private const val KEY_TRANSLATION_PROVIDER = "translation_provider"
        private const val KEY_TRANSLATION_TARGET_LANG = "translation_target_lang"
        private const val KEY_TRANSLATION_LLM_BASE_URL = "translation_llm_base_url"
        private const val KEY_TRANSLATION_LLM_API_KEY = "translation_llm_api_key"
        private const val KEY_TRANSLATION_LLM_MODEL = "translation_llm_model"
        private const val KEY_TRANSLATION_LLM_PROMPT = "translation_llm_prompt"
        private const val KEY_TRANSLATION_NOVEL_ENGINE = "translation_novel_engine"
        private const val KEY_TRANSLATION_TITLE_ENGINE = "translation_title_engine"
        private const val KEY_TRANSLATION_CAPTION_ENGINE = "translation_caption_engine"
        private const val KEY_TRANSLATION_COMMENT_ENGINE = "translation_comment_engine"
        private const val KEY_TRANSLATE_NOVEL_TITLE = "translate_novel_title"
        private const val KEY_AUTO_TRANSLATE = "auto_translate"
        private const val KEY_IMMERSIVE_VIEWING = "immersive_viewing"
        const val KEY_NOTIF_SEEN_FOLLOWERS = "notif_seen_followers"
        const val KEY_NOTIF_SEEN_MYPIXIV = "notif_seen_mypixiv"
        const val KEY_NOTIF_SEEN_FOLLOW_WORKS = "notif_seen_follow_works"
        const val KEY_NOTIF_SEEN_SERIES_EPISODES = "notif_seen_series_episodes"
        const val KEY_NOTIF_SEEN_PIXIVISION = "notif_seen_pixivision"
        private const val MAX_HISTORY = 60
        private const val MAX_SEARCH_HISTORY = 40
        private const val MAX_DOWNLOAD_HISTORY = 200
        const val MIN_DOWNLOAD_CONCURRENCY = 1
        const val MAX_DOWNLOAD_CONCURRENCY = 5
        const val DEFAULT_DOWNLOAD_CONCURRENCY = 3
        val NOTIF_POLL_INTERVAL_OPTIONS = listOf(30, 60, 120, 240)
        const val DEFAULT_NOTIF_POLL_INTERVAL_MINUTES = 120
        private const val MIN_FONT = 13
        private const val MAX_FONT = 23
        private const val MIN_LINE_SPACING = 1.5f
        private const val MAX_LINE_SPACING = 2.4f
        private const val MIN_PARAGRAPH_SPACING = 6
        private const val MAX_PARAGRAPH_SPACING = 28
        private const val MIN_HORIZONTAL_MARGIN = 10
        private const val MAX_HORIZONTAL_MARGIN = 40
        private const val MIN_VERTICAL_MARGIN = 4
        private const val MAX_VERTICAL_MARGIN = 40

        /** Match Traditional Chinese and Japanese system locales automatically. */
        fun systemDefaultLanguage(locale: Locale = Locale.getDefault()): AppLanguage {
            if (locale.language == "ja") return AppLanguage.JAPANESE
            val isTraditional = locale.language == "zh" &&
                (locale.country == "HK" || locale.country == "TW" || locale.country == "MO")
            return if (isTraditional) AppLanguage.TRADITIONAL_CHINESE_HK else AppLanguage.SIMPLIFIED_CHINESE
        }
    }
}
