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

    /** Dados gerenciados pelo usuário que não devem ser embutidos em cada perfil. */
    fun isProfileManagedKey(key: String): Boolean =
        key.startsWith("workshop_profile_") ||
            key == "custom_layout_names" ||
            key.startsWith("custom_named_layout_")

    /**
     * Chaves antigas que precisam ser removidas para que uma restauração seja exata.
     * Credenciais e o ponto de recuperação nunca são removidos por esta política.
     */
    fun keysToRemove(
        existingKeys: Set<String>,
        importedKeys: Set<String>,
        preserveProfileData: Boolean
    ): Set<String> = existingKeys.filterTo(linkedSetOf()) { key ->
        key !in importedKeys &&
            key != "workshop_pre_restore_backup_v1" &&
            !isSensitiveKey(key) &&
            !(preserveProfileData && isProfileManagedKey(key))
    }
}
