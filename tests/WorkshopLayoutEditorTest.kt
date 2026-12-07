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


class WorkshopLayoutHistoryTest {
    private fun snapshot(
        rows: List<List<String>>,
        widths: Map<String, Int> = emptyMap(),
        heights: Map<String, Int> = emptyMap(),
        layer: Int = 0,
        customActions: Map<String, WorkshopCustomKeyAction> = emptyMap()
    ) = WorkshopLayoutSnapshot(layer, rows, widths, heights, customActions)

    @Test
    fun undoRestoresRowsAndDimensionsAndRedoRestoresTheEdit() {
        val history = WorkshopLayoutHistory()
        val before = snapshot(listOf(listOf("A", "B")), mapOf("0|A" to 100), mapOf("0|A" to 46))
        val after = snapshot(listOf(listOf("B", "A")), mapOf("0|A" to 150), mapOf("0|A" to 56))

        history.record(before)
        assertEquals(before, history.undo(after))
        assertTrue(history.canRedo)
        assertEquals(after, history.redo(before))
        assertFalse(history.canRedo)
    }

    @Test
    fun recordingANewEditAfterUndoClearsRedoHistory() {
        val history = WorkshopLayoutHistory()
        val first = snapshot(listOf(listOf("A")))
        val second = snapshot(listOf(listOf("B")))
        val third = snapshot(listOf(listOf("C")))

        history.record(first)
        assertEquals(first, history.undo(second))
        history.record(third)

        assertFalse(history.canRedo)
        assertNull(history.redo(third))
    }


    @Test
    fun undoAndRedoRestoreCustomKeyActionDefinitions() {
        val history = WorkshopLayoutHistory()
        val before = snapshot(
            listOf(listOf("A", "B")),
            customActions = mapOf("A" to WorkshopCustomKeyAction("insert_text", "Olá"))
        )
        val after = snapshot(
            listOf(listOf("B")),
            customActions = emptyMap()
        )

        history.record(before)
        assertEquals(before, history.undo(after))
        assertEquals(after, history.redo(before))
    }

    @Test
    fun historyIsBoundedAndCanBeCleared() {
        val history = WorkshopLayoutHistory(maxEntries = 2)
        val a = snapshot(listOf(listOf("A")))
        val b = snapshot(listOf(listOf("B")))
        val c = snapshot(listOf(listOf("C")))
        val d = snapshot(listOf(listOf("D")))

        history.record(a)
        history.record(b)
        history.record(c)

        assertEquals(c, history.undo(d))
        assertEquals(b, history.undo(c))
        assertEquals(c, history.redo(b))
        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }
}
