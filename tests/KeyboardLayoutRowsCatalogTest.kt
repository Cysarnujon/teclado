package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardLayoutRowsCatalogTest {
    private fun defaults(
        layer: Int,
        keyboardLayout: String = "QWERTY",
        keyboardLanguage: String = "Português",
        showAccentKey: Boolean = false,
        showLanguageKey: Boolean = false,
        numberRowEnabled: Boolean = true,
        shiftState: Int = 0
    ) = KeyboardLayoutRowsCatalog.defaults(
        layer = layer,
        keyboardLayout = keyboardLayout,
        keyboardLanguage = keyboardLanguage,
        showAccentKey = showAccentKey,
        showLanguageKey = showLanguageKey,
        numberRowEnabled = numberRowEnabled,
        shiftState = shiftState
    )

    @Test
    fun buildsAllFiveRealKeyboardLayers() {
        val layers = (0..4).map { defaults(it) }
        assertTrue(layers.all { it.isNotEmpty() })
        assertTrue(layers[4].flatten().containsAll(listOf("+", "−", "×", "÷", "0")))
    }

    @Test
    fun usesSelectedLetterLayoutAndSpanishExtraKey() {
        val rows = defaults(
            layer = 0,
            keyboardLayout = "AZERTY",
            keyboardLanguage = "Espanhol",
            numberRowEnabled = false
        )
        assertEquals(KeyboardLetterLayoutCatalog.rows("AZERTY")[0], rows[0])
        assertTrue(rows[1].contains("ñ"))
        assertFalse(rows[0].contains("1"))
    }

    @Test
    fun numberRowAndBottomShortcutsFollowPreferences() {
        val rows = defaults(
            layer = 0,
            showAccentKey = true,
            showLanguageKey = true,
            numberRowEnabled = true
        )
        assertEquals("1", rows.first().first())
        // Fileira inferior da camada 0: Ctrl/Fn ocupam os slots de ?123/áé-😀;
        // o idioma continua no terceiro slot quando ligado.
        assertEquals(listOf("CTRL", "FN", "🌐", "ESPAÇO", ".", "↵"), rows.last())
        assertFalse(rows.last().contains("áé"))
        assertFalse(rows.last().contains("?123"))
    }

    @Test
    fun layerZeroBottomRowHasCtrlFnCommaSpaceDotEnterByDefault() {
        val rows = defaults(layer = 0)
        assertEquals(listOf("CTRL", "FN", ",", "ESPAÇO", ".", "↵"), rows.last())
    }

    @Test
    fun shiftStateUppercasesLettersWithoutChangingControlKeys() {
        val rows = defaults(layer = 0, numberRowEnabled = false, shiftState = 1)
        assertEquals("Q", rows[0][0])
        assertEquals("⇧", rows[2][0])
        assertEquals("⌫", rows[2].last())
    }

    @Test
    fun everySymbolLayerOffersEnterKey() {
        (1..4).forEach { layer ->
            assertTrue("camada $layer sem ↵", defaults(layer).flatten().contains("↵"))
        }
        assertFalse(defaults(4).flatten().contains("SHIFT"))
    }

    @Test
    fun legacyCustomLayerFourWithShiftRemainsAcceptable() {
        val legacy = listOf(
            listOf("+", "1", "2", "3", "%"),
            listOf("−", "4", "5", "6", "ESPAÇO"),
            listOf("×", "7", "8", "9", "⌫"),
            listOf("÷", "ABC", ",", "!?#", "0", "=", ".", "SHIFT")
        )
        assertTrue(WorkshopLayoutEditor.acceptsSavedLayout(legacy))
        assertEquals(legacy, WorkshopLayoutEditor.resolveSavedLayout(defaults(4), legacy))
    }

    @Test
    fun favoriteCharactersRoundTripPreservesOrderEmojiAndDelimiter() {
        val favorites = listOf("😀", "❤️", "a|b", "★")
        val encoded = KeyboardCharacterCatalog.encodeFavoriteCharacters(favorites)

        assertEquals(favorites, KeyboardCharacterCatalog.decodeFavoriteCharacters(encoded))
    }

    @Test
    fun favoriteCharactersDecodeIgnoresCorruptEntries() {
        assertEquals(emptyList<String>(), KeyboardCharacterCatalog.decodeFavoriteCharacters(null))
        assertEquals(emptyList<String>(), KeyboardCharacterCatalog.decodeFavoriteCharacters(emptySet()))
        assertEquals(
            listOf("😀"),
            KeyboardCharacterCatalog.decodeFavoriteCharacters(setOf("sem-indice", "x|😀", "0|😀", "1|"))
        )
    }

    @Test
    fun ribbonTileReopensCategoryOnlyWhenActionKeptDropdownContent() {
        val firstChild = Any()
        assertFalse(
            RibbonCommandCatalog.replacedDropdownContent("", "", firstChild, firstChild, 3, 3)
        )
        assertFalse(
            RibbonCommandCatalog.replacedDropdownContent("", "", null, null, 0, 0)
        )
        assertTrue(
            RibbonCommandCatalog.replacedDropdownContent("", "Assistente de IA", firstChild, firstChild, 3, 3)
        )
        assertTrue(
            RibbonCommandCatalog.replacedDropdownContent("", "", firstChild, Any(), 3, 3)
        )
        assertTrue(
            RibbonCommandCatalog.replacedDropdownContent("", "", firstChild, firstChild, 3, 4)
        )
    }

    @Test
    fun accessKeysShareOneWeightAcrossLayersZeroToThree() {
        val access = listOf("⇧", "⇪", "SHIFT", "⌫", "?123", "123", "1234", "!?#", "ABC", "áé", "😀", "🌐", "=\\<", "↵")
        access.forEach { key ->
            (0..3).forEach { layer ->
                assertEquals(
                    "peso de $key na camada $layer",
                    KeyboardKeyCatalog.ACCESS_WEIGHT,
                    KeyboardKeyCatalog.weightFor(key, layer)
                )
            }
        }
        (0..3).forEach { layer ->
            assertEquals(KeyboardKeyCatalog.SPACE_WEIGHT, KeyboardKeyCatalog.weightFor("ESPAÇO", layer))
            assertEquals(KeyboardKeyCatalog.NORMAL_WEIGHT, KeyboardKeyCatalog.weightFor("Q", layer))
            assertEquals(KeyboardKeyCatalog.NORMAL_WEIGHT, KeyboardKeyCatalog.weightFor("1", layer))
        }
    }

    @Test
    fun dedicatedNumericLayerKeepsDocumentedCalculatorWeights() {
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9").forEach { digit ->
            assertEquals(1.35f, KeyboardKeyCatalog.weightFor(digit, 4))
        }
        listOf("+", "−", "×", "÷").forEach { operator ->
            assertEquals(0.55f, KeyboardKeyCatalog.weightFor(operator, 4))
        }
        assertEquals(1.92f, KeyboardKeyCatalog.weightFor("0", 4))
        assertEquals(0.75f, KeyboardKeyCatalog.weightFor("%", 4))
        assertEquals(0.75f, KeyboardKeyCatalog.weightFor("ESPAÇO", 4))
    }

    @Test
    fun everyLayerContainsItsAccessKeys() {
        val expected = mapOf(
            0 to listOf("CTRL", "FN", ",", "⇧", "⌫", "ESPAÇO", "↵"),
            1 to listOf("ABC", "1234", "ESPAÇO", "↵"),
            2 to listOf("ABC", "ESPAÇO", "↵"),
            3 to listOf("123", "ABC", "ESPAÇO", "↵"),
            4 to listOf("ABC", "!?#", "ESPAÇO", "⌫", "↵")
        )
        expected.forEach { (layer, keys) ->
            val flat = defaults(layer).flatten()
            keys.forEach { key -> assertTrue("camada $layer sem $key", flat.contains(key)) }
        }
    }

    @Test
    fun shortcutSentinelRoundTripsAndPlainTextStaysText() {
        val id = RibbonCommandCatalog.commandId("texto", "Estilos do texto ▾", "Negrito")
        assertEquals("texto|Estilos do texto|Negrito", id)
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Comando(id),
            RibbonCommandCatalog.resolveShortcutValue(RibbonCommandCatalog.encodeCommandValue(id))
        )
        // Texto comum com "cmd:" digitado nunca vira comando (sem o prefixo PUA).
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Texto("cmd:Negrito"),
            RibbonCommandCatalog.resolveShortcutValue("cmd:Negrito")
        )
        assertEquals(
            RibbonCommandCatalog.ShortcutValue.Texto("sol"),
            RibbonCommandCatalog.resolveShortcutValue("sol")
        )
        // ID desconhecido resolve por segurança p/ fallback de glifo.
        val unknown = RibbonCommandCatalog.encodeCommandValue("categoria|Grupo|Não existe")
        assertEquals("•", RibbonCommandCatalog.displayGlyphForValue(unknown, emptyMap()))
        assertEquals("sol", RibbonCommandCatalog.displayGlyphForValue("sol", emptyMap()))
    }

    @Test
    fun shortGlyphsForNamedCommands() {
        assertEquals("B", RibbonCommandCatalog.shortGlyphFor("Negrito"))
        assertEquals("I", RibbonCommandCatalog.shortGlyphFor("Itálico"))
        assertEquals("U", RibbonCommandCatalog.shortGlyphFor("Sublinhado"))
        assertEquals("S\u0336", RibbonCommandCatalog.shortGlyphFor("Tachado"))
        assertEquals("A", RibbonCommandCatalog.shortGlyphFor("🅰 Cor da letra"))
        assertEquals("◼", RibbonCommandCatalog.shortGlyphFor("🅰 Cor de fundo"))
        assertEquals("🖍", RibbonCommandCatalog.shortGlyphFor("🖍 Realce"))
        assertEquals("💾", RibbonCommandCatalog.shortGlyphFor("Salvar"))
        assertEquals("×", RibbonCommandCatalog.shortGlyphFor("Limpar estilo"))
        assertEquals("📋", RibbonCommandCatalog.shortGlyphFor("Copiar"))
        assertEquals("📋", RibbonCommandCatalog.shortGlyphFor("📋 Copiados"))
        assertEquals("📄", RibbonCommandCatalog.shortGlyphFor("Colar"))
        assertEquals("✂️", RibbonCommandCatalog.shortGlyphFor("Recortar"))
        assertEquals("↩", RibbonCommandCatalog.shortGlyphFor("Desfazer"))
        assertEquals("↪", RibbonCommandCatalog.shortGlyphFor("Refazer"))
        assertEquals("☑", RibbonCommandCatalog.shortGlyphFor("Selecionar Tudo"))
        assertEquals("🔍", RibbonCommandCatalog.shortGlyphFor("Localizar / substituir"))
        assertEquals("•", RibbonCommandCatalog.shortGlyphFor("   "))
        // Direção com comando: glifo efetivo é o ícone, não o rótulo nem o sentinela.
        val copyId = RibbonCommandCatalog.commandId("texto", "Transferência e área de transferência", "📋 Copiar")
        assertEquals(
            "📋",
            RibbonCommandCatalog.displayGlyphForValue(
                RibbonCommandCatalog.encodeCommandValue(copyId),
                mapOf(copyId to RibbonCommandCatalog.shortGlyphFor("📋 Copiar"))
            )
        )
        // IDs diferem por grupo mesmo com o mesmo rótulo.
        assertEquals(
            false,
            RibbonCommandCatalog.commandId("texto", "Formatação rápida", "Negrito") ==
                RibbonCommandCatalog.commandId("texto", "Estilos do texto ▾", "Negrito")
        )
    }

    @Test
    fun wordTabsMapToExistingInternalCategoriesWithoutInventedTabs() {
        assertEquals(
            listOf("Página Inicial", "Inserir", "Desenhar", "Layout", "Revisão", "Exibir"),
            RibbonCommandCatalog.wordTabs.map { it.label }
        )
        assertEquals(listOf("texto", "paragrafo"), RibbonCommandCatalog.wordTabs[0].categoryIds)
        assertEquals(listOf("inserir", "blocos"), RibbonCommandCatalog.wordTabs[1].categoryIds)
        assertEquals(listOf("referencias"), RibbonCommandCatalog.wordTabs[5].categoryIds)
        assertEquals("inicio", RibbonCommandCatalog.wordTabForCategory("paragrafo").id)
        assertEquals("exibir", RibbonCommandCatalog.wordTabForCategory("referencias").id)
        assertEquals("Página Inicial", RibbonCommandCatalog.wordTabLabel("texto"))
        // Cada categoria interna aparece exatamente uma vez nas abas.
        assertEquals(
            listOf("texto", "paragrafo", "inserir", "blocos", "conexoes", "markdown", "revisao", "referencias").sorted(),
            RibbonCommandCatalog.wordTabs.flatMap { it.categoryIds }.sorted()
        )
    }

    @Test
    fun fluentCommandIconsHaveRegularAndFilledInFluentRange() {
        // Negrito/Itálico/Copiar: regular e filled distintos, na faixa
        // PUA-B da Fluent (a partir de U+100000, antes da Material).
        for (kind in listOf("bold", "italic", "copy", "paste", "undo", "left", "list")) {
            val regular = RibbonCommandCatalog.fluentIconCode(kind)
            val filled = RibbonCommandCatalog.fluentIconCode(kind, active = true)
            assertTrue(kind, regular != null && filled != null)
            assertTrue(kind, regular != filled)
            assertTrue(kind, regular!! in 0x100000 until 0x106000)
            assertTrue(kind, filled!! in 0x100000 until 0x106000)
        }
        // Rótulo -> kind -> ícone, como as telas fazem.
        assertEquals(
            RibbonCommandCatalog.fluentIconCode("bold"),
            RibbonCommandCatalog.fluentIconCode(RibbonCommandCatalog.iconKind("Negrito"))
        )
        // Sem ícone mapeado: null, e a tela mantém o visual atual.
        assertEquals(null, RibbonCommandCatalog.fluentIconCode("unknown"))
        assertEquals(null, RibbonCommandCatalog.fluentIconCode("kind-que-nao-existe"))
        // Cobertura: todos os kinds de iconKind menos "unknown" (120).
        assertEquals(120, RibbonCommandCatalog.fluentIconKindCount)
        // Blocos do Notion: todo rótulo novo resolve para um ícone Fluent.
        for (label in listOf(
            "Título 4", "Página", "Link para a página", "Base de dados",
            "Visualização em tabela", "Visualização em quadro",
            "Visualização em galeria", "Visualização em lista",
            "Visualização em calendário", "Visualização em linha do tempo",
            "Visualização em mapa", "Visualização vinculada",
            "Gráfico de barras", "Gráfico de barras horizontais",
            "Gráfico de linhas", "Gráfico de rosca", "Gráfico de número",
            "Índice", "Botão", "Trilha", "Guias", "Bloco sincronizado",
            "Título alternante 1", "Título alternante 2",
            "Título alternante 3", "Anotador"
        )) {
            val kind = RibbonCommandCatalog.iconKind(label)
            assertTrue(label, kind != "unknown")
            assertTrue(label, RibbonCommandCatalog.fluentIconCode(kind) != null)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownKeyboardLayer() {
        defaults(layer = 5)
    }
}
