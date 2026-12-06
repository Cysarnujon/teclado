package com.meueditor.app

import java.security.MessageDigest

/** SHA-256 usado para detectar alterações acidentais em backups exportados. */
internal object WorkshopBackupIntegrity {
    fun checksum(canonicalPayload: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(canonicalPayload.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    fun isValid(canonicalPayload: String, expected: String): Boolean =
        expected.matches(Regex("[0-9a-f]{64}")) && checksum(canonicalPayload) == expected
}
