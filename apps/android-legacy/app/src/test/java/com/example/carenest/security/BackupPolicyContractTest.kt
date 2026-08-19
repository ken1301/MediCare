package com.example.carenest.security

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class BackupPolicyContractTest {
    @Test
    fun legacyBackupRulesExcludeAllSharedPreferences() {
        val root = parseXml("backup_rules.xml").documentElement

        assertEquals("full-backup-content", root.tagName)
        assertHasSharedPreferencesExclusion(root)
        assertFalse(readSource("backup_rules.xml").contains("TODO"))
    }

    @Test
    fun dataExtractionRulesExcludeAllSharedPreferencesFromBothTransfers() {
        val document = parseXml("data_extraction_rules.xml")
        val root = document.documentElement
        val cloudBackup = child(root, "cloud-backup")
        val deviceTransfer = child(root, "device-transfer")

        assertTrue(cloudBackup.getAttribute("disableIfNoEncryptionCapabilities").toBoolean())
        assertHasSharedPreferencesExclusion(cloudBackup)
        assertHasSharedPreferencesExclusion(deviceTransfer)
        assertFalse(readSource("data_extraction_rules.xml").contains("TODO"))
    }

    private fun assertHasSharedPreferencesExclusion(element: Element) {
        val excludes = element.getElementsByTagName("exclude")
        val matches = (0 until excludes.length)
            .map { excludes.item(it) as Element }
            .filter {
                it.getAttribute("domain") == "sharedpref" && it.getAttribute("path") == "."
            }

        assertEquals("Expected one full sharedpref exclusion", 1, matches.size)
    }

    private fun child(parent: Element, tagName: String): Element {
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val child = children.item(index)
            if (child is Element && child.tagName == tagName) {
                return child
            }
        }
        throw AssertionError("Missing <$tagName> in <${parent.tagName}>")
    }

    private fun parseXml(fileName: String) = DocumentBuilderFactory.newInstance()
        .newDocumentBuilder()
        .parse(resourceFile(fileName))

    private fun readSource(fileName: String): String = resourceFile(fileName).readText()

    private fun resourceFile(fileName: String): File {
        val candidates = listOf(
            File("src/main/res/xml/$fileName"),
            File("app/src/main/res/xml/$fileName")
        )
        return candidates.firstOrNull { it.isFile }
            ?: throw AssertionError("Could not locate $fileName")
    }
}
