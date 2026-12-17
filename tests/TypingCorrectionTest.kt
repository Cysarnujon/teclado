package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TypingCorrectionTest {
    private val portuguese = TypingLanguageCatalog.correctionsFor("Português")

    @Test
    fun portugueseAccentCorrectionsComeFromTheExplicitMap() {
        assertEquals("não", portuguese["nao"])
        assertEquals("você", portuguese["voce"])
        assertEquals("vocês", portuguese["voces"])
        assertEquals("também", portuguese["tambem"])
        assertEquals("já", portuguese["ja"])
        assertEquals("até", portuguese["ate"])
        assertEquals("porém", portuguese["porem"])
        assertEquals("então", portuguese["entao"])
    }

    @Test
    fun ambiguousOrValidPortugueseWordsAreNotAutoCorrected() {
        // Têm forma válida sem acento: corrigir sozinho trocaria palavra certa.
        listOf("sera", "para", "esta", "so", "sao", "e").forEach {
            assertNull("não deve mapear $it", portuguese[it])
        }
        listOf("casa", "trabalho", "você", "não").forEach {
            assertNull("palavra normal não deve ser corrigida: $it", portuguese[it])
        }
    }

    @Test
    fun foldingMakesAccentlessTextMatchAccentedDictionary() {
        assertEquals(TypingTextAlgorithms.foldWord("não"), TypingTextAlgorithms.foldWord("nao"))
        assertEquals(TypingTextAlgorithms.foldWord("você"), TypingTextAlgorithms.foldWord("voce"))
    }

    @Test
    fun autoCorrectionsExcludeAbbreviations() {
        val auto = TypingLanguageCatalog.autoCorrectionsFor("Português")
        assertEquals("não", auto["nao"])
        assertEquals("você", auto["voce"])
        // Abreviações continuam como sugestão, mas não auto-corrigem no espaço.
        listOf("vc", "pq", "tb", "obg", "naum", "q").forEach {
            assertNull("abreviação $it não deve auto-corrigir", auto[it])
            assertTrue("sugestão de $it deve existir", portuguese.containsKey(it))
        }
    }

    @Test
    fun plausiblePortugueseFilterRejectsCorruptedAndEnglishForms() {
        listOf("não", "você", "casa", "freqüência", "ok", "show", "me", "no").forEach {
            assertTrue("deve aceitar $it", TypingLanguageCatalog.isPlausiblePortugueseWord(it))
        }
        listOf("năo", "vocę", "señor", "the", "you", "and", "fräulein", "µé").forEach {
            assertFalse("deve rejeitar $it", TypingLanguageCatalog.isPlausiblePortugueseWord(it))
        }
    }

    @Test
    fun parsesFrequencyWordLinesIgnoringNoiseAndDuplicates() {
        val parsed = TypingLanguageCatalog.parseFrequencyWords(
            sequenceOf(
                "que 15044152",
                "não 12169729",
                "năo 12000000",
                "the 89783",
                "",
                "so-frequencia-sem-palavra",
                "casa abc",
                "Casa 500",
                "casa 400",
                "x 10",
                "  de   9999  "
            )
        )
        assertEquals(
            listOf("que" to 15044152, "não" to 12169729, "casa" to 500, "de" to 9999),
            parsed
        )
    }

    @Test
    fun uniqueCloseCandidateOnlyAcceptsASingleOneEditOption() {
        // Um único candidato a 1 edição: aceita.
        assertEquals("receber", TypingTextAlgorithms.uniqueCloseCandidate("recbeer", listOf("receber", "vender")))
        // Duas alternativas igualmente plausíveis: não escolhe.
        assertNull(TypingTextAlgorithms.uniqueCloseCandidate("casa", listOf("caso", "cama")))
        // Curta demais: nunca corrige.
        assertNull(TypingTextAlgorithms.uniqueCloseCandidate("j", listOf("ja")))
        // Sem candidato próximo: null.
        assertNull(TypingTextAlgorithms.uniqueCloseCandidate("trabalho", listOf("vender")))
    }

    @Test
    fun foldedIndexGroupsWordsPreservingOrder() {
        assertEquals(
            mapOf("nao" to listOf("não", "nao"), "casa" to listOf("casa")),
            TypingLanguageCatalog.foldedIndex(listOf("não", "nao", "casa"))
        )
    }

    @Test
    fun ranksSuggestionsByLengthThenLearnedThenFrequency() {
        val words = listOf("casamento", "casa", "casinha", "caso")
        val learned = mapOf("casinha" to 3)
        val frequency = mapOf("caso" to 900, "casa" to 500, "casamento" to 10000, "casinha" to 1)
        assertEquals(
            listOf("caso", "casa", "casinha", "casamento"),
            TypingTextAlgorithms.rankSuggestions(
                words,
                { learned[it] ?: 0 },
                { frequency[it] ?: 0 }
            )
        )
        // Empate total mantém a ordem de entrada (sort estável).
        assertEquals(
            listOf("b", "a"),
            TypingTextAlgorithms.rankSuggestions(listOf("b", "a"), { 0 }, { 0 })
        )
    }
}
