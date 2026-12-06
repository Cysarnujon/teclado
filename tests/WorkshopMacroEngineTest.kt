package com.meueditor.app

import org.junit.Assert.*
import org.junit.Test

class WorkshopMacroEngineTest {
    @Test
    fun executesCommandsInTheExactSavedOrder() {
        val order = mutableListOf<String>()
        val report = WorkshopMacroEngine.execute(
            listOf("third", "first", "second"),
            mapOf(
                "first" to { order += "first" },
                "second" to { order += "second" },
                "third" to { order += "third" }
            )
        )
        assertEquals(listOf("third", "first", "second"), order)
        assertEquals(3, report.executedCount)
        assertTrue(report.isSuccessful)
    }

    @Test
    fun reportsMissingCommandsWithoutSkippingTheEvidence() {
        val report = WorkshopMacroEngine.execute(
            listOf("available", "removed-command"),
            mapOf("available" to {})
        )
        assertEquals(1, report.executedCount)
        assertEquals(1, report.missingCount)
        assertTrue(report.toUserMessage().contains("removed-command"))
        assertFalse(report.isSuccessful)
    }

    @Test
    fun reportsFailedActionsAndContinuesWithFollowingSteps() {
        val order = mutableListOf<String>()
        val report = WorkshopMacroEngine.execute(
            listOf("fails", "continues"),
            mapOf(
                "fails" to { throw IllegalStateException("falha simulada") },
                "continues" to { order += "continues" }
            )
        )
        assertEquals(listOf("continues"), order)
        assertEquals(1, report.failedCount)
        assertEquals("falha simulada", report.steps.first().message)
        assertEquals(1, report.executedCount)
    }

    @Test
    fun marksBlankCommandKeysAsMissing() {
        val report = WorkshopMacroEngine.execute(listOf(""), emptyMap())
        assertEquals(1, report.missingCount)
    }
}
