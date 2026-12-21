package com.improvechess.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every English string has a Polish and a Russian version with the same placeholders. */
class TranslationsTest {
    private val res = File("src/main/res")
    private val entry = Regex("""<(string|plurals) name="([^"]+)"([^>]*)>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    private val placeholder = Regex("""%\d\$[.\d]*[sdf]""")

    private fun strings(dir: String): Map<String, String> =
        entry.findAll(File(res, "$dir/strings.xml").readText())
            .filterNot { "translatable=\"false\"" in it.groupValues[3] }
            .associate { it.groupValues[2] to it.groupValues[4] }

    @Test
    fun everyLanguageHasEveryString() {
        val en = strings("values")
        assertTrue(en.size > 100)
        for (lang in AppLanguage.SUPPORTED - "en") {
            val other = strings("values-$lang")
            assertEquals("missing in $lang", emptySet<String>(), en.keys - other.keys)
            assertEquals("unused in $lang", emptySet<String>(), other.keys - en.keys)
            for ((key, text) in en) {
                assertEquals(
                    "placeholders of $key in $lang",
                    placeholder.findAll(text).map { it.value }.toSet(),
                    placeholder.findAll(other.getValue(key)).map { it.value }.toSet(),
                )
            }
        }
    }

    @Test
    fun polishAndRussianPluralsHaveAllForms() {
        for (lang in listOf("pl", "ru")) {
            val text = File(res, "values-$lang/strings.xml").readText()
            Regex("""<plurals name="([^"]+)">(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL).findAll(text).forEach { m ->
                for (q in listOf("one", "few", "many", "other")) {
                    assertTrue("${m.groupValues[1]} in $lang lacks '$q'", "quantity=\"$q\"" in m.groupValues[2])
                }
            }
        }
    }
}
