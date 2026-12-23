/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.design.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.theme.CouiTheme
import moe.huiguang.pixiv.data.store.ContentBadgeKind

internal data class WorkTagChip(
    val label: String,
    val searchTag: String,
    val badgeKind: ContentBadgeKind? = null,
    val translatedLabel: String? = null,
)

/**
 * Prepends soft-tinted R-18G / R-18 / AI chips ahead of regular tags while
 * deduplicating any matching tag names already present in [tags].
 */
internal fun buildWorkTagChips(
    xRestrict: Int,
    aiType: Int,
    tags: List<String>,
    blockedTags: Collection<String> = emptyList(),
    tagTranslations: Map<String, String> = emptyMap(),
): List<WorkTagChip> {
    val normalizedBlocked = if (blockedTags.isEmpty()) {
        emptySet()
    } else {
        blockedTags.mapTo(HashSet(blockedTags.size)) { it.trim().lowercase() }
    }
    fun resolveBadgeKind(searchTag: String, defaultKind: ContentBadgeKind?): ContentBadgeKind? =
        if (normalizedBlocked.isNotEmpty() && searchTag.trim().lowercase() in normalizedBlocked) {
            ContentBadgeKind.BLOCKED
        } else {
            defaultKind
        }
    fun resolveTranslation(tag: String): String? =
        tagTranslations[tag]?.trim()?.takeIf { it.isNotEmpty() && !it.equals(tag, ignoreCase = true) }

    val leading = mutableListOf<WorkTagChip>()
    val consumed = HashSet<String>()
    if (xRestrict == 2) {
        leading += WorkTagChip(
            label = "R-18G",
            searchTag = "R-18G",
            badgeKind = resolveBadgeKind("R-18G", ContentBadgeKind.R18G),
        )
        consumed += "r-18g"
    } else if (xRestrict == 1) {
        leading += WorkTagChip(
            label = "R-18",
            searchTag = "R-18",
            badgeKind = resolveBadgeKind("R-18", ContentBadgeKind.R18),
        )
        consumed += "r-18"
    }
    if (aiType == 2) {
        val aiMatched = tags.firstOrNull {
            it.equals("AI生成", ignoreCase = true) ||
                it.equals("AI", ignoreCase = true) ||
                it.equals("AIイラスト", ignoreCase = true) ||
                it.equals("AI小説", ignoreCase = true)
        }
        val query = aiMatched ?: "AI生成"
        leading += WorkTagChip(
            label = query,
            searchTag = query,
            badgeKind = resolveBadgeKind(query, ContentBadgeKind.AI),
        )
        consumed += query.lowercase()
    }
    val remaining = tags.filterNot { it.lowercase() in consumed }
        .map { tag ->
            WorkTagChip(
                label = tag,
                searchTag = tag,
                badgeKind = resolveBadgeKind(tag, null),
                translatedLabel = resolveTranslation(tag),
            )
        }
    return leading + remaining
}

internal fun contentTagColors(kind: ContentBadgeKind, dark: Boolean): Pair<Color, Color> = when (kind) {
    ContentBadgeKind.R18G -> if (dark) Color(0xFF39274A) to Color(0xFFDABAF4) else Color(0xFFEDE2F6) to Color(0xFF5B2C83)
    ContentBadgeKind.R18 -> if (dark) Color(0xFF47272B) to Color(0xFFF0A8AE) else Color(0xFFF9E2E4) to Color(0xFF9F3139)
    ContentBadgeKind.AI -> if (dark) Color(0xFF1E393D) to Color(0xFF96D7DF) else Color(0xFFE0F2F4) to Color(0xFF1A6973)
    ContentBadgeKind.BLOCKED -> if (dark) Color(0xFF473019) to Color(0xFFF3B37A) else Color(0xFFFBEDE0) to Color(0xFF9E4F0E)
}

/**
 * 32dp tag pill used as a "tap to search" shortcut.
 *
 * COUI's `ChipTab` is a single-choice control, so tapping an already-selected
 * shortcut would not behave like an action button. Instead this renders via
 * [GlowChip] sampling the screen's full-bleed opaque [backdrop] sibling and
 * uses COUI's unselected `ChipTab` shadow preset (`chipTabShadow = !selected`)
 * so dense `FlowRow` pills keep floating material, contour glow, spotlight,
 * and press motion without overlapping diffuse shadows or clipped edges.
 */
@Composable
fun TagButton(
    text: String,
    onClick: () -> Unit,
    backdrop: CouiBackdrop,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    colored: Color? = null,
    textColor: Color? = null,
    secondaryText: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val translation = secondaryText?.takeIf { it.isNotBlank() && !it.equals(text, ignoreCase = true) }
    GlowChip(
        text = translation ?: text,
        supportingText = if (translation != null) text else null,
        onClick = onClick,
        onLongClick = onLongClick,
        backdrop = backdrop,
        dark = CouiTheme.isDark,
        modifier = modifier,
        selected = selected,
        chipTabShadow = !selected && colored == null,
        staticSurface = true,
        colored = colored,
        textColor = textColor,
    )
}
