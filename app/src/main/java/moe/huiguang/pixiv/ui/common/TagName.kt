/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.ui.common

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import moe.huiguang.pixiv.R
import moe.huiguang.pixiv.data.model.TagMetadata
import moe.huiguang.pixiv.data.net.TranslationConfig
import moe.huiguang.pixiv.data.net.TranslationScope
import moe.huiguang.pixiv.data.net.TranslationService
import moe.huiguang.pixiv.data.net.TranslationTargetLanguage
import moe.huiguang.pixiv.data.net.platformName

internal class TagName(
    val text: String?,
    val controller: InlineTranslationController,
    val editModifier: Modifier,
)

@Composable
internal fun rememberTagName(
    tag: String,
    metadata: TagMetadata?,
    loading: Boolean,
    service: TranslationService?,
    config: TranslationConfig?,
    initialTranslation: String? = null,
): TagName {
    val target = TranslationTargetLanguage.resolveGoogleCode(
        config?.targetLanguage ?: TranslationTargetLanguage.FOLLOW_APP,
        LocalLocale.current.platformLocale.toLanguageTag(),
    )
    val edits = service?.tagEdits
    val revision = edits?.revision?.collectAsState()?.value
    val saved = remember(edits, revision, tag, target) { edits?.get(tag, target) }
    val platform = saved ?: metadata?.platformName(target)
    val controller = rememberInlineTranslation(
        sourceText = if (loading || platform != null) "" else tag,
        service = service,
        config = config,
        translationScope = TranslationScope.TAG,
        isTagName = true,
    )
    val displayed = platform ?: controller.translatedText?.takeIf { controller.showingTranslated }
        ?: initialTranslation ?: metadata?.englishName
    val text = displayed?.trim()?.takeIf { it.isNotEmpty() && !it.equals(tag, true) }
    if (service == null || tag.isBlank()) return TagName(text, controller, Modifier)
    var editing by remember(tag, target) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.tag_edit_name)
    TagNameEditor(
        visible = editing,
        tag = tag,
        target = target,
        currentName = text.orEmpty(),
        edited = saved != null,
        service = service,
        config = config?.forScope(TranslationScope.TAG),
        abstract = metadata?.pixpediaAbstract.orEmpty(),
    ) { editing = false }
    val edit = Modifier
        .semantics { onLongClick(label) { editing = true; true } }
        .pointerInput(tag, target) {
            detectTapGestures(onLongPress = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                editing = true
            })
        }
    return TagName(text, controller, edit)
}

@Composable
internal fun rememberEditedTagNames(
    tags: List<String>,
    service: TranslationService?,
    config: TranslationConfig,
): Map<String, String> {
    val edits = service?.tagEdits ?: return emptyMap()
    val revision by edits.revision.collectAsState()
    val target = TranslationTargetLanguage.resolveGoogleCode(config.targetLanguage, LocalLocale.current.platformLocale.toLanguageTag())
    return remember(tags, edits, revision, target) {
        buildMap { tags.forEach { tag -> edits.get(tag, target)?.let { put(tag, it) } } }
    }
}
