package com.example.expressivelauncher

import com.example.expressivelauncher.data.AppLanguage
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LanguageResourcesTest {
    @Test
    fun languagesHaveAllLabelsAndFormatArguments() {
        val parser = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val tokens = Regex("""%(?:\d+\$)?[sdf%]""")
        fun labels(suffix: String): Map<String, List<String>> {
            val dir = File("src/main/res/values$suffix")
            assertTrue("Missing dir: $dir", dir.isDirectory)
            val result = linkedMapOf<String, List<String>>()
            for (file in dir.listFiles { f -> f.extension == "xml" }.orEmpty().sortedBy { it.name }) {
                val xml = parser.parse(file)
                val strings = xml.getElementsByTagName("string")
                for (i in 0 until strings.length) {
                    val item = strings.item(i)
                    if (item.attributes.getNamedItem("translatable")?.nodeValue == "false") continue
                    val key = "string/${item.attributes.getNamedItem("name").nodeValue}"
                    assertTrue("${file.name}:$key", item.textContent.isNotBlank())
                    result[key] = tokens.findAll(item.textContent).map { it.value }.sorted().toList()
                }
                val plurals = xml.getElementsByTagName("plurals")
                for (i in 0 until plurals.length) {
                    val el = plurals.item(i) as Element
                    val name = el.getAttribute("name")
                    val items = el.getElementsByTagName("item")
                    var hasOther = false
                    for (j in 0 until items.length) {
                        val it = items.item(j) as Element
                        val q = it.getAttribute("quantity")
                        if (q == "other") hasOther = true
                        assertTrue("${file.name}:plurals/$name/$q", it.textContent.isNotBlank())
                        result["plurals/$name#$q"] = tokens.findAll(it.textContent).map { t -> t.value }.sorted().toList()
                    }
                    assertTrue("${file.name}:plurals/$name missing other", hasOther)
                }
            }
            return result
        }
        val english = labels("")
        val englishBaseKeys = english.keys.map { it.substringBefore('#') }.toSet()
        for (locale in AppLanguage.entries.mapNotNull { it.tag }.filter { it != "en" }) {
            val translated = labels("-$locale")
            val translatedBaseKeys = translated.keys.map { it.substringBefore('#') }.toSet()
            assertEquals(locale, englishBaseKeys, translatedBaseKeys)
            for ((key, args) in english) {
                val baseKey = key.substringBefore('#')
                if (key.startsWith("string/")) {
                    assertEquals("$locale/$key", args, translated[key])
                } else {
                    val enOtherArgs = english["$baseKey#other"]
                    translated.filterKeys { it.startsWith("$baseKey#") }.forEach { (qKey, qArgs) ->
                        assertEquals("$locale/$qKey", enOtherArgs, qArgs)
                    }
                }
            }
        }
    }
}
