/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.net

/**
 * A signed-in Pixiv account backed by either OAuth2 tokens (`app-api.pixiv.net`)
 * or a legacy web `PHPSESSID` cookie.
 */
data class Session(
    val cookie: String = "",
    val userId: String,
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMillis: Long = 0L,
) {
    val isOAuth: Boolean
        get() = accessToken.isNotBlank() || refreshToken.isNotBlank()

    val hasCookie: Boolean
        get() = cookie.isNotBlank()
}

/**
 * Persisted account entry supporting multi-account switching, account metadata
 * display, and Refresh Token export. Passwords are never stored.
 */
data class StoredAccount(
    val userId: String,
    val cookie: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtMillis: Long = 0L,
    val name: String = "",
    val account: String = "",
    val mailAddress: String = "",
    val avatarUrl: String = "",
    val backgroundUrl: String = "",
    val isPremium: Boolean = false,
    val xRestrict: Int = 0,
    val isMailAuthorized: Boolean = false,
    val metadataSynced: Boolean = false,
) {
    val isOAuth: Boolean
        get() = accessToken.isNotBlank() || refreshToken.isNotBlank()

    val hasCookie: Boolean
        get() = cookie.isNotBlank()

    val canExportToken: Boolean
        get() = refreshToken.isNotBlank()

    fun toSession(): Session = Session(
        cookie = cookie,
        userId = userId,
        accessToken = accessToken,
        refreshToken = refreshToken,
        expiresAtMillis = expiresAtMillis,
    )

    fun maskedMailAddress(): String = maskEmailAddress(mailAddress)
}

/**
 * Masks the local-part of [email] (e.g. `alice@example.com` -> `*****@example.com`)
 * so account summaries avoid exposing the raw address on screen.
 */
fun maskEmailAddress(email: String): String {
    val trimmed = email.trim()
    if (trimmed.isEmpty()) return ""
    val at = trimmed.indexOf('@')
    if (at <= 0 || at >= trimmed.lastIndex) {
        return "*".repeat(trimmed.length.coerceAtMost(8))
    }
    val localLen = at.coerceIn(3, 12)
    return "*".repeat(localLen) + trimmed.substring(at)
}

/**
 * Returns a redacted preview of a sensitive token (e.g. `abcd••••••••wxyz`) for
 * confirmation dialogs without revealing the full secret by default.
 */
fun maskTokenPreview(token: String): String {
    val trimmed = token.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.length <= 10) return "•".repeat(trimmed.length)
    return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
}

/**
 * Shared in-process credential state read by [PixivApi]'s interceptor and OAuth
 * refresh coordinator.
 *
 * Deliberately Android-free so the network layer needs no `Context`, and so it
 * can be exercised on a plain JVM.
 */
object SessionHolder {
    @Volatile
    var cookie: String? = null

    @Volatile
    var accessToken: String? = null

    @Volatile
    var refreshToken: String? = null

    @Volatile
    var expiresAtMillis: Long = 0L

    @Volatile
    var userId: String? = null

    @Volatile
    var onTokensRefreshed: ((accessToken: String, refreshToken: String, expiresAtMillis: Long, userId: String) -> Unit)? = null

    @Volatile
    var onOAuthTokenResponse: ((OAuthTokenResponse) -> Unit)? = null

    @Volatile
    var onOAuthInvalidated: (() -> Unit)? = null
}

/**
 * Deduplicates a raw `Cookie` header string by cookie name so an earlier
 * anonymous `PHPSESSID` never shadows the signed-in `PHPSESSID` (`<uid>_...`).
 */
fun normalizeCookieHeader(raw: String): String {
    if (raw.isBlank()) return ""
    val ordered = LinkedHashMap<String, String>()
    var loggedInPhpSessId: String? = null
    for (part in raw.split(';')) {
        val trimmed = part.trim()
        val eq = trimmed.indexOf('=')
        if (eq <= 0) continue
        val name = trimmed.substring(0, eq).trim()
        val value = trimmed.substring(eq + 1).trim()
        if (name == "PHPSESSID" && value.contains('_')) {
            loggedInPhpSessId = value
        }
        ordered[name] = value
    }
    if (loggedInPhpSessId != null) {
        ordered["PHPSESSID"] = loggedInPhpSessId
    }
    return ordered.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
