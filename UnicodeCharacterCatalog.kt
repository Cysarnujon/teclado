package com.meueditor.app

import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Catálogo offline baseado nos arquivos oficiais Unicode Character Database 18.0.0.
 * A lista é carregada sob demanda; a interface consulta somente páginas pequenas.
 */
internal object UnicodeCharacterCatalog {
    const val VERSION = "18.0.0"
    const val PAGE_SIZE = 100

    data class Entry(
        val codePoint: Int,
        val name: String,
        val generalCategory: String,
        val block: String,
        val script: String
    ) {
        val value: String get() = String(Character.toChars(codePoint))
        val hex: String get() = codePoint.toString(16).uppercase(Locale.ROOT).padStart(4, '0')
        val displayGlyph: String
            get() = when {
                generalCategory == "Cc" || generalCategory == "Cf" ||
                    generalCategory == "Zl" || generalCategory == "Zp" ||
                    generalCategory == "Co" -> "⟨$hex⟩"
                generalCategory.startsWith("M") -> "◌$value"
                generalCategory == "Zs" -> "␠"
                else -> value
            }
    }

    /** Categoria navegável (bloco Unicode ou escrita) com sua contagem de caracteres. */
    data class Category(
        val name: String,
        val count: Int
    )

    data class Page(
        val entries: List<Entry>,
        val total: Int,
        val pageIndex: Int,
        val pageCount: Int
    )

    /**
     * Lê o arquivo em lotes pequenos. Cada lote pode ser exibido antes de o
     * restante do catálogo terminar de descompactar e ser analisado.
     */
    fun loadBatches(
        input: InputStream,
        batchSize: Int = 2048,
        retainNames: Boolean = true,
        onBatch: (List<Entry>, Boolean) -> Unit
    ): Int {
        val safeBatchSize = batchSize.coerceAtLeast(128)
        var batch = ArrayList<Entry>(safeBatchSize)
        var total = 0
        // Bloco/escrita/categoria se repetem centenas de milhares de vezes:
        // compartilhar as mesmas instâncias evita estourar a memória do IME.
        val interned = HashMap<String, String>()
        fun intern(value: String): String = interned.getOrPut(value) { value }
        GZIPInputStream(input).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { line ->
                val parsed = parseLine(line) ?: return@forEach
                // Sem retainNames, o nome (a maior string de cada registro) não fica
                // residente; a grade usa o glifo e o código U+XXXX.
                val entry = parsed.copy(
                    name = if (retainNames) parsed.name else "",
                    generalCategory = intern(parsed.generalCategory),
                    block = intern(parsed.block),
                    script = intern(parsed.script)
                )
                batch.add(entry)
                total++
                if (batch.size >= safeBatchSize) {
                    onBatch(batch, false)
                    batch = ArrayList(safeBatchSize)
                }
            }
        }
        if (batch.isNotEmpty()) onBatch(batch, true)
        else onBatch(emptyList(), true)
        return total
    }

    fun parseLine(line: String): Entry? {
        if (line.isBlank() || line.startsWith("#")) return null
        val fields = line.split('\t')
        if (fields.size < 5) return null
        val cp = fields[0].toIntOrNull(16) ?: return null
        if (!Character.isValidCodePoint(cp) || cp in 0xD800..0xDFFF) return null
        return Entry(cp, fields[1], fields[2], fields[3], fields[4])
    }

    fun groupNames(entries: List<Entry>, byScript: Boolean): List<String> =
        entries.asSequence()
            .map { if (byScript) it.script else it.block }
            .distinct()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .toList()

    /** Agrupa por bloco ou escrita já com contagens, em ordem alfabética estável. */
    fun groupCounts(entries: List<Entry>, byScript: Boolean): List<Category> =
        entries.asSequence()
            .groupingBy { if (byScript) it.script else it.block }
            .eachCount()
            .entries
            .map { Category(it.key, it.value) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

    /** Inicial normalizada para o índice A–Z: sem acento, maiúscula; "#" para o restante. */
    fun categoryInitial(name: String): String {
        val first = name.trim().firstOrNull() ?: return "#"
        val normalized = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .uppercase(Locale.ROOT)
        return normalized.firstOrNull()?.takeIf { it in 'A'..'Z' }?.toString() ?: "#"
    }

    /** Iniciais presentes nas categorias, na ordem em que aparecem na lista ordenada. */
    fun categoryInitials(categories: List<Category>): List<String> =
        categories.map { categoryInitial(it.name) }.distinct()

    /** Filtra pelo índice A–Z; inicial vazia mantém todas as categorias. */
    fun filterByInitial(categories: List<Category>, initial: String): List<Category> =
        if (initial.isBlank()) categories
        else categories.filter { categoryInitial(it.name) == initial }

    /** Categoria vizinha na mesma lista (anterior/próxima), sem dar a volta nas pontas. */
    fun adjacentCategory(categories: List<Category>, currentName: String, delta: Int): Category? {
        if (categories.isEmpty() || delta == 0) return null
        val index = categories.indexOfFirst { it.name == currentName }
        if (index < 0) return null
        return categories.getOrNull(index + delta)
    }

    fun page(
        entries: List<Entry>,
        group: String,
        byScript: Boolean,
        query: String,
        pageIndex: Int,
        pageSize: Int = PAGE_SIZE
    ): Page {
        val normalized = query.trim().uppercase(Locale.ROOT)
        val codeQuery = normalized.removePrefix("U+").removePrefix("0X")
        // Uma busca por nome/código é global; o filtro de bloco/escrita só limita a navegação sem consulta.
        val useGroup = normalized.isEmpty() && group.isNotBlank() && group != "Todos"
        val matching = entries.asSequence().filter { entry ->
            (!useGroup || (if (byScript) entry.script else entry.block) == group) &&
                (normalized.isEmpty() ||
                    entry.name.contains(normalized) ||
                    entry.hex.contains(codeQuery) ||
                    entry.codePoint.toString() == normalized)
        }
        val total = matching.count()
        val safeSize = pageSize.coerceAtLeast(1)
        val pageCount = ((total + safeSize - 1) / safeSize).coerceAtLeast(1)
        val safePage = pageIndex.coerceIn(0, pageCount - 1)
        val items = matching.drop(safePage * safeSize).take(safeSize).toList()
        return Page(items, total, safePage, pageCount)
    }
}
