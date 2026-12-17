package com.meueditor.app

import android.view.KeyEvent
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
        // Dígitos: ↑ = símbolo shiftado clássico; ↗ = sobrescrito; ↘/↓ = fração,
        // ordinal ou símbolo da família (só onde comum). Lista vazia = sem default.
        "1" to listOf("!", "¹", "", "ª"),
        "2" to listOf("@", "²", "", "½"),
        "3" to listOf("#", "³", "", "⅓"),
        "4" to listOf("$", "⁴", "", "¼"),
        "5" to listOf("%", "⁵", "", "", "¢"),
        "6" to listOf("^", "⁶", "", "⅙"),
        "7" to listOf("&", "⁷"),
        "8" to listOf("*", "⁸", "", "⅛"),
        "9" to listOf("(", "⁹"),
        "0" to listOf(")", "⁰", "", "°", "º"),
        // Pontuação com conjunto que já existia no long-press (fonte única agora).
        "." to listOf("…", ",", "?", "", "!"),
        "," to listOf("", ":", ")", ";", "", "", "(", "\""),
        "?" to listOf("", "¿", "", "", "", "", "", "‽"),
        "!" to listOf("", "¡", "", "", "", "", "", "‼"),
        // Símbolos das camadas 1/3/4: ↑ = variante da família; →/← = vizinhos
        // na mesma fileira do catálogo (fechando o ciclo). Vazios = sem default.
        "@" to listOf("", "", "#", "", "", "", "/"),
        "#" to listOf("", "", "$", "", "", "", "@"),
        "$" to listOf("", "", "_", "", "", "", "#"),
        "_" to listOf("", "", "&", "", "", "", "$"),
        "&" to listOf("", "", "-", "", "", "", "_"),
        "-" to listOf("−", "", "+", "", "", "", "&"),
        "+" to listOf("±", "", "(", "", "", "", "-"),
        "(" to listOf("", "", ")", "", "", "", "+"),
        ")" to listOf("", "", "/", "", "", "", "("),
        "/" to listOf("÷", "", "\\", "", "", "", ")"),
        "\\" to listOf("", "", "|", "", "", "", "/"),
        "|" to listOf("", "", "•", "", "", "", "\\"),
        "•" to listOf("", "", "√", "", "", "", "|"),
        "√" to listOf("", "", "π", "", "", "", "•"),
        "π" to listOf("", "", "÷", "", "", "", "√"),
        "÷" to listOf("/", "", "×", "", "", "", "π"),
        "×" to listOf("*", "", "¶", "", "", "", "÷"),
        "¶" to listOf("", "", "∆", "", "", "", "×"),
        "∆" to listOf("", "", "£", "", "", "", "¶"),
        "£" to listOf("", "", "¢", "", "", "", "∆"),
        "¢" to listOf("", "", "€", "", "", "", "£"),
        "€" to listOf("", "", "¥", "", "", "", "¢"),
        "¥" to listOf("", "", "^", "", "", "", "€"),
        "^" to listOf("", "", "=", "", "", "", "¥"),
        "°" to listOf("º", "", "{", "", "", "", "^"),
        "=" to listOf("≠", "", "{", "", "", "", "°"),
        "{" to listOf("", "", "}", "", "", "", "="),
        "}" to listOf("", "", "\\", "", "", "", "{"),
        "[" to listOf("", "", "]", "", "", "", "✓"),
        "]" to listOf("", "", "", "", "", "", "["),
        "%" to listOf("‰", "", "©"),
        "©" to listOf("", "", "®", "", "", "", "%"),
        "®" to listOf("", "", "™", "", "", "", "©"),
        "™" to listOf("", "", "✓", "", "", "", "®"),
        "✓" to listOf("", "", "[", "", "", "", "™"),
        "~" to listOf("", "", "`", "", "", "", "∆"),
        "`" to listOf("", "", "|", "", "", "", "~"),
        "\"" to listOf("«", "", "»"),
        "'" to listOf("\"", "", "", "", "", "", ";"),
        ":" to listOf(";", "", "=", "", "", "", ""),
        ";" to listOf(":", "", "", "", "", "", ":"),
        "*" to listOf("•", "", "\"", "", "", "", "="),
        "−" to listOf("-"),
        "º" to listOf("°"),
        "ª" to listOf("°"),
    )

    /** Alternativas da tecla (mesma fonte do gesto direcional), para o long-press e a ajuda. */
    fun alternativesFor(key: String): List<String> = alternatives[key] ?: emptyList()

    /** Último item da faixa de long-press: ação de editar (nunca vira texto digitado). */
    const val EDIT_POPUP_LABEL = "✎ Editar"

    fun isEditPopupIndex(index: Int, itemCount: Int): Boolean =
        itemCount > 0 && index == itemCount - 1

    fun hasAlternatives(key: String): Boolean = alternatives.containsKey(key)

    /**
     * Glifos secundários desenhados na tecla, na posição da direção do gesto:
     * pares (direção 0-7, glifo) somente nas direções que têm alternativa.
     * Mesma fonte do mapa de [resolve] — sem tabela paralela. A chave deve vir
     * na caixa atual do render (maiúsculas retornam variantes maiúsculas).
     */
    fun cornerGlyphsFor(key: String): List<Pair<Int, String>> =
        alternatives[key].orEmpty().mapIndexedNotNull { direction, glyph ->
            if (glyph.isBlank()) null else direction to glyph
        }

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

    /** Direção pública de um deslocamento (mesmos setores do gesto direcional). */
    fun directionOf(dx: Float, dy: Float): Int = directionIndex(dx, dy)

    /** Função Fn da tecla (Q→Esc, A→Tab); qualquer outra tecla não tem função Fn. */
    fun fnKeyCodeFor(key: String): Int? = when (key.uppercase()) {
        "Q" -> KeyEvent.KEYCODE_ESCAPE
        "A" -> KeyEvent.KEYCODE_TAB
        else -> null
    }

    /**
     * Keycode p/ Ctrl+tecla: letras/dígitos e pontuação com keycode direto.
     * null = sem mapeamento (a tecla executa normalmente, Ctrl só desarma).
     */
    fun ctrlKeyCodeFor(key: String): Int? {
        if (key.length != 1) return null
        return when (val c = key[0]) {
            in 'a'..'z' -> KeyEvent.KEYCODE_A + (c - 'a')
            in 'A'..'Z' -> KeyEvent.KEYCODE_A + (c - 'A')
            in '0'..'9' -> KeyEvent.KEYCODE_0 + (c - '0')
            '.' -> KeyEvent.KEYCODE_PERIOD
            ',' -> KeyEvent.KEYCODE_COMMA
            '-' -> KeyEvent.KEYCODE_MINUS
            '=' -> KeyEvent.KEYCODE_EQUALS
            '/' -> KeyEvent.KEYCODE_SLASH
            ';' -> KeyEvent.KEYCODE_SEMICOLON
            '\'' -> KeyEvent.KEYCODE_APOSTROPHE
            '[' -> KeyEvent.KEYCODE_LEFT_BRACKET
            ']' -> KeyEvent.KEYCODE_RIGHT_BRACKET
            '\\' -> KeyEvent.KEYCODE_BACKSLASH
            '`' -> KeyEvent.KEYCODE_GRAVE
            else -> null
        }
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
            if (parts.size == 3 && parts[0].isNotEmpty() && parts[2].isNotBlank()) {
                parts[1].toIntOrNull()?.takeIf { it in 0..3 }?.let { slot ->
                    result.getOrPut(parts[0]) { MutableList(CORNER_COUNT) { "" } }[slot] = parts[2]
                }
            }
        }
        return result
    }

    // ----- Atalhos das 8 direções (v2): slots são as próprias direções 0-7.
    // O override do dono vence o default em qualquer direção; texto custom
    // é entregue verbatim pelo gesto (sem maiusculização do Shift).

    const val DIRECTION_COUNT = 8

    /** Texto customizado da direção, se houver; senão null. Chave casa em minúscula. */
    fun customGlyphFor(
        key: String,
        direction: Int,
        overrides: Map<String, List<String>>
    ): String? =
        overrides[key.lowercase()]?.getOrNull(direction)?.takeIf { it.isNotBlank() }

    /**
     * Valor final do gesto: override da direção (verbatim, sem tocar caixa)
     * vence; sem override, o default do mapa recebe a maiusculização do Shift
     * quando [uppercaseResult] é true.
     */
    fun resolveGestureValue(
        key: String,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        minDistancePx: Float,
        overrides: Map<String, List<String>>,
        uppercaseResult: Boolean
    ): String? {
        val dx = endX - startX
        val dy = endY - startY
        if (hypot(dx.toDouble(), dy.toDouble()) < minDistancePx.toDouble()) return null
        val direction = directionIndex(dx, dy)
        customGlyphFor(key, direction, overrides)?.let { return it }
        val glyph = alternatives[key]?.getOrNull(direction)?.takeIf { it.isNotBlank() } ?: return null
        return if (uppercaseResult) glyph.replaceFirstChar { it.uppercaseChar() } else glyph
    }

    /** Glifos desenhados nas 8 posições, com custom aplicado (inclusive sem default). */
    fun effectiveGlyphs(
        key: String,
        overrides: Map<String, List<String>>
    ): List<Pair<Int, String>> {
        val result = sortedMapOf<Int, String>()
        alternatives[key].orEmpty().forEachIndexed { direction, glyph ->
            if (glyph.isNotBlank()) result[direction] = glyph
        }
        // Direções especiais (Esc/Tab): valem como default quando não há override.
        for (direction in 0..7) {
            if (customGlyphFor(key, direction, overrides) == null) {
                specialDirectionKeyCode(key, direction)?.let { code ->
                    result[direction] = RibbonCommandCatalog.encodeKeyValue(code)
                }
            }
        }
        for (direction in 0..7) {
            customGlyphFor(key, direction, overrides)?.let { result[direction] = it }
        }
        return result.entries.map { it.key to it.value }
    }

    /** Lista do long-press (8 direções): custom no lugar do default, sem duplicar. */
    fun effectiveGestureAlternatives(
        key: String,
        overrides: Map<String, List<String>>
    ): List<String> =
        (0..7).mapNotNull { direction ->
            customGlyphFor(key, direction, overrides)
                ?: specialDirectionKeyCode(key, direction)?.let { RibbonCommandCatalog.encodeKeyValue(it) }
                ?: alternatives[key]?.getOrNull(direction)?.takeIf { it.isNotBlank() }
        }

    /**
     * Direções especiais impressas na tecla (sem override): Q inf. esquerda = Esc,
     * A esquerda = Tab. Qualquer outra tecla/direção não tem especial.
     */
    fun specialDirectionKeyCode(key: String, direction: Int): Int? = when {
        key.equals("Q", ignoreCase = true) && direction == 5 -> KeyEvent.KEYCODE_ESCAPE
        key.equals("A", ignoreCase = true) && direction == 6 -> KeyEvent.KEYCODE_TAB
        else -> null
    }

    /**
     * Codifica overrides v2 (slot = direção 0-7) com prefixo de tamanho da
     * chave: `"<tam>|<tecla>|<direção>|<texto>"` — suporta a tecla `|`.
     */
    fun encodeDirectionOverrides(overrides: Map<String, List<String>>): Set<String> =
        overrides.flatMap { (key, directions) ->
            val normalizedKey = key.lowercase()
            if (normalizedKey.isEmpty()) emptyList()
            else directions.mapIndexedNotNull { direction, text ->
                if (text.isBlank() || direction !in 0..7) null
                else "${normalizedKey.length}|$normalizedKey|$direction|$text"
            }
        }.toSet()

    /** Decodifica overrides v2 (prefixado ou clássico legado); corrompidos são ignorados. */
    fun decodeDirectionOverrides(entries: Set<String>?): Map<String, List<String>> {
        val result = mutableMapOf<String, MutableList<String>>()
        fun put(key: String, direction: Int, text: String) {
            if (key.isNotEmpty() && direction in 0..7 && text.isNotBlank()) {
                result.getOrPut(key.lowercase()) { MutableList(DIRECTION_COUNT) { "" } }[direction] = text
            }
        }
        entries.orEmpty().forEach { entry ->
            // Formato novo com prefixo de tamanho.
            val firstPipe = entry.indexOf('|')
            var decoded = false
            if (firstPipe > 0) {
                val keyLength = entry.substring(0, firstPipe).toIntOrNull()
                if (keyLength != null && keyLength > 0) {
                    val keyStart = firstPipe + 1
                    val keyEnd = keyStart + keyLength
                    if (keyEnd < entry.length && entry[keyEnd] == '|') {
                        val parts = entry.substring(keyEnd + 1).split('|', limit = 2)
                        if (parts.size == 2) {
                            parts[0].toIntOrNull()?.let { direction ->
                                put(entry.substring(keyStart, keyEnd), direction, parts[1])
                                decoded = true
                            }
                        }
                    }
                }
            }
            if (!decoded) {
                // Formato clássico "<tecla>|<direção>|<texto>" (gravado antes desta versão).
                val parts = entry.split('|', limit = 3)
                if (parts.size == 3) {
                    parts[1].toIntOrNull()?.let { direction -> put(parts[0], direction, parts[2]) }
                }
            }
        }
        return result
    }

    /**
     * Converte overrides v1 (slots TL=0, TR=1, BL=2, BR=3) para v2
     * (slots = direções 7, 1, 5, 3), preservando os textos já salvos.
     */
    fun migrateCornerOverrides(
        legacy: Map<String, List<String>>
    ): Map<String, List<String>> =
        legacy.mapValues { (_, corners) ->
            MutableList(DIRECTION_COUNT) { "" }.apply {
                for (slot in 0..3) {
                    val text = corners.getOrNull(slot).orEmpty()
                    if (text.isNotBlank()) this[directionForCornerSlot(slot)] = text
                }
            }
        }

    // ----- Tipo 1: lista customizável do long-press (popup por cima da tecla).

    /**
     * Codifica listas de long-press p/ um `StringSet` com prefixo de tamanho da
     * chave: `"<tam>|<tecla>|<indice>|<texto>"`. O prefixo permite tecla `|`
     * e texto com `|` sem ambiguidade; só itens não-vazios são gravados.
     */
    fun encodeLongPressOverrides(overrides: Map<String, List<String>>): Set<String> =
        overrides.flatMap { (key, items) ->
            val normalizedKey = key.lowercase()
            if (normalizedKey.isEmpty()) emptyList()
            else items.mapIndexedNotNull { index, text ->
                if (text.isBlank()) null else "${normalizedKey.length}|$normalizedKey|$index|$text"
            }
        }.toSet()

    /** Decodifica [encodeLongPressOverrides], ignorando entradas corrompidas. */
    fun decodeLongPressOverrides(entries: Set<String>?): Map<String, List<String>> {
        val byKey = mutableMapOf<String, MutableMap<Int, String>>()
        entries.orEmpty().forEach { entry ->
            val firstPipe = entry.indexOf('|')
            if (firstPipe <= 0) return@forEach
            val keyLength = entry.substring(0, firstPipe).toIntOrNull() ?: return@forEach
            val keyStart = firstPipe + 1
            val keyEnd = keyStart + keyLength
            if (keyLength <= 0 || keyEnd >= entry.length || entry[keyEnd] != '|') return@forEach
            val key = entry.substring(keyStart, keyEnd).lowercase()
            val rest = entry.substring(keyEnd + 1).split('|', limit = 2)
            if (rest.size != 2 || rest[1].isBlank()) return@forEach
            val index = rest[0].toIntOrNull() ?: return@forEach
            if (index < 0) return@forEach
            byKey.getOrPut(key) { mutableMapOf() }[index] = rest[1]
        }
        return byKey.mapValues { (_, items) -> items.entries.sortedBy { it.key }.map { it.value } }
    }

    /** Máximo de itens da lista customizada do long-press (limite da faixa). */
    const val LONG_PRESS_MAX_ITEMS = 12

    /**
     * Anexa um item à lista **editada na tela** ([current]); null se já atingiu
     * o máximo. A base é sempre a lista exibida/editada — nunca a salva anterior,
     * para remoções da sessão não ressuscitarem ao adicionar outro item.
     */
    fun appendLongPressItem(current: List<String>, newItem: String): List<String>? =
        if (current.size >= LONG_PRESS_MAX_ITEMS) null else current + newItem

    /**
     * Lista final do popup de long-press:
     * - com lista customizada p/ a tecla, ela vence inteira (verbatim, na ordem
     *   salva; único ajuste: item de uma letra minúscula vira maiúscula se a
     *   tecla está em caixa alta — paridade com os defaults);
     * - sem customizada, vale o comportamento atual (mapa do engine com as
     *   direções customizadas já aplicadas).
     */
    fun longPressAlternativesFor(
        key: String,
        directionOverrides: Map<String, List<String>>,
        longPressOverrides: Map<String, List<String>>
    ): List<String> {
        val custom = longPressOverrides[key.lowercase()]?.filter { it.isNotBlank() }
        if (!custom.isNullOrEmpty()) {
            val uppercaseKey = key.length == 1 && key[0].isUpperCase()
            return custom.map { item ->
                if (uppercaseKey && item.length == 1 && item[0].isLowerCase()) {
                    item.first().uppercaseChar().toString()
                } else {
                    item
                }
            }
        }
        return effectiveGestureAlternatives(key, directionOverrides)
    }

    const val CORNER_COUNT = 4
}
