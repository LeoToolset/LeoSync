package com.sync2pc.app

import com.sync2pc.app.data.ProfileKeys
import com.sync2pc.app.mirror.TransferIntegrity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** SYNC-20261120-475: Schlüsselabgrenzung der profilbezogenen Merker (Profil 1 gegen Profil 12) */
class ProfileKeysTest {
    @Test fun identityKeysOfProfile1DoNotMatchProfile12() {
        val all = listOf(
            TransferIntegrity.identityKey(1, "Docs/A.pdf"), TransferIntegrity.identityKey(12, "Docs/A.pdf"),
            TransferIntegrity.identityKey(1, "b.txt"), TransferIntegrity.identityKey(112, "b.txt"),
            TransferIntegrity.identityKey(21, "b.txt"),
        )
        assertEquals(listOf("1|docs/a.pdf", "1|b.txt"), ProfileKeys.ownedIdentityKeys(all, 1))
        assertEquals(listOf("12|docs/a.pdf"), ProfileKeys.ownedIdentityKeys(all, 12))
        assertEquals(emptyList<String>(), ProfileKeys.ownedIdentityKeys(all, 2))
    }

    @Test fun hintKeysAreExactPerProfile() {
        val all = listOf(
            "renameOff|1|content://tree/a", "zerotime|1|content://tree/a",
            "renameOff|12|content://tree/b", "zerotime|12|content://tree/b",
            "renameOff|21|content://tree/c", "other|1|x",
        )
        assertEquals(listOf("renameOff|1|content://tree/a", "zerotime|1|content://tree/a"), ProfileKeys.ownedHintKeys(all, 1))
        assertEquals(listOf("renameOff|12|content://tree/b", "zerotime|12|content://tree/b"), ProfileKeys.ownedHintKeys(all, 12))
    }

    @Test fun trashNameKeyIsExact() {
        assertEquals("pc_rejects_1", ProfileKeys.trashNameKey(1))
        assertFalse(ProfileKeys.trashNameKey(1) == ProfileKeys.trashNameKey(12))
        // Die Schlüssel von PcTrashNameMemory ("pc_rejects_<id>") werden komplett verglichen, nie als Präfix
        assertEquals("pc_rejects_12", ProfileKeys.trashNameKey(12))
    }
}
