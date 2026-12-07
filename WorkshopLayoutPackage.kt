package com.meueditor.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pacote portátil do Modo Oficina. O formato é versionado e contém apenas
 * dados declarativos; nunca executa código ou expressões importadas.
 */
internal data class WorkshopLayoutPackage(
    val name: String,
    val layers: Map<Int, List<List<String>>>,
    val widths: Map<String, Int>,
    val heights: Map<String, Int>,
    val customActions: Map<String, WorkshopCustomKeyAction>
)

internal object WorkshopLayoutPackageCodec {
    const val FORMAT = "teclado-pro-layout"
    const val VERSION = 1
    private const val MAX_JSON_CHARS = 256_000
    private const val MAX_ROWS = 8
    private const val MAX_KEYS_PER_LAYER = 120
    private const val MAX_LABEL_LENGTH = 12

    fun encode(
        name: String,
        layers: Map<Int, List<List<String>>>,
        widths: Map<String, Int>,
        heights: Map<String, Int>,
        customActions: Map<String, WorkshopCustomKeyAction>
    ): String {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("name", name.trim().ifBlank { "Meu layout" })
        val layerObject = JSONObject()
        (0..4).forEach { layer ->
            val rows = layers[layer] ?: return@forEach
            if (rows.isEmpty()) return@forEach
            val jsonRows = JSONArray()
            rows.forEach { row ->
                val jsonRow = JSONArray()
                row.forEach { key -> jsonRow.put(KeyboardLayoutRowsCodec.normalizeKey(key)) }
                jsonRows.put(jsonRow)
            }
            layerObject.put(layer.toString(), jsonRows)
        }
        root.put("layers", layerObject)
        root.put("_widths", JSONObject().also { target ->
            widths.forEach { (key, value) -> target.put(key, value) }
        })
        root.put("_heights", JSONObject().also { target ->
            heights.forEach { (key, value) -> target.put(key, value) }
        })
        root.put("_customActions", JSONObject().also { target ->
            customActions.forEach { (key, action) ->
                target.put(KeyboardLayoutRowsCodec.normalizeKey(key), JSONObject().put("type", action.type).put("value", action.value))
            }
        })
        return root.toString(2)
    }

    fun decode(raw: String): WorkshopLayoutPackage {
        require(raw.isNotBlank()) { "O conteúdo está vazio." }
        require(raw.length <= MAX_JSON_CHARS) { "O arquivo excede o limite de 256 KB." }
        val root = try { JSONObject(raw) } catch (_: Exception) {
            throw IllegalArgumentException("JSON inválido ou incompleto.")
        }
        require(root.optString("format") == FORMAT) { "Este arquivo não é um pacote de layout do Teclado Pro." }
        require(root.optInt("version", -1) == VERSION) { "Versão de layout não suportada." }
        val layerObject = root.optJSONObject("layers")
            ?: throw IllegalArgumentException("O pacote não contém as camadas do teclado.")
        val layers = linkedMapOf<Int, List<List<String>>>()
        for (layer in 0..4) {
            val array = layerObject.optJSONArray(layer.toString()) ?: continue
            require(array.length() in 1..MAX_ROWS) { "A camada $layer deve ter de 1 a $MAX_ROWS fileiras." }
            val rows = mutableListOf<List<String>>()
            var totalKeys = 0
            for (rowIndex in 0 until array.length()) {
                val row = array.optJSONArray(rowIndex)
                    ?: throw IllegalArgumentException("Fileira inválida na camada $layer.")
                require(row.length() > 0) { "A camada $layer contém uma fileira vazia." }
                val keys = mutableListOf<String>()
                for (keyIndex in 0 until row.length()) {
                    val key = row.optString(keyIndex, "").trim()
                    require(key.isNotEmpty() && key.length <= MAX_LABEL_LENGTH && key.none { it.isWhitespace() }) {
                        "Rótulo de tecla inválido na camada $layer."
                    }
                    keys += KeyboardLayoutRowsCodec.normalizeKey(key)
                    totalKeys++
                }
                rows += keys
            }
            require(totalKeys <= MAX_KEYS_PER_LAYER) { "A camada $layer excede o limite de teclas." }
            layers[layer] = rows
        }
        require(layers.isNotEmpty()) { "Nenhuma camada válida foi encontrada." }

        val allKeys = layers.values.flatten().flatten().toSet()
        val widths = readDimensions(root.optJSONObject("_widths"), 50, 200, "largura")
        val heights = readDimensions(root.optJSONObject("_heights"), 24, 96, "altura")
        val actionsObject = root.optJSONObject("_customActions") ?: JSONObject()
        val actions = linkedMapOf<String, WorkshopCustomKeyAction>()
        val actionKeys = actionsObject.keys()
        while (actionKeys.hasNext()) {
            val rawKey = actionKeys.next().trim()
            val key = KeyboardLayoutRowsCodec.normalizeKey(rawKey)
            require(key in allKeys) { "A ação personalizada '$key' não corresponde a nenhuma tecla do pacote." }
            require(key !in actions) { "Há ações duplicadas para a tecla '$key' após normalização." }
            val item = actionsObject.optJSONObject(rawKey)
                ?: throw IllegalArgumentException("Ação personalizada inválida para '$key'.")
            val action = WorkshopCustomKeyAction(item.optString("type"), item.optString("value"))
            val error = WorkshopCustomKeyPolicy.validationError(key, action, emptySet())
            require(error == null) { error ?: "Ação personalizada inválida." }
            actions[key] = action
        }
        return WorkshopLayoutPackage(
            name = root.optString("name", "Layout importado").take(60),
            layers = layers,
            widths = widths,
            heights = heights,
            customActions = actions
        )
    }

    private fun readDimensions(
        source: JSONObject?,
        min: Int,
        max: Int,
        label: String
    ): Map<String, Int> {
        if (source == null) return emptyMap()
        val result = linkedMapOf<String, Int>()
        val keys = source.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = source.opt(key)
            require(value is Number) { "Valor de $label inválido para '$key'." }
            val number = value.toInt()
            require(number in min..max) { "$label de '$key' deve ficar entre $min e $max." }
            val layerPrefix = key.substringBefore('|', "")
            require(layerPrefix.isEmpty() || layerPrefix.toIntOrNull()?.let { it in 0..4 } == true) {
                "Camada inválida na dimensão '$key'."
            }
            val separator = key.indexOf('|')
            val normalizedKey = if (separator >= 0) {
                key.substring(0, separator + 1) + KeyboardLayoutRowsCodec.normalizeKey(key.substring(separator + 1))
            } else KeyboardLayoutRowsCodec.normalizeKey(key)
            result[normalizedKey] = number
        }
        return result
    }
}
