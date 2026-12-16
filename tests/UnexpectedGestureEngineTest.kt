package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UnexpectedGestureEngineTest {
    @Test fun selectsVowelAccentBySwipeDirection() {
        // 8 direções distintas, cada uma mapeando para um índice diferente
        assertEquals("á", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, -50f, 20f))   // cima
        assertEquals("à", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, -50f, 20f))  // cima-direita
        assertEquals("â", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, 0f, 20f))    // direita
        assertEquals("ã", UnexpectedGestureEngine.resolve("a", 0f, 0f, 50f, 50f, 20f))   // baixo-direita
        assertEquals("ä", UnexpectedGestureEngine.resolve("a", 0f, 0f, 0f, 50f, 20f))    // baixo
        assertEquals("å", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, 50f, 20f))  // baixo-esquerda
        assertEquals("æ", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, 0f, 20f))   // esquerda
        assertEquals("ā", UnexpectedGestureEngine.resolve("a", 0f, 0f, -50f, -50f, 20f)) // cima-esquerda
    }

    @Test fun supportsUppercaseKeys() {
        assertEquals("Á", UnexpectedGestureEngine.resolve("A", 0f, 0f, 0f, -50f, 20f))
        assertEquals("À", UnexpectedGestureEngine.resolve("A", 0f, 0f, 50f, -50f, 20f))
    }

    @Test fun supportsMoreKeys() {
        assertEquals("ç", UnexpectedGestureEngine.resolve("c", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ñ", UnexpectedGestureEngine.resolve("n", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ß", UnexpectedGestureEngine.resolve("s", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ł", UnexpectedGestureEngine.resolve("l", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ż", UnexpectedGestureEngine.resolve("z", 0f, 0f, 50f, 0f, 20f))
    }

    @Test fun ignoresShortGesturesAndUnsupportedKeys() {
        assertNull(UnexpectedGestureEngine.resolve("a", 0f, 0f, 5f, 5f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("7", 0f, 0f, 50f, 0f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("7", 0f, 0f, 50f, 50f, 20f))
    }

    @Test fun completesPreviouslyMissingConsonants() {
        // cima = índice 0; direita = índice 2; baixo = índice 4 (onde existir)
        assertEquals("ƀ", UnexpectedGestureEngine.resolve("b", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ɓ", UnexpectedGestureEngine.resolve("b", 0f, 0f, 50f, -50f, 20f))
        assertEquals("Ƀ", UnexpectedGestureEngine.resolve("B", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ƒ", UnexpectedGestureEngine.resolve("f", 0f, 0f, 0f, -50f, 20f))
        assertEquals("Ƒ", UnexpectedGestureEngine.resolve("F", 0f, 0f, 0f, -50f, 20f))
        assertEquals("µ", UnexpectedGestureEngine.resolve("m", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ɱ", UnexpectedGestureEngine.resolve("m", 0f, 0f, 50f, 0f, 20f))
        assertEquals("¶", UnexpectedGestureEngine.resolve("p", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ƥ", UnexpectedGestureEngine.resolve("p", 0f, 0f, 50f, -50f, 20f))
        assertEquals("¿", UnexpectedGestureEngine.resolve("q", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ɋ", UnexpectedGestureEngine.resolve("q", 0f, 0f, 50f, -50f, 20f))
        assertEquals("ŧ", UnexpectedGestureEngine.resolve("t", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ť", UnexpectedGestureEngine.resolve("t", 0f, 0f, 50f, 0f, 20f))
        assertEquals("þ", UnexpectedGestureEngine.resolve("t", 0f, 0f, 50f, 50f, 20f))
        assertEquals("ṽ", UnexpectedGestureEngine.resolve("v", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ʋ", UnexpectedGestureEngine.resolve("v", 0f, 0f, 50f, 0f, 20f))
        assertEquals("Ṽ", UnexpectedGestureEngine.resolve("V", 0f, 0f, 0f, -50f, 20f))
    }

    @Test fun everyLetterHasDirectionalAndLongPressAlternatives() {
        ('a'..'z').forEach { lower ->
            val key = lower.toString()
            assertEquals("sem alternativas p/ $key", true, UnexpectedGestureEngine.hasAlternatives(key))
            val alternatives = UnexpectedGestureEngine.alternativesFor(key)
            assertEquals("long-press vazio p/ $key", false, alternatives.isEmpty())
            // Consistência: a 1ª alternativa (long-press) é a do gesto para cima.
            assertEquals(alternatives.first(), UnexpectedGestureEngine.resolve(key, 0f, 0f, 0f, -50f, 20f))
            val upper = lower.uppercaseChar().toString()
            // Caixa consistente entre minúscula/maiúscula (ß usa ẞ no mapa, não "SS").
            val expectedUpperFirst = if (alternatives.first() == "ß") "ẞ"
                else alternatives.first().first().uppercaseChar().toString()
            assertEquals(expectedUpperFirst, UnexpectedGestureEngine.alternativesFor(upper).firstOrNull())
        }
    }

    @Test fun cornerGlyphsCoverAllEightDirectionsForFullVowel() {
        val expected = listOf(
            0 to "á", 1 to "à", 2 to "â", 3 to "ã",
            4 to "ä", 5 to "å", 6 to "æ", 7 to "ā"
        )
        assertEquals(expected, UnexpectedGestureEngine.cornerGlyphsFor("a"))
        // Cada posição desenhada é exatamente o caractere do gesto naquela direção.
        val vectors = listOf(
            0f to -50f, 50f to -50f, 50f to 0f, 50f to 50f,
            0f to 50f, -50f to 50f, -50f to 0f, -50f to -50f
        )
        expected.forEach { (direction, glyph) ->
            val (dx, dy) = vectors[direction]
            assertEquals(glyph, UnexpectedGestureEngine.resolve("a", 0f, 0f, dx, dy, 20f))
        }
    }

    @Test fun cornerGlyphsOnlyIncludeDirectionsWithAlternatives() {
        assertEquals(listOf(0 to "ƒ"), UnexpectedGestureEngine.cornerGlyphsFor("f"))
        assertEquals(
            listOf(0 to "ç", 1 to "Ç", 2 to "ć", 3 to "ĉ", 4 to "ċ", 5 to "č"),
            UnexpectedGestureEngine.cornerGlyphsFor("c")
        )
        assertEquals(listOf(0 to "ķ"), UnexpectedGestureEngine.cornerGlyphsFor("k"))
    }

    @Test fun cornerGlyphsRespectCaseAndEmptyWithoutMap() {
        assertEquals(0 to "Á", UnexpectedGestureEngine.cornerGlyphsFor("A").first())
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("E").size)
        assertEquals(listOf(0 to "Ƒ"), UnexpectedGestureEngine.cornerGlyphsFor("F"))
        listOf("7", " ", "?123", "ESPAÇO", "á", "⌫").forEach { key ->
            assertEquals("sem mapa p/ '$key'", emptyList<Pair<Int, String>>(), UnexpectedGestureEngine.cornerGlyphsFor(key))
        }
    }

    @Test fun cornerGlyphsMatchGestureMapForEveryLetter() {
        ('a'..'z').forEach { lower ->
            listOf(lower.toString(), lower.uppercaseChar().toString()).forEach { key ->
                val glyphs = UnexpectedGestureEngine.cornerGlyphsFor(key)
                assertEquals(
                    "glifos divergem do mapa p/ $key",
                    UnexpectedGestureEngine.alternativesFor(key),
                    glyphs.map { it.second }
                )
                assertEquals(
                    "direções não sequenciais p/ $key",
                    glyphs.indices.toList(),
                    glyphs.map { it.first }
                )
            }
        }
    }
}
