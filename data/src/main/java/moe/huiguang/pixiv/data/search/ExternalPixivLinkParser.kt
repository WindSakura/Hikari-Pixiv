/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.search

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Target resolved from an external Pixiv URL or selected text outside the app. */
sealed interface ExternalPixivTarget {
    /** Illust / manga / ugoira (`kind = "illust"`) or novel (`kind = "novel"`). */
    data class Work(val kind: String, val id: String) : ExternalPixivTarget

    /** Author profile page (`/users/{id}`, `/u/{id}`, `/member.php?id={id}`). */
    data class User(val id: String) : ExternalPixivTarget

    /** Author bookmarks page (`/users/{id}/bookmarks/...`). */
    data class UserBookmarks(val id: String) : ExternalPixivTarget

    /** Novel series page (`/novel/series/{seriesId}`). */
    data class NovelSeries(val seriesId: String) : ExternalPixivTarget

    /** Illustration / manga series page (`/user/{uid}/series/{seriesId}`). */
    data class IllustSeries(val seriesId: String) : ExternalPixivTarget

    /** Tag works search (`/tags/{tag}/...`). */
    data class Tag(val tag: String) : ExternalPixivTarget

    /** Pixivision article (`pixivision.net/.../a/{id}`). */
    data class Pixivision(val id: String) : ExternalPixivTarget

    /** `pixiv.me/{handle}` short link whose final target requires redirect lookup. */
    data class ShortLink(val url: String) : ExternalPixivTarget
}

/** Result extracted from an OAuth2 redirect callback URI (`pixiv://account/login?...`). */
data class OAuthCallbackResult(
    val code: String?,
    val error: String?,
)

/**
 * Parses external HTTP/HTTPS Pixiv URLs (`ACTION_VIEW`) and arbitrary text
 * selections (`ACTION_PROCESS_TEXT`) into typed navigation targets.
 */
object ExternalPixivLinkParser {

    private val PIXIV_HOSTS = setOf("pixiv.net", "www.pixiv.net", "touch.pixiv.net")
    private val PIXIVISION_HOSTS = setOf("pixivision.net", "www.pixivision.net")
    private val PIXIV_ME_HOSTS = setOf("pixiv.me", "www.pixiv.me")

    private val LANG_PREFIX_REGEX = Regex("^[a-z]{2}(?:-[a-z]{2})?$")
    private val NUMERIC_ID_REGEX = Regex("^\\d{1,12}$")
    private val PID_EXPLICIT_REGEX =
        Regex("^(?:pid|pixiv\\s*id)\\s*[:：#]?\\s*(\\d{1,12})$", RegexOption.IGNORE_CASE)
    private val UID_EXPLICIT_REGEX =
        Regex("^(?:uid|user\\s*id|user_id|userid|画师|作者)\\s*[:：=#]?\\s*(\\d{1,12})$", RegexOption.IGNORE_CASE)

    private val URL_CANDIDATE_REGEX = Regex(
        """(?:https?://[^\s<>"'\]\[){}\u3000-\u303F\uFF01-\uFF60\uFFE0-\uFFEF]+|(?<![\w./@])(?:www\.|touch\.)?(?:pixiv\.net|pixiv\.me|pixivision\.net)/[^\s<>"'\]\[){}\u3000-\u303F\uFF01-\uFF60\uFFE0-\uFFEF]+)""",
        RegexOption.IGNORE_CASE,
    )

    private val SHORTHAND_REGEX = Regex(
        """(?:^|[\s:：(（「【\[、])(?:(?:www\.)?pixiv\.)?(artworks|illusts|i|novel/series|novel|users|user|u|author)/(\d{1,12})(?=$|[\s.,;:!?)）」】\]/#?。，；：！？、』》])""",
        RegexOption.IGNORE_CASE,
    )

    private val PARAM_SHORTHAND_REGEX = Regex(
        """(?:^|[\s:：(（「【\[?&、])(?:illust_id|member_illust\.php\?[^#\s]*?illust_id)=?(\d{1,12})(?=$|[\s.,;:!?)）」】\]&#。，；：！？、』》])""",
        RegexOption.IGNORE_CASE,
    )

    private val TRAILING_PUNCTUATION = charArrayOf(
        '.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '\'', '"',
        '。', '，', '；', '：', '！', '？', '）', '】', '」', '』', '、',
    )

