package com.meueditor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkshopBackupIntegrityTest {
    @Test
    fun calculatesStableSha256Checksum() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            WorkshopBackupIntegrity.checksum("abc")
        )
    }

    @Test
    fun rejectsModifiedPayloadAndMalformedChecksum() {
        val checksum = WorkshopBackupIntegrity.checksum("{\"theme\":\"Claro\"}")
        assertTrue(WorkshopBackupIntegrity.isValid("{\"theme\":\"Claro\"}", checksum))
        assertFalse(WorkshopBackupIntegrity.isValid("{\"theme\":\"Escuro\"}", checksum))
        assertFalse(WorkshopBackupIntegrity.isValid("payload", "not-a-checksum"))
    }
}
