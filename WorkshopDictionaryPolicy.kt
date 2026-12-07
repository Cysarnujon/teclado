package com.meueditor.app

/** Normalização e importação segura de palavras do dicionário pessoal. */
internal object WorkshopDictionaryPolicy {
    private val validWord = Regex("[\\p{L}\\p{M}'’\\-]{1,48}")

    fun normalize(value: String): String = value.trim()

    fun isValidWord(value: String): Boolean = validWord.matches(normalize(value))

    fun parseImport(value: String): Set<String> = value
        .split(Regex("[,;\\n\\r]+"))
        .map(::normalize)
        .filter(::isValidWord)
        .toCollection(linkedSetOf())
}
