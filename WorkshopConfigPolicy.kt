package com.meueditor.app

/** Regras compartilhadas para exportação e importação segura das configurações do Modo Oficina. */
internal object WorkshopConfigPolicy {
    private val sensitiveKeyFragments = listOf(
        "secret", "token", "password", "api_key", "credential"
    )

    fun isSensitiveKey(key: String): Boolean =
        sensitiveKeyFragments.any { key.contains(it, ignoreCase = true) }
}
