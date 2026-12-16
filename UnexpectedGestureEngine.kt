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
     * Direções em sentido horário, começando no topo:
     * 0=cima, 1=cima-direita, 2=direita, 3=baixo-direita, 4=baixo,
     * 5=baixo-esquerda, 6=esquerda, 7=cima-esquerda.
     *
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

        // Ângulo normalizado para 8 setores, com zero apontando para cima.
        val angle = (atan2(dy, dx) + PI / 2.0 + 2.0 * PI) % (2.0 * PI)
        val direction = ((angle / (PI / 4.0)).roundToInt() % 8 + 8) % 8
        return choices.getOrNull(direction)
    }
}
