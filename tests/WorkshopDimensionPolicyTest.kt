package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopDimensionPolicyTest {
    @Test
    fun keepsValuesInsideSupportedRange() {
        assertEquals(50, WorkshopDimensionPolicy.normalize(50))
        assertEquals(100, WorkshopDimensionPolicy.normalize(100))
        assertEquals(180, WorkshopDimensionPolicy.normalize(180))
    }

    @Test
    fun clampsValuesThatCouldCauseClippingOrOverflow() {
        assertEquals(50, WorkshopDimensionPolicy.normalize(-10))
        assertEquals(50, WorkshopDimensionPolicy.normalize(0))
        assertEquals(180, WorkshopDimensionPolicy.normalize(181))
        assertEquals(180, WorkshopDimensionPolicy.normalize(500))
    }

    @Test
    fun validatesInclusiveBounds() {
        assertTrue(WorkshopDimensionPolicy.isValid(50))
        assertTrue(WorkshopDimensionPolicy.isValid(180))
        assertFalse(WorkshopDimensionPolicy.isValid(49))
        assertFalse(WorkshopDimensionPolicy.isValid(181))
    }
    @Test
    fun dimensionCatalogOnlyOffersVisibleAndEditableComponents() {
        assertEquals(
            listOf("toolbar", "access", "keyboard", "tabs"),
            WorkshopCatalog.sizeComponents.map { it.key }
        )
        val categorySelector = WorkshopCatalog.sizeComponents.first { it.key == "tabs" }
        assertTrue(categorySelector.label.contains("categoria", ignoreCase = true))
    }

}
