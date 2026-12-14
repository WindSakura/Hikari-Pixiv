package moe.huiguang.pixiv.data.search

/**
 * Represents one tag term in a composite Pixiv tag expression.
 */
data class SearchTagToken(
    val tag: String,
    val excluded: Boolean = false,
    val anyOf: Boolean = false,
) {
    fun nextCondition() = when {
        excluded -> SearchTagToken(tag, anyOf = true)
        anyOf -> SearchTagToken(tag)
        else -> SearchTagToken(tag, excluded = true)
    }

    fun label(tagScope: Boolean): String {
        val prefix = when {
            excluded -> "-"
            anyOf -> "~"
            else -> ""
        }
        return prefix + (if (tagScope) "#" else "") + tag
    }
}

/**
 * Partial trailing word currently being typed for tag autocomplete.
 */
data class AutocompleteTarget(
    val token: String,
    val prefixExcluded: Boolean = false,
)

/**
 * Pure parser and formatter for Pixiv multi-tag & exclusion expressions
 * (e.g. `"東方Project 博麗霊夢"`, `"初音ミク -AI"`, `"東方 -R-18"`).
 */
object MultiTagQuery {

    private val whitespace = Regex("\\s+")

    /**
     * Returns true when [raw] represents a multi-tag, exclusion (`-tag`),
     * or boolean expression (`OR` / parens) rather than one single exact tag.
     */
    fun isCompoundTagQuery(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return false
        val parts = text.split(whitespace).filter { it.isNotEmpty() }
        if (parts.size > 1) return true
        val single = parts.first()
        return single.startsWith("-") || single.startsWith("~#")
    }

