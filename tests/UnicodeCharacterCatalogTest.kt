package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class UnicodeCharacterCatalogTest {
    @Test fun parsesUnicodeRecordAndBuildsGlyph() {
        val entry = UnicodeCharacterCatalog.parseLine("0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin")
        assertNotNull(entry)
        assertEquals("A", entry!!.value)
        assertEquals("0041", entry.hex)
        assertEquals("Latin", entry.script)
    }

    @Test fun showsPlaceholderForNonPrintingAndCombiningCharacters() {
        val control = UnicodeCharacterCatalog.parseLine("0000\tNULL\tCc\tBasic Latin\tCommon")!!
        val mark = UnicodeCharacterCatalog.parseLine("0301\tCOMBINING ACUTE ACCENT\tMn\tCombining Diacritical Marks\tInherited")!!
        assertEquals("⟨0000⟩", control.displayGlyph)
        assertEquals("◌́", mark.displayGlyph)
    }

    @Test fun keepsPrivateUseCharactersAvailable() {
        val privateUse = UnicodeCharacterCatalog.parseLine(
            "E000\tPRIVATE USE-E000\tCo\tPrivate Use Area\tUnknown"
        )!!
        assertEquals(0xE000, privateUse.codePoint)
        assertEquals("⟨E000⟩", privateUse.displayGlyph)
        assertEquals(1, UnicodeCharacterCatalog.page(listOf(privateUse), "Todos", false, "", 0).total)
    }

    @Test fun filtersByBlockAndSearchesNamesAndCodePoints() {
        val entries = listOf(
            UnicodeCharacterCatalog.parseLine("0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin")!!,
            UnicodeCharacterCatalog.parseLine("03A9\tGREEK CAPITAL LETTER OMEGA\tLu\tGreek and Coptic\tGreek")!!
        )
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Basic Latin",false,"",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Todos",false,"OMEGA",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Basic Latin",false,"OMEGA",0).total)
        assertEquals(1, UnicodeCharacterCatalog.page(entries,"Todos",false,"U+03A9",0).total)
        assertTrue(UnicodeCharacterCatalog.groupNames(entries,false).contains("Greek and Coptic"))
    }

    @Test fun buildsCategoryNavigationWithCountsInitialsAndNeighbours() {
        val entries = listOf(
            UnicodeCharacterCatalog.parseLine("0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin")!!,
            UnicodeCharacterCatalog.parseLine("0042\tLATIN CAPITAL LETTER B\tLu\tBasic Latin\tLatin")!!,
            UnicodeCharacterCatalog.parseLine("03A9\tGREEK CAPITAL LETTER OMEGA\tLu\tGreek and Coptic\tGreek")!!,
            UnicodeCharacterCatalog.parseLine("2190\tLEFTWARDS ARROW\tSm\tArrows\tCommon")!!
        )
        val blocks = UnicodeCharacterCatalog.groupCounts(entries, byScript = false)
        assertEquals(listOf("Arrows", "Basic Latin", "Greek and Coptic"), blocks.map { it.name })
        assertEquals(2, blocks.first { it.name == "Basic Latin" }.count)
        assertEquals(listOf("A", "B", "G"), UnicodeCharacterCatalog.categoryInitials(blocks))
        assertEquals(
            listOf("Basic Latin"),
            UnicodeCharacterCatalog.filterByInitial(blocks, "B").map { it.name }
        )
        assertEquals(blocks, UnicodeCharacterCatalog.filterByInitial(blocks, ""))
        assertEquals(
            "Greek and Coptic",
            UnicodeCharacterCatalog.adjacentCategory(blocks, "Basic Latin", 1)?.name
        )
        assertNull(UnicodeCharacterCatalog.adjacentCategory(blocks, "Arrows", -1))
        assertNull(UnicodeCharacterCatalog.adjacentCategory(blocks, "Inexistente", 1))
        // Iniciais acentuadas das categorias antigas caem na letra sem acento.
        assertEquals("A", UnicodeCharacterCatalog.categoryInitial("Árabes"))
        assertEquals("#", UnicodeCharacterCatalog.categoryInitial("★ Favoritos"))
    }

    @Test fun loadsBatchesInterningGroupsAndDroppingNamesWhenRequested() {
        val tsv = listOf(
            "0041\tLATIN CAPITAL LETTER A\tLu\tBasic Latin\tLatin",
            "0042\tLATIN CAPITAL LETTER B\tLu\tBasic Latin\tLatin"
        ).joinToString("\n")
        val compressed = ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(tsv.toByteArray(Charsets.UTF_8)) }
        }.toByteArray()
        val loaded = mutableListOf<UnicodeCharacterCatalog.Entry>()
        val total = UnicodeCharacterCatalog.loadBatches(
            ByteArrayInputStream(compressed), batchSize = 128, retainNames = false
        ) { batch, _ -> loaded.addAll(batch) }
        assertEquals(2, total)
        assertEquals(listOf("", ""), loaded.map { it.name })
        // Mesma instância para bloco/escrita/categoria repetidos (economia de memória).
        assertTrue(loaded[0].block === loaded[1].block)
        assertTrue(loaded[0].script === loaded[1].script)
        assertTrue(loaded[0].generalCategory === loaded[1].generalCategory)
    }

    @Test fun loadsPlainTsvAsPackagedByAapt() {
        // Dentro do APK o AAPT entrega o catálogo descompactado (.tsv puro).
        val tsv = "2192\tRIGHTWARDS ARROW\tSm\tArrows\tCommon"
        val loaded = mutableListOf<UnicodeCharacterCatalog.Entry>()
        val total = UnicodeCharacterCatalog.loadBatches(
            ByteArrayInputStream(tsv.toByteArray(Charsets.UTF_8)),
            batchSize = 128, retainNames = false
        ) { batch, _ -> loaded.addAll(batch) }
        assertEquals(1, total)
        assertEquals(0x2192, loaded.single().codePoint)
        assertEquals("Arrows", loaded.single().block)
    }

    @Test fun chartCategoriesFollowUnicodeChartsPage() {
        val categories = UnicodeChartCatalog.categories
        assertTrue(categories.size > 300)
        assertEquals("European Scripts", categories.first().section)
        assertEquals("Armenian", categories.first().chartName)
        // Nome do chart difere do nome do bloco em alguns casos.
        assertEquals("Greek", UnicodeChartCatalog.chartNameForBlock("Greek and Coptic"))
        assertEquals("Basic Latin (ASCII)", UnicodeChartCatalog.chartNameForBlock("Basic Latin"))
        // Sem blocos duplicados.
        assertEquals(categories.size, categories.map { it.block }.distinct().size)
    }

    @Test fun normalizeForSearchIgnoresCaseAndAccents() {
        assertEquals("egipcios", UnicodeCharacterCatalog.normalizeForSearch("Egípcios"))
        assertEquals("arrows", UnicodeCharacterCatalog.normalizeForSearch("  Arrows "))
    }
}
