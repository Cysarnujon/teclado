package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun acceptsModifierKeyActions() {
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "CTRL", WorkshopCustomKeyAction("key_ctrl"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "ALT", WorkshopCustomKeyAction("key_alt"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "TAB", WorkshopCustomKeyAction("key_tab"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "ESC", WorkshopCustomKeyAction("key_esc"), emptySet()
        ))
    }

    @Test
    fun acceptsArrowKeyActions() {
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "UP", WorkshopCustomKeyAction("key_arrow_up"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "DOWN", WorkshopCustomKeyAction("key_arrow_down"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "LEFT", WorkshopCustomKeyAction("key_arrow_left"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "RIGHT", WorkshopCustomKeyAction("key_arrow_right"), emptySet()
        ))
    }

    @Test
    fun acceptsNavigationKeyActions() {
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "HOME", WorkshopCustomKeyAction("key_home"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "END", WorkshopCustomKeyAction("key_end"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "DEL", WorkshopCustomKeyAction("key_delete"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "INS", WorkshopCustomKeyAction("key_insert"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "PGUP", WorkshopCustomKeyAction("key_page_up"), emptySet()
        ))
        assertNull(WorkshopCustomKeyPolicy.validationError(
            "PGDN", WorkshopCustomKeyAction("key_page_down"), emptySet()
        ))
    }

    @Test
    fun rejectsValuesForNoValueActionTypes() {
        assertEquals(
            "Esta ação não utiliza um valor adicional.",
            WorkshopCustomKeyPolicy.validationError(
                "TAB", WorkshopCustomKeyAction("key_tab", "qualquer valor"), emptySet()
            )
        )
        assertEquals(
            "Esta ação não utiliza um valor adicional.",
            WorkshopCustomKeyPolicy.validationError(
                "HOME", WorkshopCustomKeyAction("key_home", "qualquer valor"), emptySet()
            )
        )
    }

    @Test
    fun supportedTypesIncludesNewModifierAndNavigationKeys() {
        assertTrue("key_ctrl" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_alt" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_tab" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_esc" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_arrow_up" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_arrow_down" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_arrow_left" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_arrow_right" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_home" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_end" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_delete" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_insert" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_page_up" in WorkshopCustomKeyPolicy.supportedTypes)
        assertTrue("key_page_down" in WorkshopCustomKeyPolicy.supportedTypes)
    }

    @Test
    fun noValueTypesContainsNewActionTypes() {
        assertTrue("key_ctrl" in WorkshopCustomKeyPolicy.noValueTypes)
        assertTrue("key_tab" in WorkshopCustomKeyPolicy.noValueTypes)
        assertTrue("key_delete" in WorkshopCustomKeyPolicy.noValueTypes)
        assertTrue("insert_text" !in WorkshopCustomKeyPolicy.noValueTypes)
        assertTrue("layer" !in WorkshopCustomKeyPolicy.noValueTypes)
    }
}