    /**
     * Extracts individual [SearchTagToken]s from [raw], normalizing optional leading `#`,
     * preserving first-seen order and deduplicating case-insensitively on tag name.
     */
    fun parseTokens(raw: String?): List<SearchTagToken> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return emptyList()
        val result = ArrayList<SearchTagToken>()
        val seenIndex = HashMap<String, Int>()
        val parts = text.split(whitespace)
        for ((index, segment) in parts.withIndex()) {
            if (segment.isEmpty()) continue
            if (segment == "OR" || segment == "(" || segment == ")" || segment == "-") continue
            val afterOr = parts.getOrNull(index - 1) == "OR"
            val beforeOr = parts.getOrNull(index + 1) == "OR"
            // Only strip the group delimiter, preserving parentheses in tags like name(series).
            val term = if (afterOr || beforeOr) {
                val balance = segment.count { it == '(' } - segment.count { it == ')' }
                when {
                    beforeOr && balance > 0 -> segment.removePrefix("(")
                    afterOr && balance < 0 -> segment.removeSuffix(")")
                    else -> segment
                }
            } else segment
            val excluded = term.startsWith("-")
            val anyOf = !excluded && (term.startsWith("~#") || afterOr || beforeOr)
            val tag = term.removePrefix("-").removePrefix("~#").trimStart('#').trim()
            if (tag.isEmpty()) continue
            val key = tag.lowercase()
            val existing = seenIndex[key]
            val token = SearchTagToken(tag = tag, excluded = excluded, anyOf = anyOf)
            if (existing != null) {
                result[existing] = token
            } else {
                seenIndex[key] = result.size
                result += token
            }
        }
        return result
    }

    // Keep the editor's order and lone OR member across history and route round trips.
    fun formatTokens(tokens: List<SearchTagToken>): String = tokens.joinToString(" ") {
        if (it.anyOf) it.label(true) else it.label(false)
    }

    fun toPixivQuery(query: String): String {
        if (!query.contains("~#")) return query
        val tokens = parseTokens(query)
        val alternatives = tokens.filter { it.anyOf }
        val terms = tokens.filterNot { it.anyOf }.map { it.label(false) }.toMutableList()
        if (alternatives.isNotEmpty()) {
            val group = alternatives.joinToString(" OR ") { it.tag }
            terms += if (alternatives.size > 1 && terms.isNotEmpty()) "($group)" else group
        }
        return terms.joinToString(" ")
    }

    fun cycleCondition(rawQuery: String, tag: String): String =
        formatTokens(parseTokens(rawQuery).map { if (it.tag.equals(tag, true)) it.nextCondition() else it })

    /**
     * Appends or updates [tag] in [rawQuery] while avoiding case-insensitive duplicates.
     */
    fun appendTag(
        rawQuery: String,
        tag: String,
        excluded: Boolean = false,
    ): String {
        val clean = tag.trim().trimStart('#').replace(whitespace, "_")
        if (clean.isEmpty()) return formatTokens(parseTokens(rawQuery))
        val tokens = parseTokens(rawQuery).toMutableList()
        val key = clean.lowercase()
        val idx = tokens.indexOfFirst { it.tag.equals(key, ignoreCase = true) }
        val replacement = SearchTagToken(tag = clean, excluded = excluded)
        if (idx >= 0) {
            tokens[idx] = replacement
        } else {
            tokens += replacement
        }
        return formatTokens(tokens)
    }

    /** Toggles whether [tag] is excluded (`-tag`) or included inside [rawQuery]. */
    fun toggleExclusion(rawQuery: String, tag: String): String {
        val clean = tag.trim().trimStart('#')
        if (clean.isEmpty()) return formatTokens(parseTokens(rawQuery))
        val updated = parseTokens(rawQuery).map { token ->
            if (token.tag.equals(clean, ignoreCase = true)) {
                token.copy(excluded = !token.excluded, anyOf = false)
            } else {
                token
            }
        }
        return formatTokens(updated)
    }

    /** Removes [tag] from [rawQuery] and returns the normalized query string. */
    fun removeToken(rawQuery: String, tag: String): String {
        val clean = tag.trim().trimStart('#')
        if (clean.isEmpty()) return formatTokens(parseTokens(rawQuery))
        val updated = parseTokens(rawQuery).filterNot { it.tag.equals(clean, ignoreCase = true) }
        return formatTokens(updated)
    }

    /**
     * Extracts the active trailing token for autocomplete from [rawInput],
     * ignoring completed words before the last whitespace and direct links/PIDs.
     */
    fun extractAutocompleteTarget(rawInput: String): AutocompleteTarget? {
        if (rawInput.isBlank()) return null
        if (rawInput.last().isWhitespace()) return null
        val fullTrimmed = rawInput.trim()
        if (fullTrimmed.all { it in '0'..'9' }) return null
        val lowerFull = fullTrimmed.lowercase()
        if (lowerFull.startsWith("http://") ||
            lowerFull.startsWith("https://") ||
            lowerFull.startsWith("pixiv://") ||
            lowerFull.contains("pixiv.net") ||
            lowerFull.contains("pixiv.me") ||
            lowerFull.contains("pixivision.net")
        ) {
            return null
        }
        val lastSep = rawInput.indexOfLast { it.isWhitespace() }
        val trailing = if (lastSep >= 0) rawInput.substring(lastSep + 1) else rawInput
        val prefixExcluded = trailing.startsWith("-")
        val withoutSign = if (prefixExcluded) trailing.substring(1) else trailing
        val clean = withoutSign.trimStart('#').trim()
        if (clean.isEmpty()) return null
        if (clean.all { it in '0'..'9' } && lastSep < 0) return null
        return AutocompleteTarget(token = clean, prefixExcluded = prefixExcluded)
    }

    /**
     * Replaces the trailing partial token in [rawInput] with [selectedTag] (preserving
     * any earlier tokens and a leading `-` exclusion flag) and appends a trailing space
     * so another tag can be added immediately.
     */
    fun replaceTrailingToken(
        rawInput: String,
        selectedTag: String,
    ): String {
        val cleanSelected = selectedTag.trim().trimStart('#')
        if (cleanSelected.isEmpty()) return rawInput
        val prefixTokens = if (rawInput.isNotBlank() && rawInput.last().isWhitespace()) {
            parseTokens(rawInput)
        } else {
            val lastSep = rawInput.indexOfLast { it.isWhitespace() }
            if (lastSep > 0) parseTokens(rawInput.substring(0, lastSep)) else emptyList()
        }
        val targetExcluded = extractAutocompleteTarget(rawInput)?.prefixExcluded == true
        val merged = prefixTokens.toMutableList()
        val idx = merged.indexOfFirst { it.tag.equals(cleanSelected, ignoreCase = true) }
        val replacement = SearchTagToken(tag = cleanSelected, excluded = targetExcluded)
        if (idx >= 0) {
            merged[idx] = replacement
        } else {
            merged += replacement
        }
        return "${formatTokens(merged)} "
    }

    /**
     * Combines committed [tokens] with an optional un-bubbled [draft] into a single
     * deduplicated Pixiv expression string.
     */
    fun combineQuery(
        tokens: List<SearchTagToken>,
        draft: String = "",
    ): String {
        val merged = tokens.toMutableList()
        if (draft.isNotBlank()) {
            parseTokens(draft).forEach { next ->
                val idx = merged.indexOfFirst { it.tag.equals(next.tag, ignoreCase = true) }
                if (idx >= 0) {
                    merged[idx] = next
                } else {
                    merged += next
                }
            }
        }
        return formatTokens(merged)
    }

    /**
     * Extracts completed tokens when [draft] contains whitespace (e.g. pressing Space
     * after typing a tag) and returns `(completedTokens, remainingDraft)`.
     */
    fun splitDraftOnSpace(draft: String): Pair<List<SearchTagToken>, String>? {
        val lastSpace = draft.indexOfLast { it.isWhitespace() }
        if (lastSpace < 0) return null
        val committedPart = draft.substring(0, lastSpace)
        val remaining = draft.substring(lastSpace + 1).trimStart()
        val completed = parseTokens(committedPart)
        return completed to remaining
    }

    /**
     * Appends Pixiv's community bookmark-tier tag (`${minBookmarks}users入り`) for fast
     * non-Premium bookmark filtering when [minBookmarks] is positive and [rawQuery] does not
     * already include a `users入り` term.
     */
    fun appendBookmarkTierTag(rawQuery: String, minBookmarks: Int): String {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty() || minBookmarks <= 0) return trimmed
        if (trimmed.contains("users入り", ignoreCase = true)) return trimmed
        val base = if (" OR " in trimmed) "($trimmed)" else trimmed
        return "$base ${minBookmarks}users入り"
    }
}
