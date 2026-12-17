package com.meueditor.app

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

/** Algoritmos puros usados pelo motor de sugestões e correção. */
internal object TypingTextAlgorithms {
    fun foldWord(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")

    fun matchWordCase(source: String, target: String): String = when {
        source.isNotEmpty() && source.all { it.isUpperCase() } -> target.uppercase(Locale.ROOT)
        source.firstOrNull()?.isUpperCase() == true -> target.replaceFirstChar { it.uppercase(Locale.ROOT) }
        else -> target
    }

    // Damerau-Levenshtein: considera também letras digitadas em ordem invertida.
    fun editDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            var best = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1])
                best = minOf(best, d[i - 2][j - 2] + 1)
            d[i][j] = best
        }
        return d[a.length][b.length]
    }

    /**
     * Único candidato a UMA edição de distância de [typed], ou null se não
     * houver nenhum ou houver mais de um igualmente plausível (aí não há como
     * escolher sem confirmação). Menos de 3 letras nunca corrige.
     */
    fun uniqueCloseCandidate(typed: String, candidates: List<String>): String? {
        val folded = foldWord(typed)
        if (folded.length < 3) return null
        return candidates.filter { editDistance(folded, foldWord(it)) == 1 }.singleOrNull()
    }

    /**
     * Ranking de sugestões: mais curtas primeiro, depois as mais aprendidas,
     * depois as de maior frequência no idioma; empate mantém a ordem de
     * entrada (sort estável).
     */
    fun rankSuggestions(
        words: List<String>,
        learnedCount: (String) -> Int,
        frequency: (String) -> Int
    ): List<String> = words.sortedWith(
        compareBy<String> { it.length }
            .thenByDescending { learnedCount(it) }
            .thenByDescending { frequency(it) }
    )
}

/** Avaliador seguro de expressões matemáticas digitadas no final do texto. */
internal object TypingMathEvaluator {
    private val trailingExprRegex = Regex("(?:^|[^0-9A-Za-z_.,])([0-9(][0-9.,+\\-−*×/÷%() ]*[0-9)%]=?)\\s*$")
    private val dateLikeRegex = Regex("^\\d{1,2}/\\d{1,2}/\\d{2,4}$")

    fun evaluateTrailing(textBeforeCursor: String): Pair<String, String>? {
        val match = trailingExprRegex.find(textBeforeCursor) ?: return null
        val rawMatched = match.groupValues[1]
        val expr = rawMatched.removeSuffix("=").trim()
        if (expr.length < 3 || dateLikeRegex.matches(expr)) return null
        if (!expr.any { it in charArrayOf('+', '-', '−', '*', '×', '/', '÷', '%') }) return null
        val normalized = expr
            .replace('−', '-')
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(" ", "")
        val result = parseExpression(normalized) ?: return null
        if (!result.isFinite()) return null
        val useComma = rawMatched.contains(',')
        val formatted = formatNumber(result, useComma)
        return rawMatched to formatted
    }

    private fun formatNumber(value: Double, useComma: Boolean): String {
        val text = if (abs(value - round(value)) < 1e-9 && abs(value) <= 9e15) {
            round(value).toLong().toString()
        } else {
            BigDecimal.valueOf(value)
                .setScale(6, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString()
        }
        return if (useComma) text.replace('.', ',') else text
    }

    private fun parseExpression(s: String): Double? {
        val parser = MathParser(s)
        val value = parser.parseAddSub() ?: return null
        return if (parser.isAtEnd()) value else null
    }

    private class MathParser(private val s: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos == s.length

        private fun peek(): Char? = if (pos < s.length) s[pos] else null

        private fun parsePrimary(): Double? {
            val ch = peek() ?: return null
            if (ch == '(') {
                pos++
                val v = parseAddSub() ?: return null
                if (peek() != ')') return null
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            if (pos == start) return null
            return s.substring(start, pos).toDoubleOrNull()
        }

        private fun parseUnaryAndPercent(): Double? {
            val ch = peek() ?: return null
            if (ch == '+') { pos++; return parseUnaryAndPercent() }
            if (ch == '-') { pos++; return parseUnaryAndPercent()?.let { -it } }
            var v = parsePrimary() ?: return null
            while (peek() == '%') {
                pos++
                v /= 100.0
            }
            return v
        }

        private fun parseMulDiv(): Double? {
            var left = parseUnaryAndPercent() ?: return null
            while (true) {
                when (peek()) {
                    '*' -> { pos++; val r = parseUnaryAndPercent() ?: return null; left *= r }
                    '/' -> { pos++; val r = parseUnaryAndPercent() ?: return null; if (abs(r) < 1e-12) return null; left /= r }
                    else -> return left
                }
            }
        }

        fun parseAddSub(): Double? {
            var left = parseMulDiv() ?: return null
            while (true) {
                when (peek()) {
                    '+' -> { pos++; val r = parseMulDiv() ?: return null; left += r }
                    '-' -> { pos++; val r = parseMulDiv() ?: return null; left -= r }
                    else -> return left
                }
            }
        }
    }
}
