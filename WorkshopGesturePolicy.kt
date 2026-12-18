package com.meueditor.app

/** Limites e valores padrão para os gestos do teclado. */
internal object WorkshopGesturePolicy {
    const val DEFAULT_LONG_PRESS_MS = 430
    const val DEFAULT_SWIPE_DISTANCE_DP = 65
    const val DEFAULT_CURSOR_STEP_DP = 12

    /** Estilo padrão do popup ao segurar a tecla (quem já escolheu mantém a chave salva). */
    const val DEFAULT_GESTURE_POPUP_STYLE = "roda"

    fun longPressMillis(value: Int): Int = value.coerceIn(250, 1000)
    fun swipeDistanceDp(value: Int): Int = value.coerceIn(30, 150)
    fun cursorStepDp(value: Int): Int = value.coerceIn(6, 30)

    /**
     * X do popup de alternativas: centralizado na tecla, clampado às bordas
     * da tela (teclas das pontas não empurram o popup para fora).
     */
    fun clampPopupX(anchorCenterX: Int, popupWidth: Int, screenWidth: Int): Int {
        val maxX = (screenWidth - popupWidth).coerceAtLeast(0)
        return (anchorCenterX - popupWidth / 2).coerceIn(0, maxX)
    }

    /** Largura (dp) de cada item da faixa, p/ caber `[count]` itens na tela. */
    fun alternativeItemWidthDp(screenWidthDp: Int, count: Int): Int {
        if (count <= 0) return 62
        return (screenWidthDp / count).coerceIn(34, 62)
    }

    /** Colocação da roda: centro clampado p/ caber na tela com margem; null se não couber legível. */
    data class WheelPlacement(val centerX: Int, val centerY: Int, val radius: Int)

    fun wheelPlacement(
        anchorCenterX: Int,
        anchorCenterY: Int,
        desiredDiameterPx: Int,
        minDiameterPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        marginPx: Int
    ): WheelPlacement? {
        val maxDiameter = minOf(screenWidthPx, screenHeightPx) - 2 * marginPx
        val diameter = minOf(desiredDiameterPx, maxDiameter)
        if (diameter < minDiameterPx || diameter <= 0) return null
        val radius = diameter / 2
        val minCenterX = marginPx + radius
        val maxCenterX = screenWidthPx - marginPx - radius
        val minCenterY = marginPx + radius
        val maxCenterY = screenHeightPx - marginPx - radius
        if (minCenterX > maxCenterX || minCenterY > maxCenterY) return null
        return WheelPlacement(
            centerX = anchorCenterX.coerceIn(minCenterX, maxCenterX),
            centerY = anchorCenterY.coerceIn(minCenterY, maxCenterY),
            radius = radius
        )
    }

    /**
     * Roda fixa no teclado, o maior possível: diâmetro = altura disponível
     * entre o início da barra horizontal ([areaTopPx]) e os botões do
     * Android ([areaBottomPx]), limitada pela largura da tela, só com a
     * margem mínima. A roda fica encostada embaixo (base a [marginPx] dos
     * botões do Android, folga toda no topo) — um pouco mais pra baixo
     * dentro do espaço, sempre no mesmo lugar qualquer que seja a tecla.
     * Null só se a área for menor que o mínimo legível (volta p/ a barra).
     */
    fun fixedWheelPlacement(
        areaTopPx: Int,
        areaBottomPx: Int,
        screenWidthPx: Int,
        minDiameterPx: Int,
        marginPx: Int
    ): WheelPlacement? {
        val areaHeight = areaBottomPx - areaTopPx
        val diameter = minOf(areaHeight, screenWidthPx) - 2 * marginPx
        if (diameter < minDiameterPx || diameter <= 0) return null
        return WheelPlacement(
            centerX = screenWidthPx / 2,
            // Base encostada acima dos botões do Android: centro deslocado
            // pra baixo, folga (quando a largura limita) fica no topo.
            centerY = areaBottomPx - marginPx - diameter / 2,
            radius = diameter / 2
        )
    }

