package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopLayoutEditorTest {
    private val rows = listOf(
        listOf("Q", "W", "E"),
        listOf("A", "S", "D")
    )

    @Test
    fun movesKeyWithinSameRowAndPreservesEveryKey() {
        val result = WorkshopLayoutEditor.move(rows, 0, 0, 0, 3)
        assertEquals(listOf(listOf("W", "E", "Q"), listOf("A", "S", "D")), result)
        assertTrue(WorkshopLayoutEditor.preservesKeys(rows, result!!))
    }

    @Test
    fun movesKeyBetweenRows() {
        val result = WorkshopLayoutEditor.move(rows, 0, 1, 1, 1)
        assertEquals(listOf(listOf("Q", "E"), listOf("A", "W", "S", "D")), result)
        assertTrue(WorkshopLayoutEditor.preservesKeys(rows, result!!))
    }

    @Test
    fun swapsKeysAcrossRows() {
        val result = WorkshopLayoutEditor.swap(rows, 0, 0, 1, 2)
        assertEquals(listOf(listOf("D", "W", "E"), listOf("A", "S", "Q")), result)
        assertTrue(WorkshopLayoutEditor.preservesKeys(rows, result!!))
    }

    @Test
    fun rejectsInvalidPositionsWithoutChangingOriginalRows() {
        assertNull(WorkshopLayoutEditor.move(rows, 4, 0, 0, 0))
        assertNull(WorkshopLayoutEditor.swap(rows, 0, 0, 1, 9))
        assertEquals(listOf(listOf("Q", "W", "E"), listOf("A", "S", "D")), rows)
    }

    @Test
    fun detectsMissingOrDuplicatedKeys() {
        assertFalse(WorkshopLayoutEditor.preservesKeys(rows, listOf(listOf("Q", "W"), listOf("A", "S", "D", "D"))))
    }
    @Test
    fun movesSelectedKeyToEndOfAnotherRow() {
        val result = WorkshopLayoutEditor.move(rows, 0, 1, 1, rows[1].size)
        assertEquals(
            listOf(listOf("Q", "E"), listOf("A", "S", "D", "W")),
            result
        )
        assertTrue(WorkshopLayoutEditor.preservesKeys(rows, result!!))
    }

    @Test
    fun resumesOnlyWhenThereArePendingEditorChanges() {
        assertTrue(WorkshopLayoutEditor.shouldResumeSession(hasPendingChanges = true))
        assertFalse(WorkshopLayoutEditor.shouldResumeSession(hasPendingChanges = false))
    }

    @Test
    fun keySizeOverridesAreScopedToTheirLayerWithLegacyFallback() {
        val values = mapOf("a" to 120, "0|a" to 150, "1|a" to 80)

        assertEquals("0|a", WorkshopKeySizePolicy.key(0, "A"))
        assertEquals(150, WorkshopKeySizePolicy.resolve(0, "A", values, 100))
        assertEquals(80, WorkshopKeySizePolicy.resolve(1, "a", values, 100))
        assertEquals(120, WorkshopKeySizePolicy.resolve(2, "a", values, 100))
    }

    @Test
    fun layerDefaultOverrideDoesNotChangeLegacySizesInOtherLayers() {
        val values = mapOf("SPACE" to 130, "2|SPACE" to 100)

        assertEquals(100, WorkshopKeySizePolicy.resolve(2, "SPACE", values, 100))
        assertEquals(130, WorkshopKeySizePolicy.resolve(1, "SPACE", values, 100))
    }

}
