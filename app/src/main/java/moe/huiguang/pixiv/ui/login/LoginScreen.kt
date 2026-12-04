package moe.huiguang.pixiv.ui.login

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.dialog.LoadingDialog
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.TopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.net.PixivApi
import moe.huiguang.pixiv.data.store.AppLanguage
import moe.huiguang.pixiv.data.store.SettingsStore
import moe.huiguang.pixiv.ui.common.BackButton
import java.util.Locale

/**
 * Sign-in through Pixiv's own page.
 *
 * The app never sees the password: once the page has a session, the
 * `PHPSESSID` cookie is read from `CookieManager` and verified with
 * `/ajax/user/self` before it is persisted. An anonymous visitor also gets a
 * `PHPSESSID`, so the cookie alone proves nothing — that verification step is
 * the actual login test.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    api: PixivApi,
    settingsStore: SettingsStore,
    onBack: () -> Unit,
    onLoggedIn: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val context = LocalContext.current
    val resources = LocalResources.current
    val windowBackdrop = rememberCouiWindowBackdrop()
    val scope = rememberCoroutineScope()
    var verifying by remember { mutableStateOf(false) }
    var autoVerifying by remember { mutableStateOf(false) }
    var loginSucceeded by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var lastAutoCheckedUrl by remember { mutableStateOf<String?>(null) }

    val loginUrl = remember { buildLoginUrl(settingsStore.current.language) }
    val noCookie = stringResource(R.string.login_no_cookie)
    val noSession = stringResource(R.string.login_no_session)
    val verifyingText = stringResource(R.string.login_verifying)

    fun clearWebViewSession() {
        runCatching {
            webView?.apply {
                clearCache(true)
                clearHistory()
                clearFormData()
            }
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
            WebStorage.getInstance().deleteAllData()
        }
    }

    fun submit(silentIfGuest: Boolean = false) {
        if (verifying || autoVerifying || loginSucceeded) return
        val cookie = CookieManager.getInstance().getCookie(SITE)
        if (cookie.isNullOrBlank() || !cookie.contains("PHPSESSID")) {
            if (!silentIfGuest) {
                problem = noCookie
            }
            return
        }
        if (silentIfGuest) {
            autoVerifying = true
        } else {
            verifying = true
        }
        scope.launch {
            val userId = runCatching { api.currentUserId(cookie) }.getOrNull()
            autoVerifying = false
            verifying = false
            if (userId.isNullOrBlank()) {
                if (!silentIfGuest) {
                    problem = noSession
                }
            } else {
                loginSucceeded = true
                settingsStore.saveSession(cookie, userId)
                // Keep the verified cookie only in Keystore-encrypted app storage,
                // clearing any plaintext/SQLite copy held inside WebView.
                clearWebViewSession()
                onLoggedIn()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (loginSucceeded) {
                clearWebViewSession()
            } else {
                // Keep non-authenticated challenge/trust cookies across retries so
                // backing out and re-entering does not reset to a cold session.
                runCatching { CookieManager.getInstance().flush() }
            }
            runCatching {
                webView?.stopLoading()
                webView?.destroy()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { BasicText(text = stringResource(R.string.login_title), style = LocalCouiTextStyle.current) },
                navigationIcon = { BackButton(onClick = onBack) },
                actions = {
                    TopAppBarButton(onClick = { submit(silentIfGuest = false) }, text = true) {
                        Text(
                            text = stringResource(R.string.login_done),
                            kind = CouiTextKind.ItemTitle,
                        )
                    }
                },
            )
        },
    ) { padding ->
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            factory = { context ->
                WebView(context).apply {
                    layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    this.settings.javaScriptEnabled = true
                    this.settings.domStorageEnabled = true
                    @Suppress("DEPRECATION")
                    this.settings.databaseEnabled = true
                    this.settings.allowContentAccess = false
                    this.settings.allowFileAccess = false
                    this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    this.settings.safeBrowsingEnabled = true
                    this.settings.useWideViewPort = true
                    this.settings.loadWithOverviewMode = true
                    this.settings.userAgentString = sanitizeWebViewUserAgent(this.settings.userAgentString)
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: WebResourceRequest,
                        ): Boolean {
                            val allowed = isAllowedLoginUrl(request.url)
                            if (!allowed && request.isForMainFrame) {
                                Toast.makeText(
                                    context,
                                    resources.getString(R.string.login_blocked_url),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                            return !allowed
                        }

                        override fun onPageFinished(view: WebView, url: String?) {
                            webView = view
                            if (
                                !loginSucceeded &&
                                !verifying &&
                                !autoVerifying &&
                                url != lastAutoCheckedUrl &&
                                isPostLoginLandingUrl(url)
                            ) {
                                val cookie = CookieManager.getInstance().getCookie(SITE)
                                if (!cookie.isNullOrBlank() && cookie.contains("PHPSESSID=")) {
                                    lastAutoCheckedUrl = url
                                    submit(silentIfGuest = true)
                                }
                            }
                        }
                    }
                    loadUrl(loginUrl, mapOf("Referer" to "$SITE/"))
                }.also { webView = it }
            },
        )
    }

    val dialogMaterial = if (windowBackdrop != null) CouiDialogDefaults.material(dark) else null
    LoadingDialog(
        visible = verifying,
        message = verifyingText,
        material = dialogMaterial,
        backdrop = windowBackdrop,
    )

    Dialog(
        visible = problem != null,
        onDismissRequest = { problem = null },
        title = stringResource(R.string.login_failed_title),
        message = problem.orEmpty(),
        material = dialogMaterial,
        backdrop = windowBackdrop,
        confirmAction = CouiDialogAction(
            text = stringResource(R.string.action_ok),
            onClick = { problem = null },
        ),
    )
}

private const val SITE = "https://www.pixiv.net"

private val WEBVIEW_VERSION_TOKEN_REGEX = Regex("""\bVersion/\d+(?:\.\d+)?\s+""")

/**
 * Strips WebView-identifying `; wv` and `Version/x.y` markers while keeping the
 * underlying device, OS, and Chromium version intact so UA matches engine traits.
 */
