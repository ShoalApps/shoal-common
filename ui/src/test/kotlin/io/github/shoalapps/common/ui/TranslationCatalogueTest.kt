package io.github.shoalapps.common.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TranslationCatalogueTest {
    @Test fun englishAndBlankTextDoNotLoadCatalogues() {
        val catalogue = TranslationCatalogue()
        val load: (String) -> Map<String, String> = { error("Unexpected catalogue load: $it") }
        assertEquals("Hello", catalogue.translate("Hello", "en-GB", load))
        assertEquals("  ", catalogue.translate("  ", "fr", load))
    }

    @Test fun exactTagOverridesRegionAndLanguageWhileMissingPhrasesFallBack() {
        val catalogue = TranslationCatalogue()
        val tables = mapOf(
            "fr" to mapOf("Hello" to "Bonjour", "Close" to "Fermer"),
            "fr-CA" to mapOf("Hello" to "Salut"),
            "fr-Latn-CA" to mapOf("Hello" to "Allô"),
        )
        val load = { tag: String -> tables[tag].orEmpty() }
        assertEquals("Allô", catalogue.translate("Hello", "fr-Latn-CA", load))
        assertEquals("Fermer", catalogue.translate("Close", "fr-Latn-CA", load))
        assertEquals("Unknown", catalogue.translate("Unknown", "fr-Latn-CA", load))
    }

    @Test fun traditionalChineseAndLanguageAliasesUseBundledFallbacks() {
        val tables = mapOf(
            "zh" to mapOf("Hello" to "你好"),
            "zh-TW" to mapOf("Hello" to "您好"),
            "tl" to mapOf("Hello" to "Kumusta"),
            "nb" to mapOf("Hello" to "Hei"),
        )
        val catalogue = TranslationCatalogue()
        val load = { tag: String -> tables[tag].orEmpty() }
        assertEquals("您好", catalogue.translate("Hello", "zh-Hant", load))
        assertEquals("Kumusta", catalogue.translate("Hello", "fil", load))
        assertEquals("Hei", catalogue.translate("Hello", "no", load))
    }

    @Test fun templatesEscapeRegexAndPreserveReorderedValuesAndExactMatches() {
        val catalogue = TranslationCatalogue()
        val load = { _: String -> mapOf(
            "Saved {0} ({1})." to "({1}) : {0}",
            "Saved special (item)." to "Exact",
        ) }
        assertEquals("(3) : Alice", catalogue.translate("Saved Alice (3).", "fr", load))
        assertEquals("Exact", catalogue.translate("Saved special (item).", "fr", load))
        assertEquals("Saved Alice (3)!", catalogue.translate("Saved Alice (3)!", "fr", load))
    }

    @Test fun catalogueAndResolvedTablesAreCachedByTag() {
        val loaded = mutableListOf<String>()
        val catalogue = TranslationCatalogue()
        val load = { tag: String -> loaded.add(tag); mapOf("Hello" to "Bonjour") }
        catalogue.translate("Hello", "fr-CA", load)
        catalogue.translate("Missing", "fr-CA", load)
        catalogue.translate("Hello", "fr", load)
        assertEquals(listOf("fr", "fr-CA"), loaded)
        assertFalse(loaded.contains("en"))
    }

    @Test fun androidsOldLanguageCodesFindTodaysCatalogues() {
        assertEquals("id", catalogueLanguage("in"))
        assertEquals("he", catalogueLanguage("iw"))
        assertEquals("fr", catalogueLanguage("fr"))
        val catalogue = TranslationCatalogue()
        val load = { tag: String -> if (tag == "id") mapOf("Hello" to "Halo") else emptyMap() }
        assertEquals("Halo", catalogue.translate("Hello", "id-ID", load))
    }

    @Test fun hongKongFallsBackToTraditionalChinese() {
        val tables = mapOf("zh" to mapOf("Settings" to "设置"), "zh-TW" to mapOf("Settings" to "設定"), "zh-HK" to emptyMap())
        val load = { tag: String -> tables[tag].orEmpty() }
        assertEquals("設定", TranslationCatalogue().translate("Settings", "zh-HK", load))
        assertEquals("设置", TranslationCatalogue().translate("Settings", "zh-CN", load))
        assertEquals("设置", TranslationCatalogue().translate("Settings", "zh-Hans-HK", load))
    }

    @Test fun valuesKeepTheirNumbersAndTheirOwnBraces() {
        val catalogue = TranslationCatalogue()
        val load = { _: String -> mapOf(
            "{1} of {0} watched" to "{0} : {1} vus",
            "Added {0} to {1}" to "{0} ajouté à {1}",
        ) }
        assertEquals("10 : 3 vus", catalogue.translate("3 of 10 watched", "fr", load))
        assertEquals("{1} ajouté à Mix", catalogue.translate("Added {1} to Mix", "fr", load))
        // Dollar signs and backslashes are ordinary characters, not regex replacement syntax.
        assertEquals("A${"$"}1\\B ajouté à Mix", catalogue.translate("Added A${"$"}1\\B to Mix", "fr", load))
    }
}
