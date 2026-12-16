package com.meueditor.app

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Adaptador de gestos direcionais para o Teclado Barra Pro.
 *
 * Implementa a seleção por direção inspirada no modelo de gestos do
 * Unexpected Keyboard (Julow, GPL-3.0), sem iniciar um segundo IME ou View.
 * O serviço principal continua responsável por toque, edição e InputConnection.
 *
 * Suporta 8 direções (setores de 45°) e permite até 8 alternativas por tecla.
 * Cada direção aponta para um índice distinto na lista de alternativas.
 */
internal object UnexpectedGestureEngine {
    private val alternatives = mapOf(
        "a" to listOf("á", "à", "â", "ã", "ä", "å", "æ", "ā"),
        "A" to listOf("Á", "À", "Â", "Ã", "Ä", "Å", "Æ", "Ā"),
        "e" to listOf("é", "è", "ê", "ë", "ē", "ę", "ě", "ė"),
        "E" to listOf("É", "È", "Ê", "Ë", "Ē", "Ę", "Ě", "Ė"),
        "i" to listOf("í", "ì", "î", "ï", "ī", "į", "ǐ", "ɨ"),
        "I" to listOf("Í", "Ì", "Î", "Ï", "Ī", "Į", "Ǐ", "Ĭ"),
        "o" to listOf("ó", "ò", "ô", "õ", "ö", "ø", "œ", "ō"),
        "O" to listOf("Ó", "Ò", "Ô", "Õ", "Ö", "Ø", "Œ", "Ō"),
        "u" to listOf("ú", "ù", "û", "ü", "ū", "ů", "ű", "ų"),
        "U" to listOf("Ú", "Ù", "Û", "Ü", "Ū", "Ů", "Ű", "Ų"),
        "c" to listOf("ç", "Ç", "ć", "ĉ", "ċ", "č"),
        "C" to listOf("Ç", "Ć", "Ĉ", "Ċ", "Č"),
        "n" to listOf("ñ", "Ñ", "ń", "ň", "ņ"),
        "N" to listOf("Ñ", "Ń", "Ň", "Ņ"),
        "s" to listOf("ß", "§", "ś", "ŝ", "ş", "š"),
        "S" to listOf("ẞ", "Ś", "Ŝ", "Ş", "Š"),
        "d" to listOf("ð", "ď", "đ"),
        "D" to listOf("Ð", "Ď", "Đ"),
        "l" to listOf("ł", "ľ", "ļ"),
        "L" to listOf("Ł", "Ľ", "Ļ"),
        "z" to listOf("ž", "ź", "ż"),
        "Z" to listOf("Ž", "Ź", "Ż"),
        "r" to listOf("ř", "ŕ", "ŗ"),
        "R" to listOf("Ř", "Ŕ", "Ŗ"),
        "y" to listOf("ý", "ÿ", "ŷ"),
        "Y" to listOf("Ý", "Ÿ", "Ŷ"),
        "g" to listOf("ğ", "ĝ", "ġ", "ģ"),
        "G" to listOf("Ğ", "Ĝ", "Ġ", "Ģ"),
        "k" to listOf("ķ"),
        "K" to listOf("Ķ"),
        "h" to listOf("ĥ", "ħ"),
        "H" to listOf("Ĥ", "Ħ"),
        "j" to listOf("ĵ"),
        "J" to listOf("Ĵ"),
        "w" to listOf("ŵ"),
        "W" to listOf("Ŵ"),
        "x" to listOf("ẍ"),
        "X" to listOf("Ẍ"),
        "b" to listOf("ƀ", "ɓ"),
        "B" to listOf("Ƀ", "Ɓ"),
        "f" to listOf("ƒ"),
        "F" to listOf("Ƒ"),
        "m" to listOf("µ", "ṁ", "ɱ"),
        "M" to listOf("Μ", "Ṁ", "Ɱ"),
        "p" to listOf("¶", "ƥ"),
        "P" to listOf("¶", "Ƥ"),
        "q" to listOf("¿", "ɋ"),
        "Q" to listOf("¿", "Ɋ"),
        "t" to listOf("ŧ", "ţ", "ť", "þ"),
        "T" to listOf("Ŧ", "Ţ", "Ť", "Þ"),
        "v" to listOf("ṽ", "ν", "ʋ"),
        "V" to listOf("Ṽ", "Ν", "Ʋ"),
    )

    /** Alternativas da tecla (mesma fonte do gesto direcional), para o long-press e a ajuda. */
    fun alternativesFor(key: String): List<String> = alternatives[key] ?: emptyList()

    fun hasAlternatives(key: String): Boolean = alternatives.containsKey(key)

    /**
     * Glifos secundários desenhados na tecla, na posição da direção do gesto:
     * pares (direção 0-7, glifo) somente nas direções que têm alternativa.
     * Mesma fonte do mapa de [resolve] — sem tabela paralela. A chave deve vir
     * na caixa atual do render (maiúsculas retornam variantes maiúsculas).
     */
    fun cornerGlyphsFor(key: String): List<Pair<Int, String>> =
        alternatives[key].orEmpty().mapIndexed { direction, glyph -> direction to glyph }

