package com.meueditor.app

import org.json.JSONArray
import java.util.Locale

/** Conversão e normalização dos dados de linhas do editor de disposição das teclas. */
internal object KeyboardLayoutRowsCodec {
    fun normalizeKey(key: String): String =
        if (key.length == 1 && key[0].isLetter()) key.lowercase(Locale.ROOT) else key

    fun toJson(rows: List<List<String>>): JSONArray {
        val result = JSONArray()
        rows.forEach { row ->
            val jsonRow = JSONArray()
            row.forEach { jsonRow.put(normalizeKey(it)) }
            result.put(jsonRow)
        }
        return result
    }

    fun fromJson(json: JSONArray): MutableList<MutableList<String>> {
        val result = mutableListOf<MutableList<String>>()
        for (i in 0 until json.length()) {
            val rowJson = json.optJSONArray(i) ?: continue
            val row = mutableListOf<String>()
            for (j in 0 until rowJson.length()) {
                val key = rowJson.optString(j, "")
                if (key.isNotEmpty()) row.add(normalizeKey(key))
            }
            if (row.isNotEmpty()) result.add(row)
        }
        return result
    }
}
