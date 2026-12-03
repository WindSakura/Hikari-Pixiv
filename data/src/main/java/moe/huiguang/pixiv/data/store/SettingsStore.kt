package moe.huiguang.pixiv.data.store

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import moe.huiguang.pixiv.data.media.DownloadFolderRule
import moe.huiguang.pixiv.data.media.DownloadHistoryRecord
import moe.huiguang.pixiv.data.model.HistoryEntry
import moe.huiguang.pixiv.data.net.Session
import moe.huiguang.pixiv.data.net.SessionHolder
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

/** Content warning badge types ordered by visual display priority: R18G > R18 > AI. */
enum class ContentBadgeKind {
    R18G,
    R18,
    AI,
}

/** Combined filtering & masking rules evaluated by feeds, cards, and detail screens. */
data class ContentFilter(
    val r18: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val r18g: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val ai: ContentFilterPolicy = ContentFilterPolicy.SHOW,
) {
    fun shouldHide(xRestrict: Int, aiType: Int): Boolean =
        (xRestrict == 2 && r18g == ContentFilterPolicy.FILTER) ||
            (xRestrict == 1 && r18 == ContentFilterPolicy.FILTER) ||
            (aiType == 2 && ai == ContentFilterPolicy.FILTER)

    fun shouldBlur(xRestrict: Int, aiType: Int): Boolean =
        (xRestrict == 2 && r18g == ContentFilterPolicy.BLUR) ||
            (xRestrict == 1 && r18 == ContentFilterPolicy.BLUR) ||
            (aiType == 2 && ai == ContentFilterPolicy.BLUR)

    /** Active warning badges sorted by priority: R-18G, then R-18, then AI. */
    fun activeBadges(xRestrict: Int, aiType: Int): List<ContentBadgeKind> = buildList {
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
    val r18Filter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val r18gFilter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val aiFilter: ContentFilterPolicy = ContentFilterPolicy.SHOW,
    val waterfallQuality: ImageQuality = ImageQuality.LOW,
    val listQuality: ImageQuality = ImageQuality.MEDIUM,
    val detailQuality: ImageQuality = ImageQuality.MEDIUM,
    val bottomBarScrollToTop: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val contourGlow: Boolean = true,
    val leftHanded: Boolean = false,
    val welcomeAccepted: Boolean = false,
    val history: List<HistoryEntry> = emptyList(),
    val favoriteTags: List<String> = emptyList(),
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
    val reader: ReaderStyle = ReaderStyle(),
) {
    val revealR18: Boolean get() = r18Filter == ContentFilterPolicy.SHOW
    val contentFilter: ContentFilter get() = ContentFilter(r18 = r18Filter, r18g = r18gFilter, ai = aiFilter)
}

/**
 * Persisted session, browsing preferences and lookup history.
 *
 * Only the **session cookie** is stored — never the account password, which is
 * typed straight into Pixiv's own page inside the login WebView.
 */
class SettingsStore(private val store: KeyValueStore) {

    private val _state = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    val current: SettingsState get() = _state.value

    init {
        SessionHolder.cookie = _state.value.session?.cookie
    }

    // --------------------------------------------------------------- session

    fun saveSession(cookie: String, userId: String) {
        store.putString(KEY_COOKIE, cookie)
        store.putString(KEY_USER_ID, userId)
        SessionHolder.cookie = cookie
        _state.value = _state.value.copy(session = Session(cookie, userId))
    }

    fun logout() {
        store.remove(KEY_COOKIE)
        store.remove(KEY_USER_ID)
        SessionHolder.cookie = null
        _state.value = _state.value.copy(session = null)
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
    fun toggleFavoriteTag(tag: String): Boolean {
        val normalized = tag.trim()
        if (normalized.isEmpty()) return false
        val currentList = _state.value.favoriteTags
        val alreadyFavorited = normalized in currentList
        val next = if (alreadyFavorited) {
            currentList.filterNot { it == normalized }
        } else {
            listOf(normalized) + currentList
        }
        if (next.isEmpty()) store.remove(KEY_FAVORITE_TAGS)
        else store.putString(KEY_FAVORITE_TAGS, encodeStringList(next))
        _state.value = _state.value.copy(favoriteTags = next)
        return !alreadyFavorited
    }

    private fun load(): SettingsState {
        val cookie = store.getString(KEY_COOKIE)
        val userId = store.getString(KEY_USER_ID)
        val session = if (!cookie.isNullOrBlank() && !userId.isNullOrBlank()) {
            Session(cookie, userId)
        } else {
            null
        }
        val legacyRevealR18 = store.getBoolean(KEY_REVEAL_R18, true)
        val legacyDefaultPolicy = if (legacyRevealR18) ContentFilterPolicy.SHOW else ContentFilterPolicy.BLUR
        val r18Filter = ContentFilterPolicy.fromKey(store.getString(KEY_R18_POLICY)) ?: legacyDefaultPolicy
        val r18gFilter = ContentFilterPolicy.fromKey(store.getString(KEY_R18G_POLICY)) ?: r18Filter
        val aiFilter = ContentFilterPolicy.fromKey(store.getString(KEY_AI_POLICY)) ?: ContentFilterPolicy.SHOW
        return SettingsState(
            session = session,
            r18Filter = r18Filter,
            r18gFilter = r18gFilter,
            aiFilter = aiFilter,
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
            leftHanded = store.getBoolean(KEY_LEFT_HANDED, false),
            welcomeAccepted = store.getBoolean(KEY_WELCOME_ACCEPTED, false),
            history = loadHistory(),
            favoriteTags = loadStringList(KEY_FAVORITE_TAGS),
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
        private const val KEY_USER_ID = "user_id"
        private const val KEY_REVEAL_R18 = "reveal_r18"
        private const val KEY_R18_POLICY = "r18_policy"
        private const val KEY_R18G_POLICY = "r18g_policy"
        private const val KEY_AI_POLICY = "ai_policy"
        private const val KEY_WATERFALL_QUALITY = "waterfall_quality"
        private const val KEY_LIST_QUALITY = "list_quality"
        private const val KEY_DETAIL_QUALITY = "detail_quality"
        private const val KEY_BOTTOM_BAR_SCROLL_TO_TOP = "bottom_bar_scroll_to_top"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_CONTOUR_GLOW = "contour_glow"
        private const val KEY_LEFT_HANDED = "left_handed"
        private const val KEY_WELCOME_ACCEPTED = "welcome_accepted"
        private const val KEY_HISTORY = "history"
        private const val KEY_FAVORITE_TAGS = "favorite_tags"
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
        private const val MAX_HISTORY = 60
        private const val MAX_DOWNLOAD_HISTORY = 200
        const val MIN_DOWNLOAD_CONCURRENCY = 1
        const val MAX_DOWNLOAD_CONCURRENCY = 5
        const val DEFAULT_DOWNLOAD_CONCURRENCY = 3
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
