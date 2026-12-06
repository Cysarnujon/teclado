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
        val missingTargets = WorkshopPaletteCatalog.individualKeys
            .filter { "Tecla: $it" !in WorkshopPaletteCatalog.targets }
        assertTrue("Missing selectable palette targets: $missingTargets", missingTargets.isEmpty())
    }

    @Test
    fun exposesEveryKeyFromAllSymbolLayouts() {
        val expected = (1..4).flatMap { layer ->
            KeyboardSymbolLayoutCatalog.rows(layer, showAccentKey = true, showLanguageKey = true)
                .orEmpty().flatten()
        }.map(WorkshopPaletteCatalog::normalizeKeyId).toSet()
        val available = WorkshopPaletteCatalog.individualKeys
            .map(WorkshopPaletteCatalog::normalizeKeyId).toSet()
        val missing = expected - available
        assertTrue("Missing keys from numeric/accent/symbol layouts: $missing", missing.isEmpty())
    }

    @Test
    fun exposesEveryLetterFromAllSupportedLayouts() {
        val expected = listOf("QWERTY", "AZERTY", "QWERTZ", "DVORAK")
            .flatMap { KeyboardLetterLayoutCatalog.rows(it).flatten() }
            .map(WorkshopPaletteCatalog::normalizeKeyId).toSet()
        val available = WorkshopPaletteCatalog.individualKeys
            .map(WorkshopPaletteCatalog::normalizeKeyId).toSet()
        val missing = expected - available
        assertTrue("Missing letters from keyboard layouts: $missing", missing.isEmpty())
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
        assertTrue(WorkshopActionPolicy.isActionable({}))
    }
}
