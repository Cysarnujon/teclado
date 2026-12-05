package com.meueditor.app

import java.text.Normalizer
import java.util.Locale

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
}
