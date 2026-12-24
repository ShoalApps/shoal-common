package io.github.shoalapps.common.ui

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Pure catalogue resolution; the host supplies bundled data, cached by language tag. */
internal class TranslationCatalogue {
    private val catalogues = ConcurrentHashMap<String, Map<String, String>>()
    private val resolved = ConcurrentHashMap<String, Map<String, String>>()
    private val templates = ConcurrentHashMap<String, List<Template>>()

    fun translate(text: String, tag: String, load: (String) -> Map<String, String>): String {
        val locale = Locale.forLanguageTag(tag)
        val language = catalogueLanguage(locale.language)
        if (language == "en" || text.isBlank()) return text
        val candidates = listOf(tag, if (locale.country.isNotBlank()) "$language-${locale.country}" else "",
            if (isTraditionalChinese(locale)) "zh-TW" else "", language).filter { it.isNotBlank() }
        val table = resolved.getOrPut(tag) { linkedMapOf<String, String>().apply {
            candidates.asReversed().forEach { putAll(catalogues.getOrPut(it) { load(it) }) }
        } }
        table[text]?.let { return it }
        val phrases = templates.getOrPut(tag) {
            table.filterKeys { PLACEHOLDER.containsMatchIn(it) }.map { (source, target) -> Template(source, target) }
        }
        return phrases.firstNotNullOfOrNull { it.fill(text) } ?: text
    }

    /** A phrase with places for values, "Saved {0} ({1}).", and its translation. */
    private class Template(source: String, private val target: String) {
        private val numbers = PLACEHOLDER.findAll(source).map { it.groupValues[1] }.toList()
        private val pattern = Regex("^" + source.split(PLACEHOLDER).joinToString("(.+?)") { Regex.escape(it) } + "$")

        /** [target] with [text]'s values, each by its number; null when [text] isn't this phrase. */
        fun fill(text: String): String? {
            val match = pattern.matchEntire(text) ?: return null
            val values = numbers.zip(match.groupValues.drop(1)).toMap()
            // In one pass, so a value that itself says "{1}" is left as it is.
            return PLACEHOLDER.replace(target) { values[it.groupValues[1]] ?: it.value }
        }
    }

    private companion object {
        val PLACEHOLDER = Regex("\\{([0-9]+)\\}")
    }
}

/**
 * The language code the catalogues are named by. Android's Locale still turns some codes into
 * their pre-1989 forms on many versions ("id" into "in", "he" into "iw"), so without this
 * Indonesian and Hebrew phones, whose tags carry a region, would find no catalogue.
 */
internal fun catalogueLanguage(code: String): String = when (code) {
    "in" -> "id"
    "iw" -> "he"
    "ji" -> "yi"
    "fil" -> "tl"
    "no" -> "nb"
    else -> code
}

/** Taiwan, Hong Kong and Macau write Traditional Chinese even when the tag doesn't say so. */
private fun isTraditionalChinese(locale: Locale) = locale.language == "zh" &&
    (locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO")))
