package com.meueditor.app

/** Operações puras de movimentação, troca, inserção e remoção usadas pelo editor visual de teclas. */
internal object WorkshopLayoutEditor {
    fun move(
        rows: List<List<String>>,
        fromRow: Int,
        fromIndex: Int,
        toRow: Int,
        toIndex: Int
    ): List<List<String>>? {
        if (!isValidPosition(rows, fromRow, fromIndex)) return null
        if (!isValidInsertPosition(rows, toRow, toIndex)) return null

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
        if (!isValidPosition(rows, rowA, indexA)) return null
        if (!isValidPosition(rows, rowB, indexB)) return null
        val result = rows.map { it.toMutableList() }.toMutableList()
        val value = result[rowA][indexA]
        result[rowA][indexA] = result[rowB][indexB]
        result[rowB][indexB] = value
        return result
    }

    /** Insere uma tecla em uma posição específica. */
    fun insert(
        rows: List<List<String>>,
        key: String,
        row: Int,
        index: Int
    ): List<List<String>>? {
        if (!isValidInsertPosition(rows, row, index)) return null
        val result = rows.map { it.toMutableList() }.toMutableList()
        result[row].add(index.coerceIn(0, result[row].size), key)
        return result
    }

    /** Remove uma tecla de uma posição específica. Retorna null se a linha ficar vazia. */
    fun remove(
        rows: List<List<String>>,
        row: Int,
        index: Int
    ): List<List<String>>? {
        if (!isValidPosition(rows, row, index)) return null
        val result = rows.map { it.toMutableList() }.toMutableList()
        result[row].removeAt(index)
        if (result[row].isEmpty()) return null
        return result
    }

    /** Duplica uma tecla, inserindo a cópia na posição imediatamente após a original. */
    fun duplicate(
        rows: List<List<String>>,
        row: Int,
        index: Int
    ): List<List<String>>? {
        if (!isValidPosition(rows, row, index)) return null
        val key = rows[row][index]
        return insert(rows, key, row, index + 1)
    }

    /** Verifica se uma posição de leitura é válida. */
    fun isValidPosition(rows: List<List<String>>, row: Int, index: Int): Boolean {
        return row in rows.indices && index in rows[row].indices
    }

    /** Verifica se uma posição de inserção é válida (índice pode estar no final da linha). */
    fun isValidInsertPosition(rows: List<List<String>>, row: Int, index: Int): Boolean {
        return row in rows.indices && index in 0..rows[row].size
    }

    fun preservesKeys(original: List<List<String>>, updated: List<List<String>>): Boolean =
        original.flatten().groupingBy { it }.eachCount() ==
            updated.flatten().groupingBy { it }.eachCount()

    /**
     * Aceita um layout salvo pelo Editor como snapshot válido.
     *
     * A cardinalidade pode diferir do layout padrão: o Editor permite inserir,
     * duplicar, remover e criar teclas customizadas. Layouts legados gravados
     * com a contagem exata de teclas continuam aceitos, pois também são
     * estruturalmente válidos. Apenas dados corrompidos (sem linhas, com linha
     * vazia ou com tecla em branco) são rejeitados.
     */
    fun acceptsSavedLayout(savedRows: List<List<String>>): Boolean =
        savedRows.isNotEmpty() && savedRows.all { row ->
            row.isNotEmpty() && row.all { it.isNotBlank() }
        }

    /** Retorna [savedRows] quando aceito pelo Editor; caso contrário, [defaultRows]. */
    fun resolveSavedLayout(
        defaultRows: List<List<String>>,
        savedRows: List<List<String>>?
    ): List<List<String>> =
        if (savedRows != null && acceptsSavedLayout(savedRows)) savedRows else defaultRows

    fun shouldResumeSession(hasPendingChanges: Boolean): Boolean = hasPendingChanges

    /** O fechamento precisa de confirmação somente com Editor ativo e alterações pendentes. */
    fun shouldConfirmDiscard(editorActive: Boolean, hasPendingChanges: Boolean): Boolean =
        editorActive && hasPendingChanges
}

/** Limites de dimensão por eixo para teclas do editor. */
internal object WorkshopKeySizePolicy {
    const val MIN_WIDTH_PERCENT = 50
    const val MAX_WIDTH_PERCENT = 300
    const val MIN_HEIGHT_PERCENT = 24
    const val MAX_HEIGHT_PERCENT = 200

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

    /** Valida se um percentual de largura está dentro dos limites permitidos. */
    fun isValidWidthPercent(value: Int): Boolean = value in MIN_WIDTH_PERCENT..MAX_WIDTH_PERCENT

    /** Valida se um percentual de altura está dentro dos limites permitidos. */
    fun isValidHeightPercent(value: Int): Boolean = value in MIN_HEIGHT_PERCENT..MAX_HEIGHT_PERCENT

    /** Ajusta um valor de largura para os limites permitidos. */
    fun clampWidthPercent(value: Int): Int = value.coerceIn(MIN_WIDTH_PERCENT, MAX_WIDTH_PERCENT)

    /** Ajusta um valor de altura para os limites permitidos. */
    fun clampHeightPercent(value: Int): Int = value.coerceIn(MIN_HEIGHT_PERCENT, MAX_HEIGHT_PERCENT)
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
