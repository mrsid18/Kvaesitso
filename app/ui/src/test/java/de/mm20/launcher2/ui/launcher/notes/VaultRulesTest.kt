package de.mm20.launcher2.ui.launcher.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultRulesTest {
    @Test
    fun leavesOutFrontMatter() {
        assertEquals("Grinding noise\n", withoutFrontMatter("---\ntags: [car]\n---\nGrinding noise\n"))
        assertEquals("Text", withoutFrontMatter("\uFEFF---\r\ntags: car\r\n---\r\nText"))
        assertEquals("Text", withoutFrontMatter("---\n---\nText"))
        assertEquals("", withoutFrontMatter("---\ntags: car\n..."))
    }

    @Test
    fun keepsOtherLinesAcrossThePage() {
        for (note in listOf("", "---", "Text\n---\nmore\n---\n", "---\nnever closed", "\n---\na\n---\n")) {
            assertEquals(note, withoutFrontMatter(note))
        }
    }

    @Test
    fun takesMarkdownFilesThatAreNotHidden() {
        assertTrue(isNote("Car.md"))
        assertTrue(isNote("Car.MD"))
        assertFalse(isNote("Car.pdf"))
        assertFalse(isNote("Car.md.bak"))
        assertFalse(isNote(".draft.md"))
        assertTrue(isHiddenInVault(".obsidian"))
        assertTrue(isHiddenInVault(".trash"))
        assertFalse(isHiddenInVault("Daily"))
    }

    @Test
    fun namesNotesByTheirPath() {
        assertEquals("Car.md", vaultPath("", "Car.md"))
        assertEquals("Daily/2026-11-03.md", vaultPath("Daily", "2026-11-03.md"))
        assertEquals("2026-11-03", noteTitle("2026-11-03.md"))
    }

    @Test
    fun versionChangesWithTimeSizeAndTitle() {
        val version = noteVersion(1, 2, "Car")
        assertNotEquals(version, noteVersion(3, 2, "Car"))
        assertNotEquals(version, noteVersion(1, 3, "Car"))
        assertNotEquals(version, noteVersion(1, 2, "Bike"))
    }
}
