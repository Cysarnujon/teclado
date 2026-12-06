package com.meueditor.app

import java.util.Locale

/** Regras compartilhadas para exportação e importação segura das configurações do Modo Oficina. */
internal object WorkshopConfigPolicy {
    private val sensitiveKeyFragments = listOf(
        "secret", "token", "password", "apikey", "credential",
        "privatekey", "accesskey", "authorization"
    )

    fun isSensitiveKey(key: String): Boolean {
        val normalized = key.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
        return sensitiveKeyFragments.any { normalized.contains(it) }
    }
}
