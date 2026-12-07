package com.meueditor.app

/** Operações puras de movimentação e troca usadas pelo editor visual de teclas. */
internal object WorkshopLayoutEditor {
    fun move(
        rows: List<List<String>>,
        fromRow: Int,
        fromIndex: Int,
        toRow: Int,
        toIndex: Int
    ): List<List<String>>? {
        if (fromRow !in rows.indices || toRow !in rows.indices) return null
        if (fromIndex !in rows[fromRow].indices) return null
        if (toIndex !in 0..rows[toRow].size) return null

        val result = rows.map { it.toMutableList() }.toMutableList()
        val moving = result[fromRow].removeAt(fromIndex)
        val adjustedIndex = if (fromRow == toRow && fromIndex < toIndex) toIndex - 1 else toIndex
        result[toRow].add(adjustedIndex.coerceIn(0, result[toRow].size), moving)
        return result
    }

    fun swap(
        rows: List<List<String>>,
        rowA: Int,
        indexA: Int,
        rowB: Int,
        indexB: Int
    ): List<List<String>>? {
        if (rowA !in rows.indices || rowB !in rows.indices) return null
        if (indexA !in rows[rowA].indices || indexB !in rows[rowB].indices) return null
        val result = rows.map { it.toMutableList() }.toMutableList()
        val value = result[rowA][indexA]
        result[rowA][indexA] = result[rowB][indexB]
        result[rowB][indexB] = value
        return result
    }

    fun preservesKeys(original: List<List<String>>, updated: List<List<String>>): Boolean =
        original.flatten().groupingBy { it }.eachCount() ==
            updated.flatten().groupingBy { it }.eachCount()

    fun shouldResumeSession(hasPendingChanges: Boolean): Boolean = hasPendingChanges
}

/** Resolve tamanhos por camada, mantendo os valores globais antigos como fallback. */
internal object WorkshopKeySizePolicy {
    fun key(layer: Int, key: String): String {
        require(layer in 0..4) { "Unknown keyboard layer: $layer" }
        return "$layer|${KeyboardLayoutRowsCodec.normalizeKey(key)}"
    }

    fun resolve(
        layer: Int,
        key: String,
        values: Map<String, Int>,
        default: Int
    ): Int = values[key(layer, key)]
        ?: values[KeyboardLayoutRowsCodec.normalizeKey(key)]
        ?: default
}


/** Snapshot imutável de uma edição do layout, incluindo dimensões da camada. */
internal data class WorkshopLayoutSnapshot(
    val layer: Int,
    val rows: List<List<String>>,
    val widths: Map<String, Int>,
    val heights: Map<String, Int>,
    val customActions: Map<String, WorkshopCustomKeyAction> = emptyMap()
)

/** Histórico local da sessão do editor; nunca persiste alterações por conta própria. */
internal class WorkshopLayoutHistory(private val maxEntries: Int = 100) {
    private val undoEntries = mutableListOf<WorkshopLayoutSnapshot>()
    private val redoEntries = mutableListOf<WorkshopLayoutSnapshot>()

    init {
        require(maxEntries > 0) { "maxEntries must be greater than zero" }
    }

    val canUndo: Boolean get() = undoEntries.isNotEmpty()
    val canRedo: Boolean get() = redoEntries.isNotEmpty()

    fun record(snapshot: WorkshopLayoutSnapshot) {
        undoEntries.add(snapshot.copyDeep())
        if (undoEntries.size > maxEntries) undoEntries.removeAt(0)
        redoEntries.clear()
    }

    fun undo(current: WorkshopLayoutSnapshot): WorkshopLayoutSnapshot? {
        if (!canUndo) return null
        redoEntries.add(current.copyDeep())
        return undoEntries.removeAt(undoEntries.lastIndex).copyDeep()
    }

    fun redo(current: WorkshopLayoutSnapshot): WorkshopLayoutSnapshot? {
        if (!canRedo) return null
        undoEntries.add(current.copyDeep())
        if (undoEntries.size > maxEntries) undoEntries.removeAt(0)
        return redoEntries.removeAt(redoEntries.lastIndex).copyDeep()
    }

    fun clear() {
        undoEntries.clear()
        redoEntries.clear()
    }

    private fun WorkshopLayoutSnapshot.copyDeep() = copy(
        rows = rows.map { it.toList() },
        widths = widths.toMap(),
        heights = heights.toMap(),
        customActions = customActions.toMap()
    )
}
