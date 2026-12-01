package com.nirowear.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class StringResourceParityTest {
    private fun resolveResFile(relativePath: String): File {
        val candidates =
            listOf(
                File("app/src/main/res/$relativePath"),
                File("src/main/res/$relativePath"),
            )
        return candidates.firstOrNull { it.isFile }
            ?: error("Could not locate resource file $relativePath from ${File(".").absolutePath}")
    }

    private fun keysIn(
        relativePath: String,
        tag: String,
    ): Set<String> {
        val file = resolveResFile(relativePath)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tag)
        val names = linkedSetOf<String>()
        for (i in 0 until nodes.length) {
            val name = nodes.item(i).attributes?.getNamedItem("name")?.nodeValue.orEmpty()
            assertTrue("blank $tag name in $relativePath", name.isNotBlank())
            names.add(name)
        }
        return names
    }

    @Test
    fun englishAndIndonesianStringsAndPluralsMatchOneToOne() {
        val enStrings = keysIn("values/strings.xml", "string")
        val idStrings = keysIn("values-in/strings.xml", "string")
        assertEquals("Missing in values-in/strings.xml", emptySet<String>(), enStrings - idStrings)
        assertEquals("Extra in values-in/strings.xml", emptySet<String>(), idStrings - enStrings)

        val enRendererStrings = keysIn("values/renderer_strings.xml", "string")
        val idRendererStrings = keysIn("values-in/renderer_strings.xml", "string")
        assertEquals("Missing in values-in/renderer_strings.xml", emptySet<String>(), enRendererStrings - idRendererStrings)
        assertEquals("Extra in values-in/renderer_strings.xml", emptySet<String>(), idRendererStrings - enRendererStrings)

        val enPlurals = keysIn("values/renderer_strings.xml", "plurals")
        val idPlurals = keysIn("values-in/renderer_strings.xml", "plurals")
        assertEquals("Missing plurals in values-in/renderer_strings.xml", emptySet<String>(), enPlurals - idPlurals)
        assertEquals("Extra plurals in values-in/renderer_strings.xml", emptySet<String>(), idPlurals - enPlurals)
    }
}
