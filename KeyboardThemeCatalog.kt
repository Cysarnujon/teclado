package com.meueditor.app

/** Paletas-base do teclado; cores personalizadas continuam sendo aplicadas pelo serviço. */
internal object KeyboardThemeCatalog {
    fun keyPalette(theme: String): Triple<String, String, String> = when (theme) {
        "Google" -> Triple("#D3D9E3", "#FFFFFF", "#AECBFA")
        "Claro" -> Triple("#E5E7EB", "#FFFFFF", "#2563EB")
        "Azul" -> Triple("#172554", "#1E40AF", "#38BDF8")
        "Roxo" -> Triple("#2E1065", "#4C1D95", "#A78BFA")
        // Preset novo (default de instalação nova); o Escuro salvo continua no else abaixo.
        "CinzaEscuro" -> Triple("#202226", "#2E3238", "#2563EB")
        else -> Triple("#0D0D10", "#2C2C34", "#2563EB")
    }
}
