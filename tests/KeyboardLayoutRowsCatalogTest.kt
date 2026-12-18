package com.meueditor.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun tvConnectGuardPreventsRenderConnectRecursion() {
        // Abrir já pareado, sem cliente: conecta uma vez.
        assertTrue(TvConnectGuard.shouldConnect(false, false, false, false, false))
        // Enquanto conecta, qualquer novo disparo (ex.: render) é barrado.
        assertFalse(TvConnectGuard.shouldConnect(false, false, true, false, false))
        assertFalse(TvConnectGuard.shouldConnect(false, false, true, false, true))
        // Já conectado não reconecta sozinho; Reconectar manual (force) sim.
        assertFalse(TvConnectGuard.shouldConnect(false, false, false, true, false))
        assertTrue(TvConnectGuard.shouldConnect(false, false, false, true, true))
        // Pareando ou sem host: nunca conecta.
        assertFalse(TvConnectGuard.shouldConnect(false, true, false, false, true))
        assertFalse(TvConnectGuard.shouldConnect(true, false, false, false, true))
    }

    @Test
    fun tvRenderCoalescerAbsorbsCallbackBursts() {
        val coalescer = TvRenderCoalescer()
        // Primeiro pedido agenda; rajada seguinte é absorvida.
        assertTrue(coalescer.request())
        assertFalse(coalescer.request())
        assertFalse(coalescer.request())
        // Depois que o render roda, novo pedido agenda de novo.
        coalescer.onRenderStarted()
        assertTrue(coalescer.request())
        assertFalse(coalescer.request())
    }

    @Test
    fun tvGestureStepsConvertDragToDpad() {
        // Abaixo do limiar: nada, resto preservado.
        val small = TvGestureSteps.steps(10f, -5f, 30f)
        assertTrue(small.keys.isEmpty())
        assertEquals(10f, small.remainingX, 0.001f)
        // Arrasto pra direita: 3 passos, resto 5.
        val right = TvGestureSteps.steps(95f, 0f, 30f)
        assertEquals(listOf(22, 22, 22), right.keys)
        assertEquals(5f, right.remainingX, 0.001f)
        // Eixo dominante manda; diagonal vira passos alternados por resto.
        val diag = TvGestureSteps.steps(40f, -70f, 30f)
        assertEquals(listOf(19, 22, 19), diag.keys)
        // Esquerda/baixo e teto anti-inundação.
        assertEquals(listOf(21), TvGestureSteps.steps(-31f, 0f, 30f).keys)
        assertEquals(8, TvGestureSteps.steps(10000f, 0f, 30f).keys.size)
    }

    // ---- Android TV Remote v2: protocolo puro (TvRemoteProtocol) ----

    @Test
    fun tvVarintRoundtrip() {
        for (value in listOf(0L, 1L, 127L, 128L, 300L, 611L, 615L, 1L shl 35)) {
            val encoded = TvRemoteProtocol.encodeVarint(value)
            val decoded = TvRemoteProtocol.decodeVarint(encoded)
            assertEquals(value, decoded?.first)
            assertEquals(encoded.size, decoded?.second)
        }
        // 611 = 0xE3 0x04 em varint protobuf.
        assertArrayEquals(
            byteArrayOf(0xE3.toByte(), 0x04),
            TvRemoteProtocol.encodeVarint(611)
        )
        assertNull(TvRemoteProtocol.decodeVarint(byteArrayOf(0x80.toByte())))
    }

    @Test
    fun tvFramingDecodesSplitAndBatchedMessages() {
        val first = TvRemoteProtocol.remoteKeyInject(23)
        val second = TvRemoteProtocol.remoteSetActive(615)
        val wire = TvRemoteProtocol.frame(first) + TvRemoteProtocol.frame(second)
        val decoder = TvRemoteProtocol.FrameDecoder()
        val received = ArrayList<ByteArray>()
        // Alimenta byte a byte: frame partido não pode se perder.
        for (byte in wire) received += decoder.feed(byteArrayOf(byte))
        assertEquals(2, received.size)
        assertArrayEquals(first, received[0])
        assertArrayEquals(second, received[1])
        // E os dois de uma vez também.
        val batched = TvRemoteProtocol.FrameDecoder().feed(wire)
        assertEquals(2, batched.size)
        assertArrayEquals(second, batched[1])
    }

    @Test
    fun tvKeyInjectBytes() {
        // remote_key_inject=10 { key_code=1: 23 (OK), direction=2: 3 (SHORT) }
        assertArrayEquals(
            byteArrayOf(0x52, 0x04, 0x08, 0x17, 0x10, 0x03),
            TvRemoteProtocol.remoteKeyInject(23)
        )
        assertEquals(611, TvRemoteProtocol.FEATURES_BASE)
        assertEquals(615, TvRemoteProtocol.FEATURES_WITH_IME)
    }

    @Test
    fun tvPairingBuildersAndParse() {
        val request = TvRemoteProtocol.parsePairingMessage(
            TvRemoteProtocol.pairingRequest("Teclado Barra Pro")
        )
        assertEquals(2, request.protocolVersion)
        assertEquals(200, request.status)
        assertEquals(TvRemoteProtocol.PAIRING_REQUEST, request.kind)
        assertEquals(
            TvRemoteProtocol.PAIRING_OPTION,
            TvRemoteProtocol.parsePairingMessage(TvRemoteProtocol.pairingOptions()).kind
        )
        assertEquals(
            TvRemoteProtocol.PAIRING_CONFIGURATION,
            TvRemoteProtocol.parsePairingMessage(
                TvRemoteProtocol.pairingConfiguration()
            ).kind
        )
        assertEquals(
            TvRemoteProtocol.PAIRING_SECRET,
            TvRemoteProtocol.parsePairingMessage(
                TvRemoteProtocol.pairingSecretMessage(ByteArray(32))
            ).kind
        )
    }

    @Test
    fun tvPairingSecretVector() {
        // Vetor determinístico conferido com hashlib (Python):
        // sha256(01..20 || 010001 || 65..84 || 010001 || ABCD)
        val clientModulus = ByteArray(32) { (it + 1).toByte() }
        val serverModulus = ByteArray(32) { (it + 101).toByte() }
        val exponent = TvRemoteProtocol.hexToBytes("010001")
        val secret = TvRemoteProtocol.pairingSecret(
            clientModulus, exponent, serverModulus, exponent, "C3ABCD"
        )
        assertEquals(
            "C32C5552D6EC4F719EF74536CAAEEB9F7B2A1310FC0B64F04D62A56DC76FDF2D",
            TvRemoteProtocol.bytesToHex(secret)
        )
        // Código errado (primeiro byte não confere) e formato inválido.
        assertNull(
            TvRemoteProtocol.pairingSecretOrNull(
                clientModulus, exponent, serverModulus, exponent, "00ABCD"
            )
        )
        assertNull(
            TvRemoteProtocol.pairingSecretOrNull(
                clientModulus, exponent, serverModulus, exponent, "XYZ"
            )
        )
        // Minúsculas/espaços são normalizados.
        assertArrayEquals(
            secret,
            TvRemoteProtocol.pairingSecret(
                clientModulus, exponent, serverModulus, exponent, " c3-abcd "
            )
        )
    }

    @Test
    fun tvRsaUnsignedBytesMatchesPythonReference() {
        // exponent 65537 = 0x10001 -> hex ímpar ganha "0" à esquerda.
        assertArrayEquals(
            byteArrayOf(0x01, 0x00, 0x01),
            TvRemoteProtocol.rsaUnsignedBytes(java.math.BigInteger.valueOf(65537))
        )
        assertArrayEquals(
            byteArrayOf(0x0A, 0xBC.toByte()),
            TvRemoteProtocol.rsaUnsignedBytes(java.math.BigInteger("ABC", 16))
        )
    }

    @Test
    fun tvParsePingAndConfigure() {
        // remote_ping_request=8 { val1=1: 42, val2=2: 7 }
        val ping = TvRemoteProtocol.parseRemoteMessage(
            byteArrayOf(0x42, 0x04, 0x08, 0x2A, 0x10, 0x07)
        )
        assertEquals(TvRemoteProtocol.RemoteEventType.PING_REQUEST, ping.type)
        assertEquals(42L, ping.pingVal1)
        // Resposta ecoa o val1: remote_ping_response=9 { val1=1: 42 }
        assertArrayEquals(
            byteArrayOf(0x4A, 0x02, 0x08, 0x2A),
            TvRemoteProtocol.remotePingResponse(42)
        )

        val configure = TvRemoteProtocol.parseRemoteMessage(
            TvRemoteProtocol.remoteConfigure(639, "MIBOX4", "Xiaomi", "atvremote", "1.0.0")
        )
        assertEquals(TvRemoteProtocol.RemoteEventType.CONFIGURE, configure.type)
        assertEquals(639, configure.features)
        assertEquals("MIBOX4", configure.deviceModel)
        assertEquals("Xiaomi", configure.deviceVendor)
        // Negociação: 615 desejado ∩ 639 da TV = 615; ∩ 623 = 615 também.
        assertEquals(615, TvRemoteProtocol.FEATURES_WITH_IME and 639)
        assertEquals(615, TvRemoteProtocol.FEATURES_WITH_IME and 623)
    }

    @Test
    fun tvParseImeCountersVolumeAndStart() {
        // remote_ime_key_inject=20 { app_info=1 { counter=1: 5,
        // app_package=12: "com.exemplo" }, text_field_status=2 {
        // counter_field=1: 9, value=2: "abc" } }
        val appInfo = TvRemoteProtocol.varintField(1, 5) +
            TvRemoteProtocol.stringField(12, "com.exemplo")
        val textField = TvRemoteProtocol.varintField(1, 9) +
            TvRemoteProtocol.stringField(2, "abc")
        val imeKeyInject = TvRemoteProtocol.messageField(
            20,
            TvRemoteProtocol.messageField(1, appInfo) +
                TvRemoteProtocol.messageField(2, textField)
        )
        val event = TvRemoteProtocol.parseRemoteMessage(imeKeyInject)
        assertEquals(TvRemoteProtocol.RemoteEventType.IME_KEY_INJECT, event.type)
        assertEquals(5, event.imeCounter)
        assertEquals(9, event.fieldCounter)
        assertEquals("com.exemplo", event.currentApp)
        assertEquals("abc", event.textFieldValue)

        // remote_set_volume_level=50 { volume_max=6: 15, volume_level=7: 12,
        // volume_muted=8: true }
        val volume = TvRemoteProtocol.parseRemoteMessage(
            TvRemoteProtocol.messageField(
                50,
                TvRemoteProtocol.varintField(6, 15) +
                    TvRemoteProtocol.varintField(7, 12) +
                    TvRemoteProtocol.varintField(8, 1)
            )
        )
        assertEquals(TvRemoteProtocol.RemoteEventType.VOLUME, volume.type)
        assertEquals(12, volume.volumeLevel)
        assertEquals(15, volume.volumeMax)
        assertTrue(volume.volumeMuted)

        // remote_start=40 { started=1: true }
        val start = TvRemoteProtocol.parseRemoteMessage(
            TvRemoteProtocol.messageField(40, TvRemoteProtocol.varintField(1, 1))
        )
        assertEquals(TvRemoteProtocol.RemoteEventType.START, start.type)
        assertTrue(start.started)
    }

    @Test
    fun tvImeBatchEditUsesReferenceSemantics() {
        val payload = TvRemoteProtocol.remoteImeBatchEdit(5, 9, "ola")
        val event = TvRemoteProtocol.parseRemoteMessage(payload)
        assertEquals(TvRemoteProtocol.RemoteEventType.IME_BATCH_EDIT, event.type)
        assertEquals(5, event.imeCounter)
        assertEquals(9, event.fieldCounter)
        assertEquals("ola", event.textFieldValue)
        // start=end=len(texto)-1=2, insert=1 (semântica da referência).
        val batchEdit = TvRemoteProtocol.parseFields(payload).first().asFields()
        val editInfo = batchEdit.first { it.number == 3 }.asFields()
        assertEquals(1L, editInfo.first { it.number == 1 }.varintValue)
        val imeObject = editInfo.first { it.number == 2 }.asFields()
        assertEquals(2L, imeObject.first { it.number == 1 }.varintValue)
        assertEquals(2L, imeObject.first { it.number == 2 }.varintValue)
    }
}