    /**
     * Retorna null para movimentos curtos ou teclas sem alternativas.
     */
    fun resolve(
        key: String,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        minDistancePx: Float
    ): String? {
        val choices = alternatives[key] ?: return null
        val dx = endX - startX
        val dy = endY - startY
        if (hypot(dx.toDouble(), dy.toDouble()) < minDistancePx.toDouble()) return null
        return choices.getOrNull(directionIndex(dx, dy))
    }

    /** Setor horário 0-7 a partir do topo (0=cima, 1=cima-direita, ..., 7=cima-esquerda). */
    private fun directionIndex(dx: Float, dy: Float): Int {
        val angle = (atan2(dy.toDouble(), dx.toDouble()) + PI / 2.0 + 2.0 * PI) % (2.0 * PI)
        return ((angle / (PI / 4.0)).roundToInt() % 8 + 8) % 8
    }

    // ----- Cantos customizados (editor da Oficina): só as diagonais têm editor.
    // Slots do editor: 0=sup. esquerdo (direção 7), 1=sup. direito (1),
    // 2=inf. esquerdo (5), 3=inf. direito (3). Cardinales seguem só o mapa.

    fun directionForCornerSlot(slot: Int): Int {
        require(slot in 0..3) { "Unknown corner slot: $slot" }
        return listOf(7, 1, 5, 3)[slot]
    }

    fun cornerSlotForDirection(direction: Int): Int? = when (direction) {
        7 -> 0
        1 -> 1
        5 -> 2
        3 -> 3
        else -> null
    }

    /** Texto customizado do canto da direção, se houver; senão null. Chave casa em minúscula. */
    fun customCornerGlyph(
        key: String,
        direction: Int,
        overrides: Map<String, List<String>>
    ): String? {
        val slot = cornerSlotForDirection(direction) ?: return null
        return overrides[key.lowercase()]?.getOrNull(slot)?.takeIf { it.isNotBlank() }
    }

    /**
     * Como [resolve], mas direção diagonal consulta primeiro o canto
     * customizado da tecla; sem custom (ou em direção cardinal), vale o mapa.
     */
    fun resolveWithCornerOverrides(
        key: String,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        minDistancePx: Float,
        overrides: Map<String, List<String>>
    ): String? {
        val dx = endX - startX
        val dy = endY - startY
        if (hypot(dx.toDouble(), dy.toDouble()) < minDistancePx.toDouble()) return null
        val direction = directionIndex(dx, dy)
        customCornerGlyph(key, direction, overrides)?.let { return it }
        return alternatives[key]?.getOrNull(direction)
    }

    /** Glifos dos cantos com custom aplicado (inclui canto custom sem default). */
    fun effectiveCornerGlyphs(
        key: String,
        overrides: Map<String, List<String>>
    ): List<Pair<Int, String>> {
        val result = cornerGlyphsFor(key).toMap().toMutableMap()
        for (slot in 0..3) {
            val direction = directionForCornerSlot(slot)
            customCornerGlyph(key, direction, overrides)?.let { result[direction] = it }
        }
        return result.entries.sortedBy { it.key }.map { it.key to it.value }
    }

    /** Lista do long-press: diagonais com custom no lugar do default, sem duplicar. */
    fun effectiveAlternatives(
        key: String,
        overrides: Map<String, List<String>>
    ): List<String> =
        (0..7).mapNotNull { direction ->
            customCornerGlyph(key, direction, overrides) ?: alternatives[key]?.getOrNull(direction)
        }

    /**
     * Codifica os overrides dos cantos p/ um `StringSet`: entradas
     * `"<tecla>|<slot>|<texto>"` (só slots não-vazios, tecla em minúscula).
     * O texto pode conter `|` — só os dois primeiros separadores contam.
     */
    fun encodeCornerOverrides(overrides: Map<String, List<String>>): Set<String> =
        overrides.flatMap { (key, corners) ->
            if ('|' in key) emptyList()
            else corners.mapIndexedNotNull { slot, text ->
                if (text.isBlank()) null else "${key.lowercase()}|$slot|$text"
            }
        }.toSet()

    /** Decodifica [encodeCornerOverrides]; entradas corrompidas são ignoradas. */
    fun decodeCornerOverrides(entries: Set<String>?): Map<String, List<String>> {
        val result = mutableMapOf<String, MutableList<String>>()
        entries.orEmpty().forEach { entry ->
            val parts = entry.split('|', limit = 3)
            if (parts.size == 3) {
                val slot = parts[1].toIntOrNull()
                if (parts[0].isNotEmpty() && slot in 0..3 && parts[2].isNotBlank()) {
                    result.getOrPut(parts[0]) { MutableList(CORNER_COUNT) { "" } }[slot] = parts[2]
                }
            }
        }
        return result
    }

    const val CORNER_COUNT = 4
}
