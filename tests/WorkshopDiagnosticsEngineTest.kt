package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopDiagnosticsEngineTest {
    private fun input(
        commands: List<WorkshopDiagnosticCommand> = listOf(
            WorkshopDiagnosticCommand("copy", "Copiar", "Texto", true),
            WorkshopDiagnosticCommand("paste", "Colar", "Texto", true)
        ),
        categories: List<WorkshopDiagnosticCategory> = listOf(
            WorkshopDiagnosticCategory("Texto", listOf("copy", "paste"))
        ),
        shortcuts: List<String> = emptyList(),
        macros: Map<String, List<String>> = emptyMap(),
        theme: String = "Claro",
        sizes: Map<String, Int> = mapOf("keyboard.h" to 100),
        invalidLayouts: List<Int> = emptyList(),
        invalidPalette: Int = 0
    ) = WorkshopDiagnosticInput(
        commands, categories, shortcuts, macros, theme,
        setOf("Claro", "Escuro", "Google", "Azul", "Roxo"),
        sizes, invalidLayouts, invalidPalette
    )

    @Test
    fun reportsHealthyWhenAllChecksPass() {
        val result = WorkshopDiagnosticsEngine.inspect(input())
        assertEquals(1, result.size)
        assertEquals(WorkshopDiagnosticStatus.FUNCTIONING, result.single().status)
    }

    @Test
    fun detectsMissingCallbacksAndDuplicateIds() {
        val result = WorkshopDiagnosticsEngine.inspect(input(commands = listOf(
            WorkshopDiagnosticCommand("copy", "Copiar", "Texto", false),
            WorkshopDiagnosticCommand("copy", "Copiar cópia", "Texto", true)
        )))
        assertTrue(result.any { it.code == "missing_actions" && it.status == WorkshopDiagnosticStatus.ERROR })
        assertTrue(result.any { it.code == "duplicate_keys" && it.status == WorkshopDiagnosticStatus.ERROR })
    }

    @Test
    fun detectsEmptyCategoriesAndDuplicateLabels() {
        val result = WorkshopDiagnosticsEngine.inspect(input(
            commands = listOf(
                WorkshopDiagnosticCommand("a", "Copiar", "Texto", true),
                WorkshopDiagnosticCommand("b", "Copiar", "Texto", true)
            ),
            categories = listOf(WorkshopDiagnosticCategory("Vazia", emptyList()))
        ))
        assertTrue(result.any { it.code == "empty_categories" })
        assertTrue(result.any { it.code == "duplicate_labels" })
    }

    @Test
    fun detectsOrphanShortcutsAndMacroSteps() {
        val result = WorkshopDiagnosticsEngine.inspect(input(
            shortcuts = listOf("removed-command"),
            macros = mapOf("Minha macro" to listOf("copy", "deleted-step"))
        ))
        assertTrue(result.any { it.code == "orphan_shortcuts" && it.status == WorkshopDiagnosticStatus.FIXABLE })
        assertTrue(result.any { it.code == "missing_macro_steps" && it.status == WorkshopDiagnosticStatus.FIXABLE })
    }

    @Test
    fun detectsInvalidThemeDimensionsLayoutsAndColors() {
        val result = WorkshopDiagnosticsEngine.inspect(input(
            theme = "Tema inexistente",
            sizes = mapOf("keyboard.h" to 240),
            invalidLayouts = listOf(1, 4),
            invalidPalette = 2
        ))
        assertTrue(result.any { it.code == "invalid_theme" })
        assertTrue(result.any { it.code == "invalid_dimensions" })
        assertTrue(result.any { it.code == "invalid_layouts" })
        assertTrue(result.any { it.code == "invalid_palette" })
    }
}