internal fun sanitizeWebViewUserAgent(rawUa: String): String =
    rawUa
        .replace("; wv)", ")")
        .replace("; wv;", ";")
        .replace(WEBVIEW_VERSION_TOKEN_REGEX, "")
        .trim()

internal fun buildLoginUrl(
    language: AppLanguage,
    systemLocale: Locale = Locale.getDefault(),
): String {
    val resolved = if (language == AppLanguage.SYSTEM) {
        SettingsStore.systemDefaultLanguage(systemLocale)
    } else {
        language
    }
    val langParam = when (resolved) {
        AppLanguage.SIMPLIFIED_CHINESE -> "zh"
        AppLanguage.TRADITIONAL_CHINESE_HK -> "zh_tw"
        AppLanguage.JAPANESE -> "ja"
        AppLanguage.ENGLISH -> "en"
        AppLanguage.SYSTEM -> "zh"
    }
    return "https://accounts.pixiv.net/login?return_to=https%3A%2F%2Fwww.pixiv.net%2F&lang=$langParam&source=touch&view_type=page"
}

internal fun isAllowedLoginUrl(uri: Uri?): Boolean =
    isAllowedLoginHost(uri?.scheme, uri?.host)

internal fun isAllowedLoginHost(scheme: String?, rawHost: String?): Boolean {
    if (scheme?.lowercase() != "https") return false
    val host = rawHost?.lowercase()?.trimEnd('.') ?: return false
    if (host.isEmpty()) return false
    return host == "pixiv.net" || host.endsWith(".pixiv.net") ||
        host == "pixiv.org" || host.endsWith(".pixiv.org") ||
        host == "google.com" || host.endsWith(".google.com") ||
        host == "gstatic.com" || host.endsWith(".gstatic.com") ||
        host == "recaptcha.net" || host.endsWith(".recaptcha.net") ||
        host == "cloudflare.com" || host.endsWith(".cloudflare.com") ||
        host == "appleid.apple.com" || host == "idmsa.apple.com" ||
        host == "api.twitter.com" || host == "twitter.com" || host == "x.com"
}

/**
 * Detects redirects back onto main Pixiv pages after completing sign-in on
 * `accounts.pixiv.net` so we can verify the session without requiring an extra tap.
 */
internal fun isPostLoginLandingUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    if (uri.scheme?.lowercase() != "https") return false
    val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
    return host == "www.pixiv.net" || host == "pixiv.net" || host == "touch.pixiv.net"
}
