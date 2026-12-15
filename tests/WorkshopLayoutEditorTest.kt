package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun confirmsDiscardOnlyWithActiveEditorAndPendingChanges() {
        assertTrue(WorkshopLayoutEditor.shouldConfirmDiscard(editorActive = true, hasPendingChanges = true))
        assertFalse(WorkshopLayoutEditor.shouldConfirmDiscard(editorActive = true, hasPendingChanges = false))
        assertFalse(WorkshopLayoutEditor.shouldConfirmDiscard(editorActive = false, hasPendingChanges = true))
        assertFalse(WorkshopLayoutEditor.shouldConfirmDiscard(editorActive = false, hasPendingChanges = false))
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
    fun validatesWidthPercentBounds() {
        assertTrue(WorkshopKeySizePolicy.isValidWidthPercent(50))
        assertTrue(WorkshopKeySizePolicy.isValidWidthPercent(100))
        assertTrue(WorkshopKeySizePolicy.isValidWidthPercent(300))
        assertFalse(WorkshopKeySizePolicy.isValidWidthPercent(49))
        assertFalse(WorkshopKeySizePolicy.isValidWidthPercent(301))
    }

    @Test
    fun validatesHeightPercentBounds() {
        assertTrue(WorkshopKeySizePolicy.isValidHeightPercent(24))
        assertTrue(WorkshopKeySizePolicy.isValidHeightPercent(100))
        assertTrue(WorkshopKeySizePolicy.isValidHeightPercent(200))
        assertFalse(WorkshopKeySizePolicy.isValidHeightPercent(23))
        assertFalse(WorkshopKeySizePolicy.isValidHeightPercent(201))
    }

    @Test
    fun clampsWidthPercentToBounds() {
        assertEquals(50, WorkshopKeySizePolicy.clampWidthPercent(10))
        assertEquals(100, WorkshopKeySizePolicy.clampWidthPercent(100))
        assertEquals(300, WorkshopKeySizePolicy.clampWidthPercent(500))
    }

    @Test
    fun clampsHeightPercentToBounds() {
        assertEquals(24, WorkshopKeySizePolicy.clampHeightPercent(5))
        assertEquals(100, WorkshopKeySizePolicy.clampHeightPercent(100))
        assertEquals(200, WorkshopKeySizePolicy.clampHeightPercent(300))
    }

    @Test
    fun insertsKeyAtValidPosition() {
        val result = WorkshopLayoutEditor.insert(rows, "Z", 0, 1)
        assertEquals(listOf(listOf("Q", "Z", "W", "E"), listOf("A", "S", "D")), result)
    }

    @Test
    fun insertsKeyAtEndOfRow() {
        val result = WorkshopLayoutEditor.insert(rows, "Z", 0, rows[0].size)
        assertEquals(listOf(listOf("Q", "W", "E", "Z"), listOf("A", "S", "D")), result)
    }

    @Test
    fun rejectsInsertAtInvalidPosition() {
        assertNull(WorkshopLayoutEditor.insert(rows, "Z", 9, 0))
        assertNull(WorkshopLayoutEditor.insert(rows, "Z", 0, -1))
        assertEquals(listOf(listOf("Q", "W", "E"), listOf("A", "S", "D")), rows)
    }

    @Test
    fun removesKeyAndKeepsRowWhenNotEmpty() {
        val result = WorkshopLayoutEditor.remove(rows, 0, 1)
        assertEquals(listOf(listOf("Q", "E"), listOf("A", "S", "D")), result)
    }

    @Test
    fun rejectsRemoveWhenRowWouldBecomeEmpty() {
        val singleRow = listOf(listOf("X"))
        assertNull(WorkshopLayoutEditor.remove(singleRow, 0, 0))
    }

    @Test
    fun rejectsRemoveAtInvalidPosition() {
        assertNull(WorkshopLayoutEditor.remove(rows, 9, 0))
        assertEquals(listOf(listOf("Q", "W", "E"), listOf("A", "S", "D")), rows)
    }

    @Test
    fun duplicatesKeyAndInsertsCopyAfterOriginal() {
        val result = WorkshopLayoutEditor.duplicate(rows, 0, 0)
        assertEquals(listOf(listOf("Q", "Q", "W", "E"), listOf("A", "S", "D")), result)
    }

    @Test
    fun rejectsDuplicateAtInvalidPosition() {
        assertNull(WorkshopLayoutEditor.duplicate(rows, 9, 0))
        assertEquals(listOf(listOf("Q", "W", "E"), listOf("A", "S", "D")), rows)
    }

    @Test
    fun validatesPositionBounds() {
        assertTrue(WorkshopLayoutEditor.isValidPosition(rows, 0, 0))
        assertTrue(WorkshopLayoutEditor.isValidPosition(rows, 1, 2))
        assertFalse(WorkshopLayoutEditor.isValidPosition(rows, 9, 0))
        assertFalse(WorkshopLayoutEditor.isValidPosition(rows, 0, 9))
    }

    @Test
    fun validatesInsertPositionBounds() {
        assertTrue(WorkshopLayoutEditor.isValidInsertPosition(rows, 0, 0))
        assertTrue(WorkshopLayoutEditor.isValidInsertPosition(rows, 0, rows[0].size))
        assertFalse(WorkshopLayoutEditor.isValidInsertPosition(rows, 9, 0))
        assertFalse(WorkshopLayoutEditor.isValidInsertPosition(rows, 0, -1))
    }

    @Test
    fun layerDefaultOverrideDoesNotChangeLegacySizesInOtherLayers() {
        val values = mapOf("SPACE" to 130, "2|SPACE" to 100)

        assertEquals(100, WorkshopKeySizePolicy.resolve(2, "SPACE", values, 100))
        assertEquals(130, WorkshopKeySizePolicy.resolve(1, "SPACE", values, 100))
    }

    @Test
    fun acceptsSavedLayoutWithInsertedKeyDespiteDifferentKeyCount() {
        val result = WorkshopLayoutEditor.insert(rows, "Z", 0, 1)!!
        assertFalse(WorkshopLayoutEditor.preservesKeys(rows, result))
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(result))
    }

    @Test
    fun acceptsSavedLayoutWithDuplicatedKeyDespiteDifferentKeyCount() {
        val result = WorkshopLayoutEditor.duplicate(rows, 0, 0)!!
        assertFalse(WorkshopLayoutEditor.preservesKeys(rows, result))
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(result))
    }

    @Test
    fun acceptsSavedLayoutWithRemovedKeyDespiteDifferentKeyCount() {
        val result = WorkshopLayoutEditor.remove(rows, 0, 1)!!
        assertFalse(WorkshopLayoutEditor.preservesKeys(rows, result))
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(result))
    }

    @Test
    fun acceptsSavedLayoutWithCustomKey() {
        val custom = listOf(listOf("Q", "★"), listOf("A", "ESPAÇO"))
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(custom))
    }

    @Test
    fun acceptsLegacySavedLayoutWithExactKeyCount() {
        val moved = WorkshopLayoutEditor.move(rows, 0, 1, 1, 1)!!
        assertTrue(WorkshopLayoutEditor.preservesKeys(rows, moved))
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(moved))
    }

    @Test
    fun rejectsCorruptSavedLayouts() {
        assertFalse(WorkshopLayoutEditor.acceptsSavedLayout(emptyList()))
        assertFalse(WorkshopLayoutEditor.acceptsSavedLayout(listOf(emptyList())))
        assertFalse(WorkshopLayoutEditor.acceptsSavedLayout(listOf(listOf("Q"), emptyList())))
        assertFalse(WorkshopLayoutEditor.acceptsSavedLayout(listOf(listOf(""))))
        assertFalse(WorkshopLayoutEditor.acceptsSavedLayout(listOf(listOf("   "))))
    }

    @Test
    fun resolveSavedLayoutFallsBackToDefaultOnlyForMissingOrCorruptData() {
        val inserted = WorkshopLayoutEditor.insert(rows, "Z", 0, 1)!!

        assertEquals(inserted, WorkshopLayoutEditor.resolveSavedLayout(rows, inserted))
        assertSame(rows, WorkshopLayoutEditor.resolveSavedLayout(rows, null))
        assertSame(rows, WorkshopLayoutEditor.resolveSavedLayout(rows, emptyList()))
        assertSame(rows, WorkshopLayoutEditor.resolveSavedLayout(rows, listOf(listOf(""))))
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
