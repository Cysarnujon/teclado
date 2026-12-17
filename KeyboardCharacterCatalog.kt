package com.meueditor.app

/** Navegação estática das coleções e seções do painel de caracteres. */
internal object KeyboardCharacterCatalog {
    val collections = listOf(
        "Emojis", "GIFs", "Figurinhas", "Símbolos", "Elementos",
        "Kaomojis", "Textos", "Unicode", "★ Mais usados",
        "★ Favoritos", "Copiados"
    )

    val mediaSections = listOf(
        "GIFs", "Figurinhas", "Emojis", "Kaomojis", "Textos", "Copiados"
    )

    /**
     * Codifica os favoritos de caracteres para um `StringSet` do
     * `teclado_config`, preservando a ordem: cada entrada é `"<indice>|<caractere>"`
     * (mesmo padrão `caractere|contagem` já usado para o contador de uso). O
     * caractere pode conter `|` ou qualquer emoji/símbolo sem ambiguidade,
     * pois apenas o primeiro `|` separa o índice.
     */
    fun encodeFavoriteCharacters(favorites: List<String>): Set<String> =
        favorites.mapIndexed { index, character -> "$index|$character" }.toSet()

    /** Decodifica as entradas de [encodeFavoriteCharacters], ignorando entradas corrompidas. */
    fun decodeFavoriteCharacters(entries: Set<String>?): List<String> =
        entries.orEmpty()
            .mapNotNull { entry ->
                val split = entry.indexOf('|')
                if (split <= 0) null
                else entry.substring(0, split).toIntOrNull()?.let { index ->
                    index to entry.substring(split + 1)
                }
            }
            .sortedBy { it.first }
            .map { it.second }
            .filter { it.isNotEmpty() }
            .distinct()
}
