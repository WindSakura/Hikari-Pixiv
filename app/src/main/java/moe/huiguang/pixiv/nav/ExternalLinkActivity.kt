package moe.huiguang.pixiv.nav

import android.app.TaskStackBuilder
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.itos.coui.dialog.LoadingDialog
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import moe.huiguang.pixiv.App
import moe.huiguang.pixiv.MainActivity
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.search.ExternalPixivLinkParser
import moe.huiguang.pixiv.data.search.ExternalPixivTarget
import moe.huiguang.pixiv.data.store.ThemeMode
import moe.huiguang.pixiv.design.HikariTheme

/**
 * Entry point for external Pixiv URL clicks (`ACTION_VIEW`) and text selections
 * (`ACTION_PROCESS_TEXT`, "用绘光打开").
 *
 * Resolves direct targets synchronously before setting any Compose tree; only mounts
 * a translucent COUI [LoadingDialog] when resolving `pixiv.me` redirect short links.
 */
class ExternalLinkActivity : ComponentActivity() {

    private var resolving by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        val container = (application as App).container
        val settingsState = container.settings.state.value
        val action = incoming?.action
        if ((action == Intent.ACTION_PROCESS_TEXT && !settingsState.processTextEnabled) ||
            (action == Intent.ACTION_VIEW && !settingsState.externalAppLinksEnabled)
        ) {
            finish()
            return
        }
        if (!settingsState.welcomeAccepted) {
            Toast.makeText(
                this,
                getString(R.string.external_link_need_onboarding),
                Toast.LENGTH_SHORT,
            ).show()
            val main = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            startActivity(main)
            finish()
            return
        }

        val target = parseIncomingIntent(incoming)
        if (target == null) {
            if (incoming?.action == Intent.ACTION_VIEW &&
                ExternalPixivLinkParser.isOfficialLandingUrl(incoming.dataString)
            ) {
                val main = Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                startActivity(main)
                finish()
                return
            }
            Toast.makeText(
                this,
                getString(R.string.external_link_unsupported),
                Toast.LENGTH_SHORT,
            ).show()
            finish()
            return
        }

        if (target is ExternalPixivTarget.ShortLink) {
            resolveShortLink(target.url)
            return
        }

        val route = target.toRoute()
        if (route == null) {
            Toast.makeText(
                this,
                getString(R.string.external_link_unsupported),
                Toast.LENGTH_SHORT,
            ).show()
            finish()
            return
        }

        openResolvedRoute(route)
    }

    private fun parseIncomingIntent(incoming: Intent?): ExternalPixivTarget? {
        if (incoming == null) return null
        return when (incoming.action) {
            Intent.ACTION_VIEW -> {
                ExternalPixivLinkParser.parseUrl(incoming.dataString)
            }

            Intent.ACTION_PROCESS_TEXT -> {
                val selected = incoming.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
                    ?: incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                ExternalPixivLinkParser.parseSelection(selected)
            }

            else -> null
        }
    }

    private fun resolveShortLink(shortUrl: String) {
        val container = (application as App).container
        resolving = true
        setContent {
            val state by container.settings.state.collectAsState()
            val dark = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            HikariTheme(darkTheme = dark, contourGlow = state.contourGlow) {
                LoadingDialog(
                    visible = resolving,
                    message = stringResource(R.string.external_link_resolving),
                    onDismissRequest = {
                        resolving = false
                        finish()
                    },
                    dismissOnClickOutside = true,
                )
            }
        }

        lifecycleScope.launch {
            val resolvedUrl = runCatching {
                withTimeoutOrNull(SHORT_LINK_TIMEOUT_MS) {
                    container.api.resolvePixivShortUrl(shortUrl)
                }
            }.getOrNull()

            if (isFinishing || isDestroyed || !resolving) return@launch
            resolving = false

            val resolvedTarget = resolvedUrl?.let(ExternalPixivLinkParser::parseUrl)
            val route = resolvedTarget?.toRoute()
            if (route == null) {
                Toast.makeText(
                    this@ExternalLinkActivity,
                    getString(R.string.external_link_short_failed),
                    Toast.LENGTH_SHORT,
                ).show()
                finish()
            } else {
                openResolvedRoute(route)
            }
        }
    }

    private fun openResolvedRoute(route: Route) {
        val mainIntent = Intent(this, MainActivity::class.java)
        val pageIntent = PageActivity.intent(this, route)
        TaskStackBuilder.create(this)
            .addNextIntent(mainIntent)
            .addNextIntent(pageIntent)
            .startActivities()
        finish()
    }

    private fun ExternalPixivTarget.toRoute(): Route? = when (this) {
        is ExternalPixivTarget.Work -> Route.Detail(kind, id)
        is ExternalPixivTarget.User -> Route.Author(id)
        is ExternalPixivTarget.UserBookmarks -> Route.UserBookmarks(id)
        is ExternalPixivTarget.NovelSeries -> Route.Series("novel", seriesId, "")
        is ExternalPixivTarget.Tag -> Route.SearchResults(tag, "tag")
        is ExternalPixivTarget.Pixivision -> Route.Pixivision(id)
        is ExternalPixivTarget.ShortLink -> null
    }

    companion object {
        private const val SHORT_LINK_TIMEOUT_MS = 10_000L
    }
}
