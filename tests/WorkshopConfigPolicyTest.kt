package com.meueditor.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopConfigPolicyTest {
    @Test
    fun filtersSensitiveKeysRegardlessOfCaseOrSeparators() {
        listOf(
            "api_key", "apiKey", "API-KEY", "access_token", "refreshToken",
            "password", "user_secret", "private_key", "clientCredential",
            "authorization"
        ).forEach { key ->
            assertTrue("Sensitive key was not filtered: $key", WorkshopConfigPolicy.isSensitiveKey(key))
        }
    }

    @Test
    fun keepsOrdinaryPreferenceKeys() {
        listOf(
            "keyboard_theme", "key_height", "custom_key_widths",
            "workshop_macros_v1", "palette_favorites"
        ).forEach { key ->
            assertFalse("Ordinary key was incorrectly filtered: $key", WorkshopConfigPolicy.isSensitiveKey(key))
        }
    }
}
