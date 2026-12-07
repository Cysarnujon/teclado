package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkshopCustomKeyPolicyTest {
    @Test
    fun acceptsTextAndBuiltInActions() {
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "Olá", WorkshopCustomKeyAction("insert_text", "Olá!"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "CUR", WorkshopCustomKeyAction("cursor_left"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "NUM", WorkshopCustomKeyAction("layer", "4"), emptySet()
        ))
    }

    @Test
    fun rejectsBlankLongReservedAndDuplicateLabels() {
        assertEquals("Informe um rótulo para a tecla.", WorkshopCustomKeyPolicy.validationError(
            " ", WorkshopCustomKeyAction("space"), emptySet()
        ))
        assertEquals("O rótulo pode ter no máximo 12 caracteres.", WorkshopCustomKeyPolicy.validationError(
            "CUSTOMIZADA123", WorkshopCustomKeyAction("space"), emptySet()
        ))
        assertEquals("Esse rótulo é reservado pelo teclado.", WorkshopCustomKeyPolicy.validationError(
            "ABC", WorkshopCustomKeyAction("space"), emptySet()
        ))
        assertEquals("Já existe uma tecla com esse rótulo.", WorkshopCustomKeyPolicy.validationError(
            "q", WorkshopCustomKeyAction("space"), setOf("Q")
        ))
    }

    @Test
    fun rejectsUnsupportedOrInvalidActions() {
        assertEquals("Ação não reconhecida.", WorkshopCustomKeyPolicy.validationError(
            "X", WorkshopCustomKeyAction("execute_code"), emptySet()
        ))
        assertEquals("Escolha uma camada entre 0 e 4.", WorkshopCustomKeyPolicy.validationError(
            "X", WorkshopCustomKeyAction("layer", "9"), emptySet()
        ))
        assertEquals("Informe um texto de 1 a 120 caracteres.", WorkshopCustomKeyPolicy.validationError(
            "X", WorkshopCustomKeyAction("insert_text", ""), emptySet()
        ))
    }

    @Test
    fun trimsLabelsWithoutChangingActionValues() {
        assertEquals("X", WorkshopCustomKeyPolicy.normalizeLabel("  X  "))
    }
}
