package com.example.expressivelauncher.data
import org.junit.Assert.*
import org.junit.Test

class LauncherUiPacksRulesTest {
    @Test fun canonicalTagAndPathSafety() {
        for (tag in listOf("fr","de","es","pt-BR","zh-Hans","ar","es-419")) {
            assertEquals(tag, LauncherUiPacks.canonical(tag))
        }
        for (tag in listOf("en","ru","und","../ar","ar.json","AR","zh-hans","x-private","iw","en_US","")) {
            assertNull(tag,LauncherUiPacks.canonical(tag))
        }
    }

    @Test fun formatSignatureSupportsReorderedArgumentsAndPercent() {
        val expected = LauncherUiPacks.signature("%1\$s, %2\$d%%")
        assertEquals(expected, LauncherUiPacks.signature("%2\$d%% : %1\$s"))
        assertNotEquals(expected, LauncherUiPacks.signature("%1\$d, %2\$d%%"))
        assertNotEquals(expected, LauncherUiPacks.signature("%1\$s, %2\$d"))
        assertEquals("|0|0",LauncherUiPacks.signature("0% background battery"))
        assertEquals("1:d|0|0",LauncherUiPacks.signature("%d"))
    }

    @Test fun malformedFormattedPercentFails() {
        for (bad in listOf("%d %","%1\$s %")) {
            assertThrows(IllegalArgumentException::class.java) { LauncherUiPacks.signature(bad) }
        }
    }

    @Test fun bidiControlsAndBlankRejectedButSupplementaryAccepted() {
        for (bad in listOf("", " ", "plain\u202e", "plain\u2066", "plain\u200f", "bad\u0000")) {
            assertThrows(IllegalArgumentException::class.java) { LauncherUiPacks.safeString(bad) }
        }
        assertEquals("العربية", LauncherUiPacks.safeString("العربية"))
        assertEquals("می\u200Cشود", LauncherUiPacks.safeString("می\u200Cشود"))
        assertEquals("A 🎉",LauncherUiPacks.safeString("A 🎉"))
        assertEquals("line1\nline2",LauncherUiPacks.safeString("line1\nline2"))
    }

    @Test fun contractCoversAllDefaultXmlResources() {
        val resDir = java.io.File("src/main/res/values")
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val xmlEntries = linkedMapOf<String, Any>()
        for (file in resDir.listFiles { f -> f.extension == "xml" }.orEmpty().sortedBy { it.name }) {
            val doc = factory.parse(file)
            val strings = doc.getElementsByTagName("string")
            for (i in 0 until strings.length) {
                val node = strings.item(i)
                val translatable = node.attributes.getNamedItem("translatable")?.nodeValue
                if (translatable == "false") continue
                val name = node.attributes.getNamedItem("name").nodeValue
                val text = unescapeAndroidXml(node.textContent)
                xmlEntries["string/$name"] = LauncherUiPacks.signature(text)
            }
            val plurals = doc.getElementsByTagName("plurals")
            for (i in 0 until plurals.length) {
                val node = plurals.item(i) as org.w3c.dom.Element
                val name = node.getAttribute("name")
                val items = node.getElementsByTagName("item")
                val map = linkedMapOf<String, String>()
                for (j in 0 until items.length) {
                    val it = items.item(j) as org.w3c.dom.Element
                    map[it.getAttribute("quantity")] = LauncherUiPacks.signature(unescapeAndroidXml(it.textContent))
                }
                xmlEntries["plurals/$name"] = map
            }
        }
        val contractText = java.io.File("src/main/assets/launcher_ui_catalog_contract.json").readText(Charsets.UTF_8)
        val entriesMatch = Regex(""""entries":\{(.*)\},"schema_version":1""").find(contractText)
            ?: error("Could not parse entries object from launcher_ui_catalog_contract.json")
        val entriesBody = entriesMatch.groupValues[1]
        val contractEntries = linkedMapOf<String, Any>()
        val pairRegex = Regex(""""((?:string|plurals)/[a-z][a-z0-9_]*)":(?:"([^"]*)"|\{([^}]*)\})""")
        for (m in pairRegex.findAll(entriesBody)) {
            val key = m.groupValues[1]
            if (key.startsWith("string/")) {
                contractEntries[key] = m.groupValues[2]
            } else {
                val qMap = linkedMapOf<String, String>()
                for (qm in Regex(""""([a-z]+)":"([^"]*)"""").findAll(m.groupValues[3])) {
                    qMap[qm.groupValues[1]] = qm.groupValues[2]
                }
                contractEntries[key] = qMap
            }
        }
        assertEquals("Contract keys must match default XML translatable resources", xmlEntries.keys, contractEntries.keys)
        for ((key, expected) in xmlEntries) {
            assertEquals("Signature mismatch for $key", expected, contractEntries[key])
        }
    }

    private fun unescapeAndroidXml(raw: String): String = raw
        .replace("\\'", "'")
        .replace("\\\"", "\"")
        .replace("\\n", "\n")
        .replace("\\t", "\t")
        .replace("\\\\", "\\")
}
