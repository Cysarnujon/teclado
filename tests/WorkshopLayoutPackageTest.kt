package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WorkshopLayoutPackageCodecTest {
    private val layers = (0..4).associateWith { layer ->
        listOf(listOf("a", "b", "c"), listOf("⇧", "d", "⌫"))
    }
    private val widths = mapOf("0|a" to 125, "4|0" to 90)
    private val heights = mapOf("0|a" to 52)
    private val actions = mapOf("⭐" to WorkshopCustomKeyAction("insert_text", "Olá"))

    @Test
    fun roundTripsAllLayersDimensionsAndSafeActions() {
        val sourceLayers = layers.toMutableMap().apply {
            put(0, listOf(listOf("a", "b", "⭐")))
        }
        val encoded = WorkshopLayoutPackageCodec.encode("Meu layout", sourceLayers, widths, heights, actions)
        val decoded = WorkshopLayoutPackageCodec.decode(encoded)
        assertEquals("Meu layout", decoded.name)
        assertEquals(sourceLayers, decoded.layers)
        assertEquals(widths, decoded.widths)
        assertEquals(heights, decoded.heights)
        assertEquals(actions, decoded.customActions)
    }

    @Test
    fun normalizesSingleLetterActionAndDimensionReferences() {
        val sourceLayers = mapOf(0 to listOf(listOf("X")))
        val encoded = WorkshopLayoutPackageCodec.encode(
            "Single letter",
            sourceLayers,
            mapOf("0|X" to 125),
            emptyMap(),
            mapOf("X" to WorkshopCustomKeyAction("insert_text", "Olá"))
        )
        val decoded = WorkshopLayoutPackageCodec.decode(encoded)
        assertEquals(125, decoded.widths["0|x"])
        assertEquals(WorkshopCustomKeyAction("insert_text", "Olá"), decoded.customActions["x"])
    }

    @Test
    fun rejectsUnknownFormatAndVersion() {
        val wrongFormat = """{"format":"other","version":1,"layers":{"0":[["a"]]}}"""
        val wrongVersion = """{"format":"teclado-pro-layout","version":99,"layers":{"0":[["a"]]}}"""
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(wrongFormat) }
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(wrongVersion) }
    }

    @Test
    fun rejectsInvalidLabelsAndDimensions() {
        val invalidLabel = """{"format":"teclado-pro-layout","version":1,"layers":{"0":[["bad key"]]}}"""
        val invalidWidth = """{"format":"teclado-pro-layout","version":1,"layers":{"0":[["a"]]},"_widths":{"0|a":999}}"""
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(invalidLabel) }
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(invalidWidth) }
    }

    @Test
    fun rejectsUnknownOrUnboundCustomActions() {
        val unsafe = """{"format":"teclado-pro-layout","version":1,"layers":{"0":[["a"]]},"_customActions":{"a":{"type":"run_shell","value":"x"}}}"""
        val orphan = """{"format":"teclado-pro-layout","version":1,"layers":{"0":[["a"]]},"_customActions":{"b":{"type":"insert_text","value":"x"}}}"""
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(unsafe) }
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode(orphan) }
    }

    @Test
    fun rejectsEmptyOrOversizedPackages() {
        assertThrows(IllegalArgumentException::class.java) { WorkshopLayoutPackageCodec.decode("") }
        assertThrows(IllegalArgumentException::class.java) {
            WorkshopLayoutPackageCodec.decode(" ".repeat(256_001))
        }
    }
}