    /**
     * Índice do setor (0-11, horário desde o topo) p/ um deslocamento do centro;
     * -1 na zona morta central. Setor `i` centrado em `i * 30°` a partir do topo.
     */
    fun wheelSectorIndex(dx: Float, dy: Float, deadZonePx: Float): Int {
        if (kotlin.math.hypot(dx.toDouble(), dy.toDouble()) < deadZonePx.toDouble()) return -1
        var degrees = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dy.toDouble()))
        if (degrees < 0) degrees += 360.0
        return (((degrees + 15.0) / 30.0).toInt()) % 12
    }

    /**
     * Monta os 12 slots da roda a partir da lista efetiva (ordem preservada, topo+horário):
     * até 11 itens → Editar é o próximo slot; 12 itens → Editar vai ao centro.
     * Retorna (slots com nulls nos vazios, editarNoCentro).
     */
    fun wheelSlots(items: List<String>, editLabel: String): Pair<List<String?>, Boolean> =
        if (items.size >= 12) {
            items.take(12) to true
        } else {
            (items + editLabel + List(11 - items.size) { null }) to false
        }

    // ----- Roda dupla (2 camadas × 12 fatias) -----

    /** Seleção no miolo da roda dupla: abre o editor (como na roda de 1 camada com 12 itens). */
    const val WHEEL_CENTER_EDIT = -2

    /** Seleção fora da roda dupla (ou em fatia vazia): cancela sem digitar. */
    const val WHEEL_OUTSIDE = -1

    /**
     * Mapeamento das 8 direções do mapa → fatias da roda (12 setores horários
     * desde o topo): cardinais nas fatias 0/3/6/9 (cima/direita/baixo/esquerda)
     * e diagonais em 2/5/8/11 (↗/↘/↙/↖), espremendo cada direção no setor
     * horário mais próximo; as fatias 1/4/7/10 ficam vazias (desabilitadas).
     */
    fun wheelDirectionSlice(direction: Int): Int =
        ((direction.coerceIn(0, 7) * 3 + 1) / 2).coerceIn(0, 11)

    /**
     * Seleção da roda dupla p/ um deslocamento do centro: miolo (< zona morta)
     * = [WHEEL_CENTER_EDIT]; fora do raio externo = [WHEEL_OUTSIDE]; senão o
     * setor horário 0-11, somado de 12 na camada externa (12-23) ou cru na
     * camada interna (0-11, entre a zona morta e o raio de divisão dos anéis).
     * As camadas são alinhadas angularmente: mesma fatia = mesmo ângulo.
     */
    fun wheelSelection(
        dx: Float,
        dy: Float,
        deadZonePx: Float,
        ringSplitPx: Float,
        outerRadiusPx: Float
    ): Int {
        val distance = kotlin.math.hypot(dx.toDouble(), dy.toDouble())
        if (distance < deadZonePx.toDouble()) return WHEEL_CENTER_EDIT
        if (distance > outerRadiusPx.toDouble()) return WHEEL_OUTSIDE
        val sector = wheelSectorIndex(dx, dy, 0f)
        return if (distance < ringSplitPx.toDouble()) sector else 12 + sector
    }

    // ----- Roda tripla (12 + 24 + 36 fatias) -----

    /** Fatias por anel da roda tripla, do interno para o externo. */
    val wheelTripleRingCounts: List<Int> = listOf(12, 24, 36)

    /** Setor horário genérico: 0 no topo, crescendo no sentido horário. */
    fun wheelSectorIndex(dx: Float, dy: Float, sectorCount: Int): Int {
        if (sectorCount <= 0) return -1
        var degrees = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), -dy.toDouble()))
        if (degrees < 0) degrees += 360.0
        val sectorDegrees = 360.0 / sectorCount
        return (((degrees + sectorDegrees / 2) / sectorDegrees).toInt()) % sectorCount
    }

    /**
     * Seleção da roda tripla: miolo = [WHEEL_CENTER_EDIT]; fora = [WHEEL_OUTSIDE];
     * anel interno 0-11, meio 100-123, externo 200-235.
     * [ringRadiiPx] são os raios externos de cada anel (interno, meio, externo).
     */
    fun wheelTripleSelection(
        dx: Float,
        dy: Float,
        deadZonePx: Float,
        ringRadiiPx: List<Float>
    ): Int {
        val distance = kotlin.math.hypot(dx.toDouble(), dy.toDouble())
        if (distance < deadZonePx.toDouble()) return WHEEL_CENTER_EDIT
        val outerRadius = ringRadiiPx.lastOrNull() ?: return WHEEL_OUTSIDE
        if (distance > outerRadius.toDouble()) return WHEEL_OUTSIDE
        val ring = ringRadiiPx.indexOfFirst { distance <= it.toDouble() }
            .takeIf { it >= 0 } ?: return WHEEL_OUTSIDE
        val sector = wheelSectorIndex(dx, dy, wheelTripleRingCounts[ring])
        return when (ring) {
            0 -> sector
            1 -> 100 + sector
            else -> 200 + sector
        }
    }

    /** Rótulos preferidos dos comandos da Faixa na camada externa da roda dupla, em ordem. */
    val wheelOuterCommandLabels: List<String> = listOf(
        "Copiar", "Colar", "Recortar", "Desfazer", "Refazer", "Selecionar Tudo",
        "Localizar", "Voz", "Traduzir", "IA", "Limpar", "Negrito"
    )

    /**
     * Escolhe os ids dos 12 comandos da Faixa (camada externa) a partir do
     * catálogo atribuível (pares id→rótulo): cada rótulo preferido casa 1
     * comando (limpo de emoji inicial, sem repetir comando), na ordem
     * [wheelOuterCommandLabels]; preferido sem correspondente vira null
     * (fatia vazia/desabilitada).
     */
    fun wheelOuterCommandIds(catalog: List<Pair<String, String>>): List<String?> {
        val usedIds = mutableSetOf<String>()
        return wheelOuterCommandLabels.map { preferred ->
            val prefix = preferred.lowercase()
            val match = catalog.firstOrNull { (id, label) ->
                if (id in usedIds) return@firstOrNull false
                val cleaned = label.dropWhile { !it.isLetterOrDigit() }.trim().lowercase()
                if (prefix == "ia") {
                    cleaned == "ia" || cleaned.startsWith("ia ")
                } else {
                    cleaned.startsWith(prefix)
                }
            }
            match?.let { usedIds += it.first; it.first }
        }
    }

    /**
     * Ordem estável das teclas que abrem a roda (define o bloco de comandos de
     * cada tecla): letras na ordem visual real das fileiras da camada 0
     * ([rows], caixa indiferente), depois dígitos 1-0, depois os demais
     * símbolos/pontuação com mapa na ordem de declaração de [mappedKeys]
     * (mesma ordem do mapa do engine em runtime). Tecla sem mapa fica de fora.
     */
    fun wheelKeyOrder(rows: List<List<String>>, mappedKeys: Collection<String>): List<String> {
        val mapped = mappedKeys.map { it.lowercase() }.toSet()
        val order = linkedSetOf<String>()
        for (row in rows) {
            for (key in row) {
                val lower = key.lowercase()
                if (lower.length == 1 && lower[0].isLetter() && lower in mapped) order += lower
            }
        }
        for (digit in "1234567890") {
            val key = digit.toString()
            if (key in mapped) order += key
        }
        for (key in mappedKeys) {
            val lower = key.lowercase()
            if (lower.length == 1 && lower in mapped) order += lower
        }
        return order.toList()
    }

    /**
     * Comandos da camada externa da roda para a tecla [key]: blocos disjuntos
     * de 12 na ordem do catálogo [commandIds] (já agrupado por categoria/grupo),
     * na ordem estável das teclas [keyOrder] — a tecla na posição i recebe
     * commandIds[i*12 until i*12+12], então nenhum comando repete entre teclas.
     * Lista esgotada ou tecla fora do mapa = fatia vazia (null/desabilitada).
     */
    fun wheelCommandBlock(
        commandIds: List<String>,
        keyOrder: List<String>,
        key: String
    ): List<String?> {
        val index = keyOrder.indexOfFirst { it.equals(key, ignoreCase = true) }
        if (index < 0) return List(12) { null }
        val start = index * 12
        return List(12) { offset -> commandIds.getOrNull(start + offset) }
    }

    /** Resultado de um segmento de arraste no Espaço: passos com sinal por eixo + restos. */
    data class CursorStepResult(
        val rightSteps: Int,
        val downSteps: Int,
        val remainderX: Float,
        val remainderY: Float
    )

    /**
     * Converte um segmento de arraste em passos de cursor: o eixo dominante
     * (maior deslocamento acumulado) vence naquele trecho; o resto do outro
     * eixo é preservado p/ o próximo segmento. Máx. 8 passos por evento.
     */
    fun cursorSteps(
        segmentDx: Float,
        segmentDy: Float,
        remainderX: Float,
        remainderY: Float,
        stepPx: Float
    ): CursorStepResult {
        if (stepPx <= 0f) return CursorStepResult(0, 0, remainderX + segmentDx, remainderY + segmentDy)
        val accumulatedX = remainderX + segmentDx
        val accumulatedY = remainderY + segmentDy
        return if (kotlin.math.abs(accumulatedX) >= kotlin.math.abs(accumulatedY)) {
            val steps = (kotlin.math.abs(accumulatedX) / stepPx).toInt().coerceAtMost(8)
            val signed = if (accumulatedX < 0) -steps else steps
            CursorStepResult(signed, 0, accumulatedX - signed * stepPx, accumulatedY)
        } else {
            val steps = (kotlin.math.abs(accumulatedY) / stepPx).toInt().coerceAtMost(8)
            val signed = if (accumulatedY < 0) -steps else steps
            CursorStepResult(0, signed, accumulatedX, accumulatedY - signed * stepPx)
        }
    }
}
