/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.data.text

/** Coarse primary language classification for reader typography/menu adaptation. */
enum class NovelLanguage {
    JAPANESE,
    CHINESE,
    OTHER,
}

/**
 * Detects whether a novel is primarily Japanese, Chinese, or another language.
 *
 * Text script analysis takes precedence over Pixiv's `language` metadata because
 * many Chinese works on Pixiv keep Pixiv's default `"ja"` language tag.
 */
object NovelLanguageDetector {

    fun detect(
        apiLanguage: String,
        title: String,
        content: String,
    ): NovelLanguage {
        var kana = 0
        var han = 0
        var latin = 0
        val sampleLimit = 4000
        var scanned = 0

        fun scan(source: String) {
            var i = 0
            while (i < source.length && scanned < sampleLimit) {
                val cp = source.codePointAt(i)
                i += Character.charCount(cp)
                if (Character.isWhitespace(cp)) continue
                scanned++
                when (cp) {
                    in 0x3040..0x309F, // Hiragana
                    in 0x30A0..0x30FF, // Katakana
                    in 0xFF66..0xFF9F, // Halfwidth Katakana
                    -> kana++

                    in 0x4E00..0x9FFF, // CJK Unified Ideographs
                    in 0x3400..0x4DBF, // CJK Extension A
                    -> han++

                    in 'A'.code..'Z'.code,
                    in 'a'.code..'z'.code,
                    -> latin++
                }
            }
        }

        scan(title)
        scan(content)

        if (kana >= 6 || (kana >= 2 && kana * 15 >= (kana + han))) {
            return NovelLanguage.JAPANESE
        }
        if (han >= 4) {
            return NovelLanguage.CHINESE
        }
        val tag = apiLanguage.trim().lowercase()
        return when {
            tag.startsWith("zh") -> NovelLanguage.CHINESE
            tag.startsWith("ja") && latin < 20 -> NovelLanguage.JAPANESE
            else -> NovelLanguage.OTHER
        }
    }
}
