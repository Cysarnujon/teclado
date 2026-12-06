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

}