    /** Parses a direct URL passed via `ACTION_VIEW` (`http`, `https`, or `pixiv` custom scheme). */
    fun parseUrl(raw: String?): ExternalPixivTarget? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.startsWith("pixiv://", ignoreCase = true)) {
            return parsePixivScheme(text)
        }
        return parseHttpUrl(text, jumpDepth = 0)
    }

    /**
     * Parses an OAuth2 login callback URI (`pixiv://account/login?code=...` or
     * `https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback?code=...`).
     * Returns `null` when [raw] is not an OAuth callback URL.
     */
    fun parseOAuthCallback(raw: String?): OAuthCallbackResult? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        val path = uri.path.orEmpty().trimEnd('/')
        val isPixivCallback = scheme == "pixiv" && host == "account" &&
            (path == "/login" || path.isEmpty())
        val isAppApiCallback = scheme == "https" && host == "app-api.pixiv.net" &&
            path == "/web/v1/users/auth/pixiv/callback"
        if (!isPixivCallback && !isAppApiCallback) return null

        val params = parseQueryParams(uri.rawQuery)
        val code = params["code"]?.trim()?.takeIf { it.isNotEmpty() }
        val error = (params["error_description"] ?: params["error"])?.trim()?.takeIf { it.isNotEmpty() }
        if (code == null && error == null) return null
        return OAuthCallbackResult(code = code, error = error)
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val rawKey = if (eq >= 0) pair.substring(0, eq) else pair
            val rawVal = if (eq >= 0) pair.substring(eq + 1) else ""
            val key = runCatching { URLDecoder.decode(rawKey, StandardCharsets.UTF_8.name()) }.getOrDefault(rawKey)
            val value = runCatching { URLDecoder.decode(rawVal, StandardCharsets.UTF_8.name()) }.getOrDefault(rawVal)
            if (key.isNotEmpty() && key !in result) {
                result[key] = value
            }
        }
        return result
    }

    /** Returns true when [raw] points to an official Pixiv or Pixivision landing page without a deep target. */
    fun isOfficialLandingUrl(raw: String?): Boolean {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (text.startsWith("pixiv://", ignoreCase = true)) return false
        val url = text.toHttpUrlOrNull() ?: return false
        val scheme = url.scheme.lowercase()
        if (scheme != "http" && scheme != "https") return false
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return false
        val host = url.host.lowercase().trimEnd('.')
        return host in PIXIV_HOSTS || host in PIXIVISION_HOSTS
    }

    /**
     * Parses arbitrary selected text from `ACTION_PROCESS_TEXT`.
     * Extracts embedded Pixiv URLs, shorthands (`artworks/123`, `users/456`),
     * explicit `PID: 123456` markers, or bare numeric IDs.
     */
    fun parseSelection(raw: String?): ExternalPixivTarget? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= 4096 } ?: return null

        // 1. Direct URL or URL embedded inside a sentence / share blurb.
        for (match in URL_CANDIDATE_REGEX.findAll(text)) {
            val cleaned = cleanUrlCandidate(match.value) ?: continue
            val normalized = if (cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true)
            ) {
                cleaned
            } else {
                "https://$cleaned"
            }
            parseUrl(normalized)?.let { return it }
            val asciiPrefix = cleanUrlCandidate(normalized.takeWhile { it.code in 0x21..0x7E })
            if (asciiPrefix != null && asciiPrefix != normalized) {
                parseUrl(asciiPrefix)?.let { return it }
            }
        }

        // 2. Path shorthands such as `artworks/123456` or `novel/series/999`.
        SHORTHAND_REGEX.find(text)?.let { match ->
            val kind = match.groupValues[1].lowercase()
            val id = match.groupValues[2]
            when (kind) {
                "artworks", "illusts", "i" -> return ExternalPixivTarget.Work("illust", id)
                "novel" -> return ExternalPixivTarget.Work("novel", id)
                "novel/series" -> return ExternalPixivTarget.NovelSeries(id)
                "users", "user", "u", "author" -> return ExternalPixivTarget.User(id)
            }
        }

        // 3. `illust_id=12345` snippet.
        PARAM_SHORTHAND_REGEX.find(text)?.let { match ->
            return ExternalPixivTarget.Work("illust", match.groupValues[1])
        }

        // 4. Whole-selection `PID: 12345` or bare numeric Pixiv ID.
        if (NUMERIC_ID_REGEX.matches(text)) {
            return ExternalPixivTarget.Work("illust", text)
        }
        PID_EXPLICIT_REGEX.matchEntire(text)?.let { match ->
            return ExternalPixivTarget.Work("illust", match.groupValues[1])
        }
        UID_EXPLICIT_REGEX.matchEntire(text)?.let { match ->
            return ExternalPixivTarget.User(match.groupValues[1])
        }

        return null
    }

    private fun parseHttpUrl(raw: String, jumpDepth: Int): ExternalPixivTarget? {
        val url = raw.toHttpUrlOrNull() ?: return null
        val scheme = url.scheme.lowercase()
        if (scheme != "http" && scheme != "https") return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null

        val host = url.host.lowercase().trimEnd('.')
        val rawSegments = url.pathSegments.filter { it.isNotEmpty() }

        // Unwrap Pixiv outbound redirect wrapper (`/jump.php?url=...` or `/jump.php?https://...`).
        if (host in PIXIV_HOSTS) {
            val jumpSegments = stripOptionalLanguagePrefix(rawSegments)
            if (jumpSegments.firstOrNull()?.equals("jump.php", ignoreCase = true) == true) {
                if (jumpDepth >= 2) return null
                val unwrapped = extractJumpTarget(url) ?: return null
                return parseHttpUrl(unwrapped, jumpDepth = jumpDepth + 1)
            }
            return parsePixivHost(url, rawSegments)
        }

        if (host in PIXIV_ME_HOSTS) {
            val handle = rawSegments.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            // Rebuild safely as canonical https://pixiv.me/<encoded-handle>
            val encoded = url.encodedPathSegments.firstOrNull()?.takeIf { it.isNotEmpty() } ?: handle
            return ExternalPixivTarget.ShortLink("https://pixiv.me/$encoded")
        }

        if (host in PIXIVISION_HOSTS) {
            val segments = stripOptionalLanguagePrefix(rawSegments)
            if (segments.size >= 2 && segments[0].equals("a", ignoreCase = true)) {
                val id = segments[1]
                if (NUMERIC_ID_REGEX.matches(id)) {
                    return ExternalPixivTarget.Pixivision(id)
                }
            }
            return null
        }

        return null
    }

    private fun parsePixivScheme(raw: String): ExternalPixivTarget? {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals("pixiv", ignoreCase = true)) return null
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return null
        val segments = uri.path.orEmpty()
            .split('/')
            .filter { it.isNotEmpty() }
            .map { seg -> runCatching { URLDecoder.decode(seg, StandardCharsets.UTF_8.name()) }.getOrDefault(seg) }
        return when (host) {
            "illust", "illusts", "artworks", "i", "manga" -> when {
                segments.firstOrNull()?.equals("series", ignoreCase = true) == true -> {
                    val seriesId = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                    ExternalPixivTarget.IllustSeries(seriesId)
                }

                else -> {
                    val id = segments.firstOrNull()?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                    ExternalPixivTarget.Work("illust", id)
                }
            }

            "novels", "novel", "n" -> when {
                segments.firstOrNull()?.equals("series", ignoreCase = true) == true -> {
                    val seriesId = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                    ExternalPixivTarget.NovelSeries(seriesId)
                }

                else -> {
                    val id = segments.firstOrNull()?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                    ExternalPixivTarget.Work("novel", id)
                }
            }

            "users", "user", "u", "author" -> {
                val uid = segments.firstOrNull()?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                when {
                    segments.getOrNull(1)?.equals("bookmarks", ignoreCase = true) == true ->
                        ExternalPixivTarget.UserBookmarks(uid)
                    segments.getOrNull(1)?.equals("series", ignoreCase = true) == true -> {
                        val seriesId = segments.getOrNull(2)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                        ExternalPixivTarget.IllustSeries(seriesId)
                    }
                    else -> ExternalPixivTarget.User(uid)
                }
            }

            "tags" -> {
                val tag = segments.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                ExternalPixivTarget.Tag(tag)
            }

            "pixivision" -> {
                val id = segments.firstOrNull()?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                ExternalPixivTarget.Pixivision(id)
            }

            else -> null
        }
    }

    private fun parsePixivHost(url: HttpUrl, rawSegments: List<String>): ExternalPixivTarget? {
        val segments = stripOptionalLanguagePrefix(rawSegments)
        if (segments.isEmpty()) return null

        val first = segments[0].lowercase()
        return when (first) {
            "artworks", "illusts", "i" -> {
                val id = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                ExternalPixivTarget.Work("illust", id)
            }

            "n" -> {
                val id = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                ExternalPixivTarget.Work("novel", id)
            }

            "member_illust.php" -> {
                val id = url.queryParameter("illust_id")?.trim()?.takeIf(NUMERIC_ID_REGEX::matches)
                    ?: return null
                ExternalPixivTarget.Work("illust", id)
            }

            "novel" -> when {
                segments.getOrNull(1)?.equals("series", ignoreCase = true) == true -> {
                    val seriesId = segments.getOrNull(2)?.takeIf(NUMERIC_ID_REGEX::matches)
                        ?: return null
                    ExternalPixivTarget.NovelSeries(seriesId)
                }

                segments.getOrNull(1)?.equals("show.php", ignoreCase = true) == true -> {
                    val id = url.queryParameter("id")?.trim()?.takeIf(NUMERIC_ID_REGEX::matches)
                        ?: return null
                    ExternalPixivTarget.Work("novel", id)
                }

                else -> {
                    val id = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                    ExternalPixivTarget.Work("novel", id)
                }
            }

            "users" -> {
                val uid = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                if (segments.getOrNull(2)?.equals("bookmarks", ignoreCase = true) == true) {
                    ExternalPixivTarget.UserBookmarks(uid)
                } else {
                    ExternalPixivTarget.User(uid)
                }
            }

            "user" -> {
                val uid = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                when {
                    segments.getOrNull(2)?.equals("series", ignoreCase = true) == true -> {
                        val seriesId = segments.getOrNull(3)?.takeIf(NUMERIC_ID_REGEX::matches)
                            ?: return null
                        ExternalPixivTarget.IllustSeries(seriesId)
                    }

                    segments.getOrNull(2)?.equals("bookmarks", ignoreCase = true) == true -> {
                        ExternalPixivTarget.UserBookmarks(uid)
                    }

                    else -> ExternalPixivTarget.User(uid)
                }
            }

            "u" -> {
                val uid = segments.getOrNull(1)?.takeIf(NUMERIC_ID_REGEX::matches) ?: return null
                ExternalPixivTarget.User(uid)
            }

            "member.php" -> {
                val uid = url.queryParameter("id")?.trim()?.takeIf(NUMERIC_ID_REGEX::matches)
                    ?: return null
                ExternalPixivTarget.User(uid)
            }

            "bookmark.php" -> {
                val id = url.queryParameter("id")?.trim()?.takeIf(NUMERIC_ID_REGEX::matches)
                val illustId = url.queryParameter("illust_id")?.trim()?.takeIf(NUMERIC_ID_REGEX::matches)
                when {
                    illustId != null -> ExternalPixivTarget.Work("illust", illustId)
                    id != null -> ExternalPixivTarget.UserBookmarks(id)
                    else -> null
                }
            }

            "tags" -> {
                val tag = segments.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                ExternalPixivTarget.Tag(tag)
            }

            else -> null
        }
    }

    private fun stripOptionalLanguagePrefix(segments: List<String>): List<String> {
        if (segments.size < 2) return segments
        val head = segments[0].lowercase()
        val next = segments[1].lowercase()
        val isKnownRoute = next in setOf(
            "artworks", "illusts", "i", "novel", "n", "users", "user", "u", "tags", "jump.php", "a",
        )
        return if (isKnownRoute && LANG_PREFIX_REGEX.matches(head)) {
            segments.drop(1)
        } else {
            segments
        }
    }

    private fun extractJumpTarget(url: HttpUrl): String? {
        val byParam = url.queryParameter("url")?.trim()?.takeIf { it.isNotEmpty() }
        if (byParam != null) return byParam

        val rawQuery = url.encodedQuery ?: return null
        val decoded = runCatching {
            URLDecoder.decode(rawQuery, StandardCharsets.UTF_8.name())
        }.getOrNull()?.trim() ?: return null
        return decoded.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        }
    }

    private fun cleanUrlCandidate(candidate: String): String? {
        var s = candidate.trim()
        while (s.isNotEmpty() && s.last() in TRAILING_PUNCTUATION) {
            s = s.dropLast(1)
        }
        return s.takeIf { it.isNotEmpty() }
    }
}
