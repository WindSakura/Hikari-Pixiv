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
