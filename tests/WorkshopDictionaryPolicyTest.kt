package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopDictionaryPolicyTest {
    @Test
    fun acceptsAccentedWordsAndApostrophes() {
        assertTrue(WorkshopDictionaryPolicy.isValidWord("ação"))
        assertTrue(WorkshopDictionaryPolicy.isValidWord("d'água"))
        assertTrue(WorkshopDictionaryPolicy.isValidWord("guarda-chuva"))
    }

    @Test
    fun rejectsEmptySentencesAndOverlongEntries() {
        assertFalse(WorkshopDictionaryPolicy.isValidWord(""))
        assertFalse(WorkshopDictionaryPolicy.isValidWord("duas palavras"))
        assertFalse(WorkshopDictionaryPolicy.isValidWord("a".repeat(49)))
    }

    @Test
    fun importsDelimitedWordsWithoutDuplicatesOrInvalidEntries() {
        assertEquals(
            linkedSetOf("ação", "teclado", "d'água"),
            WorkshopDictionaryPolicy.parseImport("ação, teclado; ação\nd'água\ntexto com espaço")
        )
    }
}
