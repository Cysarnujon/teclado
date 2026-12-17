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
        assertNull(UnexpectedGestureEngine.resolve("á", 0f, 0f, 50f, 0f, 20f))
        assertNull(UnexpectedGestureEngine.resolve("á", 0f, 0f, 50f, 50f, 20f))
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
        assertEquals("ƥ", UnexpectedGestureEngine.resolve("p", 0f, 0f, 0f, -50f, 20f))
        assertEquals("ṗ", UnexpectedGestureEngine.resolve("p", 0f, 0f, 50f, -50f, 20f))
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
        // Mapa completo: as 8 direções de toda tecla do substrato.
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("f").size)
        assertEquals(0 to "ƒ", UnexpectedGestureEngine.cornerGlyphsFor("f").first())
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("c").size)
        assertEquals(0 to "ç", UnexpectedGestureEngine.cornerGlyphsFor("c").first())
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("k").size)
        assertEquals(0 to "ķ", UnexpectedGestureEngine.cornerGlyphsFor("k").first())
    }

    @Test fun cornerGlyphsRespectCaseAndEmptyWithoutMap() {
        assertEquals(0 to "Á", UnexpectedGestureEngine.cornerGlyphsFor("A").first())
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("E").size)
        assertEquals(0 to "Ƒ", UnexpectedGestureEngine.cornerGlyphsFor("F").first())
        assertEquals(8, UnexpectedGestureEngine.cornerGlyphsFor("F").size)
        listOf(" ", "?123", "ESPAÇO", "á", "⌫").forEach { key ->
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

    @Test fun cornerOverrideWinsOverDefaultOnlyAtItsCorner() {
        val overrides = mapOf("a" to listOf("★", "", "", ""))
        // Sup. esquerdo = direção 7 (cima-esquerda)
        assertEquals("★", UnexpectedGestureEngine.resolveWithCornerOverrides("a", 0f, 0f, -50f, -50f, 20f, overrides))
        assertEquals("★", UnexpectedGestureEngine.resolveWithCornerOverrides("A", 0f, 0f, -50f, -50f, 20f, overrides))
        // Sup. direito e cardinal seguem o padrão
        assertEquals("à", UnexpectedGestureEngine.resolveWithCornerOverrides("a", 0f, 0f, 50f, -50f, 20f, overrides))
        assertEquals("á", UnexpectedGestureEngine.resolveWithCornerOverrides("a", 0f, 0f, 0f, -50f, 20f, overrides))
    }

    @Test fun emptyCornerFieldFallsBackToDefault() {
        val overrides = mapOf("a" to listOf("", "✿", "", ""))
        assertEquals("ā", UnexpectedGestureEngine.resolveWithCornerOverrides("a", 0f, 0f, -50f, -50f, 20f, overrides))
        assertEquals("✿", UnexpectedGestureEngine.resolveWithCornerOverrides("a", 0f, 0f, 50f, -50f, 20f, overrides))
        assertEquals(emptyMap<String, List<String>>(), UnexpectedGestureEngine.decodeCornerOverrides(emptySet()))
    }

    @Test fun cornersDoNotMixAndCustomWorksWithoutDefault() {
        val overrides = mapOf("f" to listOf("TL", "TR", "BL", "BR"))
        assertEquals("TL", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, -50f, -50f, 20f, overrides))
        assertEquals("TR", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 50f, -50f, 20f, overrides))
        assertEquals("BL", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, -50f, 50f, 20f, overrides))
        assertEquals("BR", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 50f, 50f, 20f, overrides))
        // Cardinal direita segue o mapa (em vez de nulo, o 3º glifo do "f").
        assertEquals("ƒ", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 0f, -50f, 20f, overrides))
        assertEquals("f\u0301", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 50f, 0f, 20f, overrides))
        // Sem override, comportamento atual intacto
        assertEquals("ƒ", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 0f, -50f, 20f, emptyMap()))
        assertEquals("ḟ", UnexpectedGestureEngine.resolveWithCornerOverrides("f", 0f, 0f, 50f, -50f, 20f, emptyMap()))
    }

    @Test fun effectiveGlyphsAndAlternativesApplyCustomCorners() {
        val overrides = mapOf("a" to listOf("★", "", "", "♥"), "f" to listOf("", "»", "", ""))
        val glyphs = UnexpectedGestureEngine.effectiveCornerGlyphs("a", overrides).toMap()
        assertEquals("★", glyphs[7])
        assertEquals("♥", glyphs[3])
        assertEquals("à", glyphs[1])

        val fGlyphs = UnexpectedGestureEngine.effectiveCornerGlyphs("f", overrides).toMap()
        assertEquals("ƒ", fGlyphs[0])
        assertEquals("»", fGlyphs[1])

        val alternatives = UnexpectedGestureEngine.effectiveAlternatives("a", overrides)
        assertEquals(8, alternatives.size)
        assertEquals("★", alternatives.last())
        assertEquals(false, alternatives.contains("ā"))
        val fAlternatives = UnexpectedGestureEngine.effectiveAlternatives("f", overrides)
        assertEquals(8, fAlternatives.size)
        assertEquals("ƒ", fAlternatives.first())
        assertEquals("»", fAlternatives[1])
    }

    @Test fun cornerOverridesRoundTripThroughCodec() {
        val overrides = mapOf(
            "a" to listOf("★", "", "x|y", ""),
            "B" to listOf("", "", "", "🎉")
        )
        val decoded = UnexpectedGestureEngine.decodeCornerOverrides(
            UnexpectedGestureEngine.encodeCornerOverrides(overrides)
        )
        assertEquals(listOf("★", "", "x|y", ""), decoded["a"])
        assertEquals(listOf("", "", "", "🎉"), decoded["b"])
        assertEquals(
            mapOf("a" to listOf("★", "", "x|y", ""), "b" to listOf("", "", "", "🎉")),
            decoded
        )
        assertEquals(
            mapOf("a" to listOf("★", "", "", "")),
            UnexpectedGestureEngine.decodeCornerOverrides(setOf("lixo", "a|x|★", "a|9|★", "a|0|", "a|0|★"))
        )
    }

    @Test fun directionOverridesRoundTripThroughCodec() {
        val overrides = mapOf(
            "a" to listOf("↑x", "", "→x", "", "", "", "", "↖x"),
            "B" to listOf("", "", "", "", "↓x", "", "", "")
        )
        val decoded = UnexpectedGestureEngine.decodeDirectionOverrides(
            UnexpectedGestureEngine.encodeDirectionOverrides(overrides)
        )
        assertEquals(listOf("↑x", "", "→x", "", "", "", "", "↖x"), decoded["a"])
        assertEquals(listOf("", "", "", "", "↓x", "", "", ""), decoded["b"])
        assertEquals(
            mapOf("a" to listOf("★", "", "", "", "", "", "", "")),
            UnexpectedGestureEngine.decodeDirectionOverrides(
                setOf("lixo", "a|x|★", "a|8|★", "a|-1|★", "a|0|", "a|0|★")
            )
        )
    }

    @Test fun migrationFromCornerSlotsToDirections() {
        val legacy = mapOf("a" to listOf("TL", "TR", "BL", "BR"), "f" to listOf("", "»", "", ""))
        val migrated = UnexpectedGestureEngine.migrateCornerOverrides(legacy)
        assertEquals(listOf("", "TR", "", "BR", "", "BL", "", "TL"), migrated["a"])
        assertEquals(listOf("", "»", "", "", "", "", "", ""), migrated["f"])
        // Migrado continua vencendo nos cantos correspondentes.
        assertEquals(
            "TL",
            UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, -50f, -50f, 20f, migrated, uppercaseResult = true)
        )
    }

    @Test fun directionOverrideWinsInAllEightDirections() {
        val overrides = mapOf("a" to listOf("d0", "d1", "d2", "d3", "d4", "d5", "d6", "d7"))
        val vectors = listOf(
            0f to -50f, 50f to -50f, 50f to 0f, 50f to 50f,
            0f to 50f, -50f to 50f, -50f to 0f, -50f to -50f
        )
        vectors.forEachIndexed { direction, (dx, dy) ->
            assertEquals(
                "d$direction",
                UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, dx, dy, 20f, overrides, uppercaseResult = true)
            )
        }
        // Esparsa: override em direção sem default (direita do "f") também vale.
        val sparse = mapOf("f" to listOf("", "", "→f", "", "", "", "", ""))
        assertEquals("→f", UnexpectedGestureEngine.resolveGestureValue("f", 0f, 0f, 50f, 0f, 20f, sparse, uppercaseResult = false))
        assertEquals("f\u0301", UnexpectedGestureEngine.resolveGestureValue("f", 0f, 0f, 50f, 0f, 20f, emptyMap(), uppercaseResult = false))
    }

    @Test fun emptyCardinalFallsBackToDefaultAndOverrideIsVerbatim() {
        val overrides = mapOf("a" to listOf("", "", "", "", "", "", "", "sol"))
        // Cardinal (cima) sem override: default, com maiusculização do Shift.
        assertEquals("Á", UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, 0f, -50f, 20f, overrides, uppercaseResult = true))
        assertEquals("á", UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, 0f, -50f, 20f, overrides, uppercaseResult = false))
        // Override diagonal: verbatim, mesmo com Shift ligado.
        assertEquals("sol", UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, -50f, -50f, 20f, overrides, uppercaseResult = true))
        // Sem override algum, o comportamento atual fica intacto.
        assertEquals("Á", UnexpectedGestureEngine.resolveGestureValue("a", 0f, 0f, 0f, -50f, 20f, emptyMap(), uppercaseResult = true))
    }

    @Test fun effectiveGlyphsAndAlternativesCoverEightDirections() {
        val overrides = mapOf("a" to listOf("↑!", "", "", "", "", "", "", "↖!"))
        val glyphs = UnexpectedGestureEngine.effectiveGlyphs("a", overrides).toMap()
        assertEquals(8, glyphs.size)
        assertEquals("↑!", glyphs[0])
        assertEquals("↖!", glyphs[7])
        assertEquals("â", glyphs[2])

        val fGlyphs = UnexpectedGestureEngine.effectiveGlyphs(
            "f", mapOf("f" to listOf("", "", "→f", "", "", "", "", ""))
        ).toMap()
        assertEquals(8, fGlyphs.size)
        assertEquals("ƒ", fGlyphs[0])
        assertEquals("→f", fGlyphs[2])

        val alternatives = UnexpectedGestureEngine.effectiveGestureAlternatives("a", overrides)
        assertEquals(8, alternatives.size)
        assertEquals("↑!", alternatives.first())
        assertEquals("↖!", alternatives.last())
        val fAlternatives = UnexpectedGestureEngine.effectiveGestureAlternatives(
            "f", mapOf("f" to listOf("", "", "→f", "", "", "", "", ""))
        )
        assertEquals(8, fAlternatives.size)
        assertEquals("ƒ", fAlternatives.first())
        assertEquals("→f", fAlternatives[2])
    }

    @Test fun longPressOverridesRoundTripThroughCodec() {
        val overrides = mapOf(
            "a" to listOf("sol", "x|y", "🎉"),
            "B" to listOf("★")
        )
        val decoded = UnexpectedGestureEngine.decodeLongPressOverrides(
            UnexpectedGestureEngine.encodeLongPressOverrides(overrides)
        )
        assertEquals(listOf("sol", "x|y", "🎉"), decoded["a"])
        assertEquals(listOf("★"), decoded["b"])
        // Chave "|" não quebra o parse graças ao prefixo de tamanho.
        val pipeKey = UnexpectedGestureEngine.decodeLongPressOverrides(
            UnexpectedGestureEngine.encodeLongPressOverrides(mapOf("|" to listOf("§")))
        )
        assertEquals(listOf("§"), pipeKey["|"])
        assertEquals(
            mapOf("a" to listOf("sol")),
            UnexpectedGestureEngine.decodeLongPressOverrides(
                setOf("lixo", "x|a|0|sol", "1|a|z|sol", "1|a|0|", "1|a|0|sol", "9|curto|0|sol")
            )
        )
    }

    @Test fun longPressCustomListWinsEntirelyOverDefaults() {
        val directionOverrides = mapOf("a" to listOf("", "", "", "", "", "", "", "TL"))
        val longPressOverrides = mapOf("a" to listOf("um", "dois"))
        // Com custom do Tipo 1: lista inteira dele, sem a diagonal customizada junto.
        assertEquals(
            listOf("um", "dois"),
            UnexpectedGestureEngine.longPressAlternativesFor("a", directionOverrides, longPressOverrides)
        )
        // Sem custom (restaurado): default do mapa com a diagonal aplicada.
        val fallback = UnexpectedGestureEngine.longPressAlternativesFor("a", directionOverrides, emptyMap())
        assertEquals("TL", fallback.last())
        assertEquals("á", fallback.first())
        // Lista customizada vazia também volta ao default.
        assertEquals(
            fallback,
            UnexpectedGestureEngine.longPressAlternativesFor(
                "a", directionOverrides, mapOf("a" to emptyList())
            )
        )
    }

    @Test fun longPressCustomRunsCaseRule() {
        val longPressOverrides = mapOf("a" to listOf("x", "★", "ab", "É"))
        // Tecla em caixa alta + item de uma letra minúscula => maiúscula; resto verbatim.
        assertEquals(
            listOf("X", "★", "ab", "É"),
            UnexpectedGestureEngine.longPressAlternativesFor("A", emptyMap(), longPressOverrides)
        )
        // Tecla minúscula: tudo verbatim.
        assertEquals(
            listOf("x", "★", "ab", "É"),
            UnexpectedGestureEngine.longPressAlternativesFor("a", emptyMap(), longPressOverrides)
        )
    }

    @Test fun digitDefaultsAreConsistentAcrossGestureDrawingAndLongPress() {
        assertEquals(
            listOf(
                0 to "!", 1 to "¹", 2 to "₁", 3 to "⅒",
                4 to "①", 5 to "⑴", 6 to "１", 7 to "Ⅰ"
            ),
            UnexpectedGestureEngine.cornerGlyphsFor("1")
        )
        assertEquals("!", UnexpectedGestureEngine.resolveGestureValue("1", 0f, 0f, 0f, -50f, 20f, emptyMap(), uppercaseResult = false))
        assertEquals(
            listOf("!", "¹", "₁", "⅒", "①", "⑴", "１", "Ⅰ"),
            UnexpectedGestureEngine.longPressAlternativesFor("1", emptyMap(), emptyMap())
        )
        val zeroLongPress = UnexpectedGestureEngine.longPressAlternativesFor("0", emptyMap(), emptyMap())
        assertEquals(")", zeroLongPress.first())
        assertEquals(listOf("⁰", "₀", "↉", "⓪", "⑽", "０", "Ⅹ"), zeroLongPress.drop(1))
        ('0'..'9').forEach { digit ->
            val key = digit.toString()
            assertEquals("dígito $key sem mapa", true, UnexpectedGestureEngine.hasAlternatives(key))
            assertEquals(
                "gesto×long-press divergem p/ $key",
                UnexpectedGestureEngine.effectiveGestureAlternatives(key, emptyMap()),
                UnexpectedGestureEngine.longPressAlternativesFor(key, emptyMap(), emptyMap())
            )
        }
    }

    @Test fun symbolDefaultsMatchGestureDrawingAndLongPress() {
        assertEquals("⸱", UnexpectedGestureEngine.resolveGestureValue(".", 0f, 0f, 50f, 0f, 20f, emptyMap(), uppercaseResult = false))
        assertEquals(
            setOf("…", "⋯", "⸱", "。", "…́", "⁚", "⸳", "、"),
            UnexpectedGestureEngine.longPressAlternativesFor(".", emptyMap(), emptyMap()).toSet()
        )
        assertEquals(
            setOf("‹", ":", ",́", ";", "›", "⸴", "،", "⸲"),
            UnexpectedGestureEngine.longPressAlternativesFor(",", emptyMap(), emptyMap()).toSet()
        )
        assertEquals(
            setOf("⸮", "⁇", "⍰", "？", "﹖", "⁈", "‽", "⸘"),
            UnexpectedGestureEngine.longPressAlternativesFor("?", emptyMap(), emptyMap()).toSet()
        )
        assertEquals(
            setOf("¡", "‼", "⁉", "！", "﹗", "❗", "❕", "⚠"),
            UnexpectedGestureEngine.longPressAlternativesFor("!", emptyMap(), emptyMap()).toSet()
        )
    }

    @Test fun defaultMapIsCompleteAndDisjointAcrossKeys() {
        // Substrato: letras (as 2 caixas), dígitos e todos os símbolos do mapa.
        val substrate = mutableListOf<String>()
        ('a'..'z').forEach { substrate += it.toString(); substrate += it.uppercaseChar().toString() }
        ('0'..'9').forEach { substrate += it.toString() }
        substrate += listOf(
            ".", ",", "?", "!", "@", "#", "$", "_", "&", "-", "+", "(", ")", "/", "\\", "|",
            "•", "√", "π", "÷", "×", "¶", "∆", "£", "¢", "€", "¥", "^", "°", "=", "{", "}",
            "[", "]", "%", "©", "®", "™", "✓", "~", "`", "\"", "'", ":", ";", "*", "−", "º", "ª"
        )
        val glyphOwner = mutableMapOf<String, String>()
        substrate.forEach { key ->
            val alternatives = UnexpectedGestureEngine.alternativesFor(key)
            assertEquals("8 direções p/ $key", 8, alternatives.size)
            assertEquals("sem vazios p/ $key", true, alternatives.none { it.isBlank() })
            assertEquals("sem repetição interna p/ $key", alternatives.size, alternatives.toSet().size)
            alternatives.forEach { glyph ->
                // Mesma letra em outra caixa é a mesma família (base); entre
                // bases distintas, nenhum glifo pode se repetir.
                val previous = glyphOwner.putIfAbsent(glyph.lowercase(), key.lowercase())
                assertEquals("glifo $glyph repetido: $previous x ${key.lowercase()}", null, previous?.takeIf { it != key.lowercase() })
            }
        }
    }

    @Test fun overridesWinOnDigitAndSymbolAndAccessKeysStayEmpty() {
        val digitOverrides = mapOf("1" to listOf("★", "", "", "", "", "", "", ""))
        assertEquals("★", UnexpectedGestureEngine.resolveGestureValue("1", 0f, 0f, 0f, -50f, 20f, digitOverrides, uppercaseResult = true))
        assertEquals("★", UnexpectedGestureEngine.effectiveGlyphs("1", digitOverrides).toMap()[0])
        assertEquals("★", UnexpectedGestureEngine.longPressAlternativesFor("1", digitOverrides, emptyMap()).first())

        val symbolOverrides = mapOf("." to listOf("", "", "★", "", "", "", "", ""))
        assertEquals("★", UnexpectedGestureEngine.resolveGestureValue(".", 0f, 0f, 50f, 0f, 20f, symbolOverrides, uppercaseResult = false))
        assertEquals("…", UnexpectedGestureEngine.resolveGestureValue(".", 0f, 0f, 0f, -50f, 20f, symbolOverrides, uppercaseResult = false))

        listOf("ESPAÇO", "⌫", "?123", "ABC", "↵", "⇧").forEach { key ->
            assertEquals("acesso $key com glifos", emptyList<Pair<Int, String>>(), UnexpectedGestureEngine.effectiveGlyphs(key, emptyMap()))
            assertNull(UnexpectedGestureEngine.resolveGestureValue(key, 0f, 0f, 0f, -50f, 20f, emptyMap(), uppercaseResult = false))
        }
    }

    @Test fun directionCodecHandlesPipeKeyAndLegacyEntries() {
        val overrides = mapOf("|" to listOf("§", "", "", "", "", "", "", ""), "a" to listOf("", "", "", "", "", "", "", "sol"))
        val decoded = UnexpectedGestureEngine.decodeDirectionOverrides(
            UnexpectedGestureEngine.encodeDirectionOverrides(overrides)
        )
        assertEquals(listOf("§", "", "", "", "", "", "", ""), decoded["|"])
        assertEquals(listOf("", "", "", "", "", "", "", "sol"), decoded["a"])
        // Formato clássico gravado antes continua legível.
        assertEquals(
            mapOf("a" to listOf("", "", "", "", "", "", "", "sol")),
            UnexpectedGestureEngine.decodeDirectionOverrides(setOf("a|7|sol"))
        )
    }

    @Test fun editPopupItemIsActionNotText() {
        assertEquals("✎ Editar", UnexpectedGestureEngine.EDIT_POPUP_LABEL)
        assertEquals(true, UnexpectedGestureEngine.isEditPopupIndex(2, 3))
        assertEquals(true, UnexpectedGestureEngine.isEditPopupIndex(0, 1))
        assertEquals(false, UnexpectedGestureEngine.isEditPopupIndex(0, 3))
        assertEquals(false, UnexpectedGestureEngine.isEditPopupIndex(-1, 0))
        // A lista exibida termina em Editar, mas as alternativas digitáveis ficam antes dele.
        val popup = UnexpectedGestureEngine.longPressAlternativesFor("a", emptyMap(), emptyMap()) +
            UnexpectedGestureEngine.EDIT_POPUP_LABEL
        assertEquals(true, UnexpectedGestureEngine.isEditPopupIndex(popup.lastIndex, popup.size))
        assertEquals("á", popup.firstOrNull())
    }

    @Test fun cardinalDirectionAcceptsCommandValue() {
        val commandId = RibbonCommandCatalog.commandId("texto", "Formatação rápida", "Negrito")
        val sentinel = RibbonCommandCatalog.encodeCommandValue(commandId)
        val overrides = mapOf("1" to listOf(sentinel, "", "", "", "", "", "", ""))
        val resolved = UnexpectedGestureEngine.resolveGestureValue(
            "1", 0f, 0f, 0f, -50f, 20f, overrides, uppercaseResult = true
        )
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Comando(commandId),
            RibbonCommandCatalog.resolveShortcutValue(resolved.orEmpty())
        )
        // Codec v2 preserva o sentinela no slot cardinal (direção 0).
        assertEquals(
            sentinel,
            UnexpectedGestureEngine.decodeDirectionOverrides(
                UnexpectedGestureEngine.encodeDirectionOverrides(overrides)
            )["1"]?.getOrNull(0)
        )
        // Glifo desenhado na borda superior é o curto do comando, não o sentinela.
        assertEquals(
            "B",
            RibbonCommandCatalog.displayGlyphForValue(
                sentinel,
                mapOf(commandId to RibbonCommandCatalog.shortGlyphFor("Negrito"))
            )
        )
    }

    @Test fun longPressAppendNeverResurrectsRemovedItem() {
        // Sessão: lista salva [a,b] -> usuário remove "a" -> adiciona "c" -> salva [b,c].
        val working = mutableListOf("a", "b")
        working.removeAt(0)
        val appended = UnexpectedGestureEngine.appendLongPressItem(working, "c")
        assertEquals(listOf("b", "c"), appended)
        // Teto da lista.
        val full = List(UnexpectedGestureEngine.LONG_PRESS_MAX_ITEMS) { "x$it" }
        assertNull(UnexpectedGestureEngine.appendLongPressItem(full, "z"))
        assertEquals(12, UnexpectedGestureEngine.LONG_PRESS_MAX_ITEMS)
    }

    @Test fun longPressPopupHasAccentsForVowelsInBothCases() {
        val lower = UnexpectedGestureEngine.longPressAlternativesFor("a", emptyMap(), emptyMap())
        assertEquals(true, lower.containsAll(listOf("á", "à", "â", "ã", "ä")))
        val upper = UnexpectedGestureEngine.longPressAlternativesFor("A", emptyMap(), emptyMap())
        assertEquals(true, upper.containsAll(listOf("Á", "À", "Â", "Ã", "Ä")))
        listOf("e", "i", "o", "u", "c").forEach { key ->
            assertEquals(false, UnexpectedGestureEngine.longPressAlternativesFor(key, emptyMap(), emptyMap()).isEmpty())
            assertEquals(false, UnexpectedGestureEngine.longPressAlternativesFor(key.uppercase(), emptyMap(), emptyMap()).isEmpty())
        }
    }

    @Test fun specialEscTabDirectionsResolveToKeyActions() {
        assertEquals(android.view.KeyEvent.KEYCODE_ESCAPE, UnexpectedGestureEngine.specialDirectionKeyCode("Q", 5))
        assertEquals(android.view.KeyEvent.KEYCODE_ESCAPE, UnexpectedGestureEngine.specialDirectionKeyCode("q", 5))
        assertEquals(android.view.KeyEvent.KEYCODE_TAB, UnexpectedGestureEngine.specialDirectionKeyCode("A", 6))
        assertEquals(null, UnexpectedGestureEngine.specialDirectionKeyCode("Q", 6))
        assertEquals(null, UnexpectedGestureEngine.specialDirectionKeyCode("A", 5))
        assertEquals(null, UnexpectedGestureEngine.specialDirectionKeyCode("B", 5))

        // Sem override: lista efetiva/Sugestões carrega o sentinela de tecla, nunca texto "Esc"/"Tab".
        val qGlyphs = UnexpectedGestureEngine.effectiveGlyphs("Q", emptyMap()).toMap()
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Key(android.view.KeyEvent.KEYCODE_ESCAPE),
            RibbonCommandCatalog.resolveShortcutValue(qGlyphs[5].orEmpty())
        )
        assertEquals("Esc", RibbonCommandCatalog.displayGlyphForValue(qGlyphs[5].orEmpty(), emptyMap()))
        val aAlternatives = UnexpectedGestureEngine.effectiveGestureAlternatives("A", emptyMap())
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Key(android.view.KeyEvent.KEYCODE_TAB),
            RibbonCommandCatalog.resolveShortcutValue(aAlternatives[6])
        )
        // Glifo desenhado do Tab é o ícone determinístico, não a palavra nem o æ do mapa.
        assertEquals("→|", RibbonCommandCatalog.displayGlyphForValue(aAlternatives[6], emptyMap()))

        // Override do dono na direção especial vence o Esc fixo (desenho e lista).
        val customQ = mapOf("q" to listOf("", "", "", "", "", "★", "", ""))
        assertEquals("★", UnexpectedGestureEngine.effectiveGlyphs("Q", customQ).toMap()[5])
        assertEquals("★", UnexpectedGestureEngine.effectiveGestureAlternatives("q", customQ).lastOrNull {
            RibbonCommandCatalog.resolveShortcutValue(it) is RibbonCommandCatalog.ShortcutValue.Texto && it == "★"
        })

        // Texto comum "Esc" digitado pelo dono continua texto (sem o sentinela PUA).
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Texto("Esc"),
            RibbonCommandCatalog.resolveShortcutValue("Esc")
        )
    }

    @Test fun fnAndCtrlKeyCodesFollowModifierRules() {
        assertEquals(android.view.KeyEvent.KEYCODE_ESCAPE, UnexpectedGestureEngine.fnKeyCodeFor("Q"))
        assertEquals(android.view.KeyEvent.KEYCODE_ESCAPE, UnexpectedGestureEngine.fnKeyCodeFor("q"))
        assertEquals(android.view.KeyEvent.KEYCODE_TAB, UnexpectedGestureEngine.fnKeyCodeFor("A"))
        assertEquals(null, UnexpectedGestureEngine.fnKeyCodeFor("B"))
        assertEquals(null, UnexpectedGestureEngine.fnKeyCodeFor("1"))
        assertEquals(android.view.KeyEvent.KEYCODE_A, UnexpectedGestureEngine.ctrlKeyCodeFor("a"))
        assertEquals(android.view.KeyEvent.KEYCODE_Z, UnexpectedGestureEngine.ctrlKeyCodeFor("Z"))
        assertEquals(android.view.KeyEvent.KEYCODE_5, UnexpectedGestureEngine.ctrlKeyCodeFor("5"))
        assertEquals(android.view.KeyEvent.KEYCODE_COMMA, UnexpectedGestureEngine.ctrlKeyCodeFor(","))
        assertEquals(android.view.KeyEvent.KEYCODE_SEMICOLON, UnexpectedGestureEngine.ctrlKeyCodeFor(";"))
        assertEquals(null, UnexpectedGestureEngine.ctrlKeyCodeFor("!"))
        assertEquals(null, UnexpectedGestureEngine.ctrlKeyCodeFor(" "))
        assertEquals(null, UnexpectedGestureEngine.ctrlKeyCodeFor("CTRL"))
    }

    @Test fun directionOfMatchesGestureSectors() {
        assertEquals(0, UnexpectedGestureEngine.directionOf(0f, -50f))
        assertEquals(1, UnexpectedGestureEngine.directionOf(50f, -50f))
        assertEquals(3, UnexpectedGestureEngine.directionOf(50f, 50f))
        assertEquals(5, UnexpectedGestureEngine.directionOf(-50f, 50f))
        assertEquals(6, UnexpectedGestureEngine.directionOf(-50f, 0f))
    }

    @Test fun semicolonLivesAtCommaBottomRight() {
        assertEquals(
            ";",
            UnexpectedGestureEngine.resolveGestureValue(",", 0f, 0f, 50f, 50f, 20f, emptyMap(), uppercaseResult = false)
        )
        assertEquals(
            true,
            UnexpectedGestureEngine.longPressAlternativesFor(",", emptyMap(), emptyMap()).contains(";")
        )
        assertEquals(true, UnexpectedGestureEngine.hasAlternatives(";"))
    }

    @Test fun wheelOverridesRoundTrip24SlotsWithPipesInValues() {
        val overrides = mapOf(
            "a" to MutableList(24) { "" }.apply { this[0] = "á"; this[13] = "\uE000cmd:bold"; this[23] = "x|y" },
            "Q" to MutableList(24) { "" }.apply { this[5] = "¿" }
        )
        val encoded = UnexpectedGestureEngine.encodeWheelOverrides(overrides)
        // Só slots não-vazios viram entrada (3 + 1).
        assertEquals(4, encoded.size)
        val decoded = UnexpectedGestureEngine.decodeWheelOverrides(encoded)
        assertEquals(setOf("a", "q"), decoded.keys)
        assertEquals("á", decoded["a"]!![0])
        assertEquals("\uE000cmd:bold", decoded["a"]!![13])
        assertEquals("x|y", decoded["a"]!![23])
        assertEquals("¿", decoded["q"]!![5])
        assertEquals("", decoded["q"]!![0])
    }

    @Test fun gridOverridesRoundTrip160Cells() {
        val overrides = mapOf(
            "a" to MutableList(160) { "" }.apply { this[0] = "á"; this[159] = "fim" }
        )
        val encoded = UnexpectedGestureEngine.encodeGridOverrides(overrides)
        assertEquals(2, encoded.size)
        val decoded = UnexpectedGestureEngine.decodeGridOverrides(encoded + "1|a|160|fora")
        assertEquals(160, decoded["a"]!!.size)
        assertEquals("á", decoded["a"]!![0])
        assertEquals("fim", decoded["a"]!![159])
    }

    @Test fun wheelOverrideDecodeIgnoresCorruptedAndOutOfRange() {
        val decoded = UnexpectedGestureEngine.decodeWheelOverrides(
            setOf(
                "1|a|0|x",
                "1|a|24|fora",
                "1|a|abc|nao",
                "sem pipe",
                "9|zzz|1|x",
                "1|a|1|"
            )
        )
        assertEquals(
            mapOf("a" to MutableList(24) { "" }.apply { this[0] = "x" }),
            decoded
        )
    }

    @Test fun moveWheelSlotSwapsAndIsSafe() {
        val slots = MutableList(24) { "" }.apply { this[0] = "a"; this[1] = "b" }
        val moved = UnexpectedGestureEngine.moveWheelSlot(slots, 0, 1)
        assertEquals("b", moved[0])
        assertEquals("a", moved[1])
        assertEquals(slots, UnexpectedGestureEngine.moveWheelSlot(slots, 0, 0))
        assertEquals(slots, UnexpectedGestureEngine.moveWheelSlot(slots, -1, 5))
        assertEquals(slots, UnexpectedGestureEngine.moveWheelSlot(slots, 0, 24))
        // Lista curta é completada com 24 slots.
        assertEquals(24, UnexpectedGestureEngine.moveWheelSlot(listOf("a"), 0, 3).size)
    }
}
