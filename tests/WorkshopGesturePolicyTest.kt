package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkshopGesturePolicyTest {
    @Test
    fun exposesStableDefaults() {
        assertEquals(430, WorkshopGesturePolicy.DEFAULT_LONG_PRESS_MS)
        assertEquals(65, WorkshopGesturePolicy.DEFAULT_SWIPE_DISTANCE_DP)
        assertEquals(12, WorkshopGesturePolicy.DEFAULT_CURSOR_STEP_DP)
        assertEquals("roda", WorkshopGesturePolicy.DEFAULT_GESTURE_POPUP_STYLE)
    }

    @Test
    fun clampsLongPressToSafeRange() {
        assertEquals(250, WorkshopGesturePolicy.longPressMillis(100))
        assertEquals(430, WorkshopGesturePolicy.longPressMillis(430))
        assertEquals(1000, WorkshopGesturePolicy.longPressMillis(1500))
    }

    @Test
    fun clampsSwipeDistanceAndCursorSensitivity() {
        assertEquals(30, WorkshopGesturePolicy.swipeDistanceDp(0))
        assertEquals(150, WorkshopGesturePolicy.swipeDistanceDp(200))
        assertEquals(6, WorkshopGesturePolicy.cursorStepDp(1))
        assertEquals(30, WorkshopGesturePolicy.cursorStepDp(80))
    }

    @Test
    fun clampPopupXCentersOnKeyAndClampsToScreenEdges() {
        // Tecla no meio: centralizado (400 - 300/2 = 250)
        assertEquals(250, WorkshopGesturePolicy.clampPopupX(400, 300, 800))
        // Tecla esquerda (Q/A): não estoura a borda esquerda
        assertEquals(0, WorkshopGesturePolicy.clampPopupX(20, 300, 800))
        // Tecla direita (P/M): não estoura a borda direita
        assertEquals(500, WorkshopGesturePolicy.clampPopupX(780, 300, 800))
        // Popup maior que a tela: fica em 0
        assertEquals(0, WorkshopGesturePolicy.clampPopupX(200, 900, 800))
    }

    @Test
    fun alternativeItemWidthFitsCountOnScreen() {
        assertEquals(62, WorkshopGesturePolicy.alternativeItemWidthDp(360, 4))
        assertEquals(45, WorkshopGesturePolicy.alternativeItemWidthDp(360, 8))
        assertEquals(51, WorkshopGesturePolicy.alternativeItemWidthDp(411, 8))
        assertEquals(34, WorkshopGesturePolicy.alternativeItemWidthDp(240, 8))
        assertEquals(62, WorkshopGesturePolicy.alternativeItemWidthDp(360, 0))
    }

    @Test
    fun wheelPlacementClampsWholeCircleInsideScreen() {
        // Tecla no canto sup. esquerdo: centro desloca p/ dentro, círculo inteiro cabe.
        val corner = WorkshopGesturePolicy.wheelPlacement(
            anchorCenterX = 10, anchorCenterY = 10,
            desiredDiameterPx = 280, minDiameterPx = 96,
            screenWidthPx = 400, screenHeightPx = 800, marginPx = 8
        )!!
        assertEquals(148, corner.centerX)
        assertEquals(148, corner.centerY)
        assertEquals(140, corner.radius)
        // Tecla na fileira de baixo: centro sobe p/ caber.
        val bottom = WorkshopGesturePolicy.wheelPlacement(200, 790, 280, 96, 400, 800, 8)!!
        assertEquals(652, bottom.centerY)
        // Tela minúscula demais: abaixo do mínimo legível → null (volta p/ barra).
        assertEquals(
            null,
            WorkshopGesturePolicy.wheelPlacement(50, 50, 280, 96, 100, 800, 8)
        )
    }

    @Test
    fun fixedWheelPlacementFillsKeyboardAreaCentered() {
        // Área do teclado de y=1200 a y=2200, tela 1080 de largura:
        // diâmetro = altura da área (1000) menos margens, centro fixo no meio.
        val placement = WorkshopGesturePolicy.fixedWheelPlacement(
            areaTopPx = 1200, areaBottomPx = 2200,
            screenWidthPx = 1080, minDiameterPx = 400, marginPx = 8
        )!!
        assertEquals(540, placement.centerX)
        assertEquals(1700, placement.centerY)
        assertEquals((1000 - 16) / 2, placement.radius)
        // Largura limitando (área 1000..2200 = 1200 de altura, tela 1080):
        // diâmetro usa a largura quase toda e a roda desce, base encostada
        // acima dos botões do Android (centro abaixo do meio da área, 1600).
        val wide = WorkshopGesturePolicy.fixedWheelPlacement(
            areaTopPx = 1000, areaBottomPx = 2200,
            screenWidthPx = 1080, minDiameterPx = 400, marginPx = 8
        )!!
        assertEquals((1080 - 16) / 2, wide.radius)
        assertEquals(2200 - 8 - (1080 - 16) / 2, wide.centerY)
        // Área baixa demais (paisagem apertada): null → volta p/ a barra.
        assertEquals(
            null,
            WorkshopGesturePolicy.fixedWheelPlacement(1800, 2100, 1080, 400, 8)
        )
    }

    @Test
    fun wheelSectorIndexStartsAtTopClockwiseWithDeadZone() {
        assertEquals(0, WorkshopGesturePolicy.wheelSectorIndex(0f, -100f, 30f))
        assertEquals(1, WorkshopGesturePolicy.wheelSectorIndex(50f, -87f, 30f))
        assertEquals(3, WorkshopGesturePolicy.wheelSectorIndex(100f, 0f, 30f))
        assertEquals(6, WorkshopGesturePolicy.wheelSectorIndex(0f, 100f, 30f))
        assertEquals(9, WorkshopGesturePolicy.wheelSectorIndex(-100f, 0f, 30f))
        assertEquals(-1, WorkshopGesturePolicy.wheelSectorIndex(5f, 5f, 30f))
    }

    @Test
    fun wheelSlotsPutEditLastOrCenter() {
        val (slots11, center11) = WorkshopGesturePolicy.wheelSlots(listOf("a", "b"), "✎ Editar")
        assertEquals(false, center11)
        assertEquals(12, slots11.size)
        assertEquals("a", slots11[0])
        assertEquals("✎ Editar", slots11[2])
        assertEquals(null, slots11[3])

        val twelve = (1..12).map { "i$it" }
        val (slots12, center12) = WorkshopGesturePolicy.wheelSlots(twelve, "✎ Editar")
        assertEquals(true, center12)
        assertEquals(twelve, slots12)

        val (emptySlots, emptyCenter) = WorkshopGesturePolicy.wheelSlots(emptyList(), "✎ Editar")
        assertEquals(false, emptyCenter)
        assertEquals("✎ Editar", emptySlots[0])
    }

    @Test
    fun wheelDirectionSliceMapsEightDirectionsOntoTwelveSlices() {
        // Cardinais em 0/3/6/9; diagonais em 2/5/8/11; 1/4/7/10 vazias.
        val expected = listOf(0, 2, 3, 5, 6, 8, 9, 11)
        (0..7).forEach { direction ->
            assertEquals("direção $direction", expected[direction], WorkshopGesturePolicy.wheelDirectionSlice(direction))
        }
        assertEquals(8, expected.toSet().size)
    }

    @Test
    fun wheelSelectionDistinguishesLayersSectorsCenterAndOutside() {
        // dead=30, divisão dos anéis=60, raio externo=100.
        fun sel(dx: Float, dy: Float) = WorkshopGesturePolicy.wheelSelection(dx, dy, 30f, 60f, 100f)
        // Miolo e fora.
        assertEquals(WorkshopGesturePolicy.WHEEL_CENTER_EDIT, sel(0f, 0f))
        assertEquals(WorkshopGesturePolicy.WHEEL_CENTER_EDIT, sel(10f, 10f))
        assertEquals(WorkshopGesturePolicy.WHEEL_OUTSIDE, sel(0f, -150f))
        // Topo (fatia 0) nas duas camadas: interna 45px (anel interno = atalhos da
        // tecla), externa 80px (anel externo = comandos da Faixa).
        assertEquals(0, sel(0f, -45f))
        assertEquals(12, sel(0f, -80f))
        // Direita (fatia 3) e baixo (fatia 6), alinhadas entre camadas.
        assertEquals(3, sel(45f, 0f))
        assertEquals(15, sel(80f, 0f))
        assertEquals(6, sel(0f, 45f))
        assertEquals(18, sel(0f, 80f))
        // Diagonal inf.-esq. (fatia 8) externa (dy positivo = baixo).
        assertEquals(20, sel(-56f, 56f))
    }

    @Test
    fun wheelTripleSelectionDistinguishesThreeRings() {
        // dead=18, raios dos anéis 42/68/100 (interno 12, meio 24, externo 36).
        fun sel(dx: Float, dy: Float) = WorkshopGesturePolicy.wheelTripleSelection(
            dx, dy, 18f, listOf(42f, 68f, 100f)
        )
        assertEquals(listOf(12, 24, 36), WorkshopGesturePolicy.wheelTripleRingCounts)
        assertEquals(WorkshopGesturePolicy.WHEEL_CENTER_EDIT, sel(0f, 0f))
        assertEquals(WorkshopGesturePolicy.WHEEL_OUTSIDE, sel(0f, -120f))
        // Topo nos três anéis.
        assertEquals(0, sel(0f, -30f))
        assertEquals(100, sel(0f, -55f))
        assertEquals(200, sel(0f, -85f))
        // Direita: interno fatia 3, meio fatia 6, externo fatia 9.
        assertEquals(3, sel(30f, 0f))
        assertEquals(106, sel(55f, 0f))
        assertEquals(209, sel(85f, 0f))
        // Baixo: interno 6, meio 12, externo 18.
        assertEquals(6, sel(0f, 30f))
        assertEquals(112, sel(0f, 55f))
        assertEquals(218, sel(0f, 85f))
    }

    @Test
    fun wheelOuterCommandIdsPickPreferredWithoutRepeating() {
        val catalog = listOf(
            "id-negrito" to "Negrito",
            "id-copiar" to "📋 Copiar",
            "id-copiar2" to "Copiar formatação",
            "id-colar" to "📥 Colar",
            "id-ia" to "✨ IA com Copilot",
            "id-voz" to "Voz",
            "id-selecionar" to "☑ Selecionar Tudo",
            "id-limpar" to "Limpar estilo"
        )
        val ids = WorkshopGesturePolicy.wheelOuterCommandIds(catalog)
        assertEquals(12, ids.size)
        assertEquals("id-copiar", ids[0]) // Copiar preferido, sem repetir no 2º "Copiar..."
        assertEquals("id-colar", ids[1])
        assertEquals(null, ids[2]) // Recortar ausente
        assertEquals("id-selecionar", ids[5])
        assertEquals("id-voz", ids[7])
        assertEquals("id-ia", ids[9])
        assertEquals("id-limpar", ids[10])
        assertEquals("id-negrito", ids[11])
        assertEquals(ids.filterNotNull().size, ids.filterNotNull().toSet().size)
    }

    @Test
    fun cursorStepsBelowThresholdAndPureHorizontal() {
        val below = WorkshopGesturePolicy.cursorSteps(20f, 0f, 0f, 0f, 36f)
        assertEquals(0, below.rightSteps)
        assertEquals(0, below.downSteps)
        assertEquals(20f, below.remainderX)

        val right = WorkshopGesturePolicy.cursorSteps(100f, 0f, 0f, 0f, 36f)
        assertEquals(2, right.rightSteps)
        assertEquals(0, right.downSteps)
        assertEquals(28f, right.remainderX)

        val left = WorkshopGesturePolicy.cursorSteps(-80f, 0f, 0f, 0f, 36f)
        assertEquals(-2, left.rightSteps)
        assertEquals(-8f, left.remainderX)
    }

    @Test
    fun cursorStepsVerticalUpDownSymmetry() {
        val down = WorkshopGesturePolicy.cursorSteps(0f, 80f, 0f, 0f, 36f)
        assertEquals(-0, down.rightSteps)
        assertEquals(2, down.downSteps)
        val up = WorkshopGesturePolicy.cursorSteps(0f, -80f, 0f, 0f, 36f)
        assertEquals(-2, up.downSteps)
        assertEquals(-8f, up.remainderY)
    }

    @Test
    fun cursorStepsDiagonalUsesDominantAxisAndKeepsRemainder() {
        val horizontal = WorkshopGesturePolicy.cursorSteps(100f, 10f, 0f, 0f, 36f)
        assertEquals(2, horizontal.rightSteps)
        assertEquals(0, horizontal.downSteps)
        assertEquals(10f, horizontal.remainderY)

        val vertical = WorkshopGesturePolicy.cursorSteps(10f, -100f, 0f, 0f, 36f)
        assertEquals(0, vertical.rightSteps)
        assertEquals(-2, vertical.downSteps)
        assertEquals(10f, vertical.remainderX)

        // Resto acumulado entre eventos não se perde.
        val first = WorkshopGesturePolicy.cursorSteps(20f, 0f, 0f, 0f, 36f)
        val second = WorkshopGesturePolicy.cursorSteps(20f, 0f, first.remainderX, first.remainderY, 36f)
        assertEquals(1, second.rightSteps)
        assertEquals(4f, second.remainderX)
    }

    @Test
    fun wheelKeyOrderFollowsVisualRowsThenDigitsThenMappedSymbols() {
        val rows = listOf(
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l", "ñ"),
            listOf("⇧", "z", "x", "c", "v", "b", "n", "m", "⌫"),
            listOf("CTRL", "FN", ",", "ESPAÇO", ".", "↵")
        )
        // Mapa do engine em runtime contém as duas caixas da mesma tecla;
        // a ordem não pode duplicar nem depender da caixa.
        val mapped = listOf("A", "q", "1", "0", ".", "#", ",", "z", "Q")
        assertEquals(
            listOf("q", "a", "z", "1", "0", ".", "#", ","),
            WorkshopGesturePolicy.wheelKeyOrder(rows, mapped)
        )
        // Tecla fora do mapa não entra na ordem.
        assertEquals(
            listOf("q", "z"),
            WorkshopGesturePolicy.wheelKeyOrder(rows, listOf("q", "z"))
        )
    }

    @Test
    fun wheelCommandBlockGivesEachKeyItsOwnTwelveAndEmptiesWhenExhausted() {
        val keyOrder = listOf("q", "w", "e")
        val commands = (0..30).map { "cmd-$it" }
        val q = WorkshopGesturePolicy.wheelCommandBlock(commands, keyOrder, "Q")
        val w = WorkshopGesturePolicy.wheelCommandBlock(commands, keyOrder, "w")
        val e = WorkshopGesturePolicy.wheelCommandBlock(commands, keyOrder, "e")
        // Tecla 1 = comandos 0-11; tecla 2 = 12-23; blocos disjuntos.
        assertEquals(commands.subList(0, 12), q.filterNotNull())
        assertEquals(commands.subList(12, 24), w.filterNotNull())
        assertEquals(emptySet<String>(), q.filterNotNull().toSet() intersect w.filterNotNull().toSet())
        // 31 comandos: a 3ª tecla recebe só os 7 restantes; o resto vem null.
        assertEquals(commands.subList(24, 31), e.filterNotNull())
        assertEquals(7, e.count { it != null })
        assertEquals(List<String?>(5) { null }, e.drop(7))
        // Tecla fora do mapa: roda toda vazia (desabilitada).
        assertEquals(List<String?>(12) { null }, WorkshopGesturePolicy.wheelCommandBlock(commands, keyOrder, "#"))
        // Catálogo menor que 12: só as primeiras fatias preenchem.
        val short = WorkshopGesturePolicy.wheelCommandBlock(listOf("só"), keyOrder, "q")
        assertEquals("só", short[0])
        assertEquals(List<String?>(11) { null }, short.drop(1))
    }
}
