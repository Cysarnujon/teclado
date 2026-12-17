package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnicodeCharacterCatalogTest {
    @Test fun parsesUnicodeRecordAndBuildsGlyph() {
        val entry = UnicodeCharacterCatalog.parseLine("0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin")
        assertNotNull(entry)
        assertEquals("A", entry!!.value)
        assertEquals("0041", entry.hex)
        assertEquals("Latin", entry.script)
    }

    @Test fun showsPlaceholderForNonPrintingAndCombiningCharacters() {
        val control = UnicodeCharacterCatalog.parseLine("0000\tNULL\tCc\tBasic Latin\tCommon")!!
        val mark = UnicodeCharacterCatalog.parseLine("0301\tCOMBINING ACUTE ACCENT\tMn\tCombining Diacritical Marks\tInherited")!!
        assertEquals("⟨0000⟩", control.displayGlyph)
        assertEquals("◌́", mark.displayGlyph)
    }

    @Test fun filtersByBlockAndSearchesNamesAndCodePoints() {
        val entries = listOf(
            UnicodeCharacterCatalog.parseLine("0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin")!!,
            UnicodeCharacterCatalog.parseLine("03A9\tGREEK CAPITAL LETTER OMEGA\tLu\tGreek and Coptic\tGreek")!!
        )
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Basic Latin",false,"",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Todos",false,"OMEGA",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Basic Latin",false,"OMEGA",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Todos",false,"U+03A9",0).total)
        assertTrue(UnicodeCharacterCatalog.groupNames(entries,false).contains("Greek and Coptic"))
    }
}
