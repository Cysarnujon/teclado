package com.meueditor.app

import org.junit.Assert.*
import org.junit.Test

class WorkshopAccessoryLayoutCodecTest {
    @Test fun builtInLayoutRoundTrips() {
        val original = WorkshopAccessoryLayoutCodec.builtInQuickActions()
        val decoded = WorkshopAccessoryLayoutCodec.decode(WorkshopAccessoryLayoutCodec.encode(original))
        assertEquals(original.id, decoded.id)
        assertEquals(original.name, decoded.name)
        assertEquals(original.rows, decoded.rows)
        assertEquals(6, decoded.itemCount)
    }

    @Test fun rejectsUnknownActions() {
        val raw = WorkshopAccessoryLayoutCodec.encode(WorkshopAccessoryLayout("test-panel", "Teste", listOf(
            WorkshopAccessoryRow("row-one", listOf(
                WorkshopAccessoryItem("run-script", "Rodar", WorkshopAccessoryAction("execute_script", "x"))
            ))
        )))
        try { WorkshopAccessoryLayoutCodec.decode(raw); fail("Ação arbitrária não pode ser aceita.") }
        catch (expected: IllegalArgumentException) { assertTrue(expected.message.orEmpty().contains("Ação")) }
    }

    @Test fun rejectsDuplicateItemIds() {
        val raw = WorkshopAccessoryLayoutCodec.encode(WorkshopAccessoryLayout("test-panel", "Teste", listOf(
            WorkshopAccessoryRow("row-one", listOf(
                WorkshopAccessoryItem("same", "A", WorkshopAccessoryAction("space")),
                WorkshopAccessoryItem("same", "B", WorkshopAccessoryAction("enter"))
            ))
        )))
        try { WorkshopAccessoryLayoutCodec.decode(raw); fail("IDs duplicados devem ser rejeitados.") }
        catch (expected: IllegalArgumentException) { assertTrue(expected.message.orEmpty().contains("duplicado")) }
    }

    @Test fun rejectsOversizedWidth() {
        val raw = WorkshopAccessoryLayoutCodec.encode(WorkshopAccessoryLayout("test-panel", "Teste", listOf(
            WorkshopAccessoryRow("row-one", listOf(
                WorkshopAccessoryItem("wide", "W", WorkshopAccessoryAction("space"), 4f)
            ))
        )))
        try { WorkshopAccessoryLayoutCodec.decode(raw); fail("Largura fora do limite deve ser rejeitada.") }
        catch (expected: IllegalArgumentException) { assertTrue(expected.message.orEmpty().contains("largura")) }
    }
}
