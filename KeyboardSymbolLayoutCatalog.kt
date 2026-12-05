package com.meueditor.app

/** Linhas fixas dos layouts numéricos, de acentos, símbolos e calculadora. */
internal object KeyboardSymbolLayoutCatalog {
    fun rows(keyLayer: Int, showAccentKey: Boolean, showLanguageKey: Boolean): List<List<String>>? {
        val accent = if (showAccentKey) "áé" else "😀"
        val language = if (showLanguageKey) "🌐" else ","
        return when (keyLayer) {
            1 -> listOf(
                listOf("1","2","3","4","5","6","7","8","9","0"),
                listOf("@","#","$","_","&","-","+","(",")","/"),
                listOf("=\\<","*","\"","'",":",";","!","?","⌫"),
                listOf("ABC", accent, language, "1234", "ESPAÇO", ".", "↵")
            )
            2 -> listOf(
                listOf("á","à","â","ã","é","ê","í","ó","ô","õ"),
                listOf("ú","ü","Á","À","Â","Ã","É","Ê","Í","Ó"),
                listOf("Ô","Õ","Ú","Ü","°","º","⌫"),
                listOf("ABC", accent, language, "ESPAÇO", ".", "↵")
            )
            3 -> listOf(
                listOf("~","\\u0060","|","•","√","π","÷","×","¶","∆"),
                listOf("£","¢","€","¥","^","°","=","{","}","\\\\"),
                listOf("%","©","®","™","✓","[","]","⌫"),
                listOf("123","ABC", accent, language, "ESPAÇO", ".", "↵")
            )
            4 -> listOf(
                listOf("+","1","2","3","%"),
                listOf("−","4","5","6","ESPAÇO"),
                listOf("×","7","8","9","⌫"),
                listOf("÷","ABC",",","!?#","0","=",".","SHIFT")
            )
            else -> null
        }
    }
}
