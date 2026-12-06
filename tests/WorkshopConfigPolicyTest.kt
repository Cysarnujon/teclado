package com.meueditor.app

import org.junit.Assert.assertEquals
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
    @Test
    fun removesStaleOrdinaryPreferencesWhenApplyingSnapshot() {
        val removed = WorkshopConfigPolicy.keysToRemove(
            existingKeys = setOf("theme", "old_palette", "new_preference"),
            importedKeys = setOf("theme"),
            preserveProfileData = false
        )

        assertEquals(setOf("old_palette", "new_preference"), removed)
    }

    @Test
    fun profileRestorePreservesProfileRegistryAndNamedLayouts() {
        val existing = setOf(
            "theme",
            "workshop_profile_names_v1",
            "workshop_profile_daily",
            "custom_layout_names",
            "custom_named_layout_compact",
            "workshop_pre_restore_backup_v1",
            "api_key",
            "stale_preference"
        )
        val removed = WorkshopConfigPolicy.keysToRemove(
            existingKeys = existing,
            importedKeys = setOf("theme"),
            preserveProfileData = true
        )

        assertEquals(setOf("stale_preference"), removed)
    }

    @Test
    fun fullRestoreCanReplaceProfileAndNamedLayoutStoresButNeverSensitiveKeys() {
        val existing = setOf(
            "workshop_profile_names_v1",
            "workshop_profile_daily",
            "custom_layout_names",
            "custom_named_layout_compact",
            "workshop_pre_restore_backup_v1",
            "refresh_token",
            "stale_preference"
        )
        val removed = WorkshopConfigPolicy.keysToRemove(
            existingKeys = existing,
            importedKeys = emptySet(),
            preserveProfileData = false
        )

        assertEquals(
            setOf(
                "workshop_profile_names_v1",
                "workshop_profile_daily",
                "custom_layout_names",
                "custom_named_layout_compact",
                "stale_preference"
            ),
            removed
        )
    }

}
