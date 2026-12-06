package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopPaletteCatalogTest {
    @Test
    fun exposesEverySpecialKeyboardKeyAsAnIndividualPaletteTarget() {
        val missing = KeyboardKeyCatalog.specialKeys - WorkshopPaletteCatalog.individualKeys.toSet()
        assertTrue("Missing individual palette targets: $missing", missing.isEmpty())
    }

    @Test
    fun resolvesLetterTargetsToStableLowercaseIds() {
        assertEquals("a", WorkshopPaletteCatalog.keyIdForTarget("Tecla: A"))
        assertEquals("z", WorkshopPaletteCatalog.keyIdForTarget("Tecla: Z"))
        assertEquals("SHIFT", WorkshopPaletteCatalog.keyIdForTarget("Tecla: SHIFT"))
        assertEquals(null, WorkshopPaletteCatalog.keyIdForTarget("Todas as teclas"))
    }

    @Test
    fun keepsEverySwatchReachableInRowsOfAtMostSix() {
        val colors = (1..13).map { "#%06X".format(it) }
        val rows = WorkshopPaletteCatalog.swatchRows(colors)

        assertEquals(listOf(6, 6, 1), rows.map { it.size })
        assertEquals(colors, rows.flatten())
        assertTrue(rows.all { it.size <= 6 })
    }

    @Test
    fun returnsNoRowsForAnEmptySwatchCollection() {
        assertTrue(WorkshopPaletteCatalog.swatchRows(emptyList()).isEmpty())
    }
}

class WorkshopActionPolicyTest {
    @Test
    fun cardsWithoutActionsAreNotInteractive() {
        assertFalse(WorkshopActionPolicy.isActionable(null))
    }

    @Test
    fun buttonsWithActionsRemainInteractive() {
        assertTrue(WorkshopActionPolicy.isActionable {})
    }
}
