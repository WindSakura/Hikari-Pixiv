package moe.huiguang.pixiv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiColor
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.net.TranslationConfig
import moe.huiguang.pixiv.data.net.TranslationScope
import moe.huiguang.pixiv.data.net.TranslationService
import moe.huiguang.pixiv.data.net.TranslationTargetLanguage
import moe.huiguang.pixiv.design.components.GlowChip

@Stable
internal class InlineTranslationController(
    private val sourceText: String,
    private val service: TranslationService?,
    private val config: TranslationConfig?,
    private val appLocaleTag: String,
    private val scope: CoroutineScope,
    ignoredTokens: Set<String> = emptySet(),
    translationScope: TranslationScope = TranslationScope.CAPTION,
) {
    private val effectiveConfig: TranslationConfig? = config?.forScope(translationScope)

    val resolvedTargetCode: String = TranslationTargetLanguage.resolveGoogleCode(
        target = effectiveConfig?.targetLanguage ?: TranslationTargetLanguage.FOLLOW_APP,
        appLocaleTag = appLocaleTag,
    )

    val needsTranslation: Boolean =
        service != null &&
            effectiveConfig?.isEnabled == true &&
            sourceText.isNotBlank() &&
            TranslationService.needsTranslation(sourceText, resolvedTargetCode, ignoredTokens)

    var loading by mutableStateOf(false)
        private set
    var translatedText by mutableStateOf<String?>(null)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set
    var showingTranslated by mutableStateOf(false)
        private set

    private var job: Job? = null
    private var autoTriggered = false

    val available: Boolean
        get() = needsTranslation

    val isAutoTranslate: Boolean
        get() = effectiveConfig?.isAutoTranslateReady == true

    fun triggerAutoTranslateIfNeeded() {
        if (autoTriggered || !available || effectiveConfig?.isAutoTranslateReady != true || loading || translatedText != null) {
            return
        }
        autoTriggered = true
        runTranslate()
    }

    fun toggle() {
        if (!available || loading) return
        if (translatedText != null) {
            showingTranslated = !showingTranslated
            return
        }
        runTranslate()
    }

    private fun runTranslate() {
        val svc = service ?: return
        val cfg = effectiveConfig ?: return
        if (!cfg.isEnabled || sourceText.isBlank() || loading) return
        loading = true
        errorMessage = null
        job?.cancel()
        job = scope.launch {
            try {
                val result = svc.translate(
                    text = sourceText,
                    config = cfg,
                    appLocaleTag = appLocaleTag,
                )
                translatedText = result.translatedText
                showingTranslated = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                errorMessage = e.message?.takeIf { it.isNotBlank() } ?: "Error"
            } finally {
                loading = false
            }
        }
    }
}

@Composable
internal fun rememberInlineTranslation(
    sourceText: String,
    service: TranslationService?,
    config: TranslationConfig?,
    ignoredTokens: Set<String> = emptySet(),
    translationScope: TranslationScope = TranslationScope.CAPTION,
): InlineTranslationController {
    val scope = rememberCoroutineScope()
    val localeTag = LocalLocale.current.platformLocale.toLanguageTag()
    val controller = remember(sourceText, service, config, localeTag, ignoredTokens, translationScope) {
        InlineTranslationController(
            sourceText = sourceText,
            service = service,
            config = config,
            appLocaleTag = localeTag,
            scope = scope,
            ignoredTokens = ignoredTokens,
            translationScope = translationScope,
        )
    }
    LaunchedEffect(controller, config?.isAutoTranslateReady) {
        if (config?.isAutoTranslateReady == true && controller.available) {
            controller.triggerAutoTranslateIfNeeded()
        }
    }
    return controller
}

@Composable
internal fun rememberTranslatedNovelTitle(
    title: String,
    service: TranslationService?,
    config: TranslationConfig?,
): String {
    val localeTag = LocalLocale.current.platformLocale.toLanguageTag()
    val titleConfig = remember(config) { config?.forScope(TranslationScope.TITLE) }
    val targetCode = remember(titleConfig?.targetLanguage, localeTag) {
        TranslationTargetLanguage.resolveGoogleCode(
            target = titleConfig?.targetLanguage ?: TranslationTargetLanguage.FOLLOW_APP,
            appLocaleTag = localeTag,
        )
    }
    val shouldRun =
        service != null &&
            config?.shouldTranslateNovelTitle == true &&
            titleConfig?.isEnabled == true &&
            title.isNotBlank() &&
            TranslationService.needsTranslation(title, targetCode)
    var translated by remember(title, service, titleConfig, localeTag, shouldRun) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(title, service, titleConfig, localeTag, shouldRun) {
        if (!shouldRun || service == null || titleConfig == null) return@LaunchedEffect
        val result = runCatching {
            service.translate(
                text = title,
                config = titleConfig,
                appLocaleTag = localeTag,
                useCache = true,
            ).translatedText
        }.getOrNull()
        if (!result.isNullOrBlank()) {
            translated = result
        }
    }
    return if (shouldRun && !translated.isNullOrBlank()) translated.orEmpty() else title
}

@Composable
internal fun translationActionLabel(controller: InlineTranslationController): String = when {
    controller.loading -> stringResource(R.string.translation_loading)
    controller.showingTranslated -> stringResource(R.string.translation_show_original)
    controller.errorMessage != null -> stringResource(R.string.translation_retry)
    else -> stringResource(R.string.translation_action)
}

@Composable
internal fun resolvedTranslationTargetLabel(targetCode: String): String = when (targetCode.trim().lowercase()) {
    "zh-tw" -> stringResource(R.string.settings_language_hk)
    "en" -> stringResource(R.string.settings_language_en)
    "ja" -> stringResource(R.string.settings_language_ja)
    else -> stringResource(R.string.settings_language_zh)
}

@Composable
internal fun TranslationPillButton(
    controller: InlineTranslationController,
    containerColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    if (!controller.available) return
    val dark = CouiTheme.isDark
    val interaction = remember { MutableInteractionSource() }
    val label = translationActionLabel(controller)
    Box(
        modifier = modifier
            .clip(CouiCapsuleShape)
            .background(containerColor)
            .couiButtonFeedback(dark, interaction, enabled = !controller.loading)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !controller.loading,
                role = Role.Button,
                onClick = controller::toggle,
            )
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            kind = CouiTextKind.GroupFooter,
            color = textColor,
            maxLines = 1,
        )
    }
}

@Composable
internal fun TranslatedStatusNote(
    controller: InlineTranslationController,
    summaryColor: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start,
) {
    val targetLabel = resolvedTranslationTargetLabel(controller.resolvedTargetCode)
    Text(
        text = stringResource(R.string.translation_translated_to, targetLabel),
        kind = CouiTextKind.GroupFooter,
        color = summaryColor,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clip(CouiCapsuleShape)
            .clickable(role = Role.Button, onClick = controller::toggle)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
internal fun TranslationGlowChip(
    controller: InlineTranslationController,
    backdrop: CouiBackdrop,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    // Use CouiFabDefaults-compatible neutral gray accent with default white text (textColor = null)
    // so GlowChip omits the secondary contour border and matches the Expand chip's blur, sheen,
    // backdrop sampling, and caustic shadow parity exactly.
    GlowChip(
        text = translationActionLabel(controller),
        selected = false,
        colored = if (dark) Color(0xFF666666) else CouiColor.Day.GRAY,
        onClick = { if (!controller.loading) controller.toggle() },
        backdrop = backdrop,
        dark = dark,
        modifier = modifier,
    )
}
