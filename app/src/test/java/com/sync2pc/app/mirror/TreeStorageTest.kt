package com.sync2pc.app.mirror

import com.sync2pc.app.mirror.TreeStorage.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Zuordnung Ordnerkennung -> Laufwerk für das Speicherbudget (SYNC-20261120-508) */
class TreeStorageTest {
    private val ext = TreeStorage.EXTERNAL_STORAGE_AUTHORITY
    private val dl = "com.android.providers.downloads.documents"

    @Test fun primaryIsInternal() {
        assertEquals(Target.Internal, TreeStorage.of("primary:", ext))
        assertEquals(Target.Internal, TreeStorage.of("primary:Documents/Scans", ext))
    }

    @Test fun volumeIdIsRemovableStorage() {
        assertEquals(Target.Volume("1234-ABCD"), TreeStorage.of("1234-ABCD:", ext))
        assertEquals(Target.Volume("1234-ABCD"), TreeStorage.of("1234-ABCD:DCIM/Kamera", ext))
        assertEquals(Target.Volume("0a1b2c3d-1111-2222-3333-444455556666"), TreeStorage.of("0a1b2c3d-1111-2222-3333-444455556666:Musik", ext))
    }

    @Test fun rawInternalPathIsInternal() {
        assertEquals(Target.Internal, TreeStorage.of("raw:/storage/emulated/0/Download/Test", dl))
        assertEquals(Target.Internal, TreeStorage.of("raw:/storage/emulated/10", dl))
        assertEquals(Target.Internal, TreeStorage.of("raw:/sdcard/Download", dl))
    }

    @Test fun rawOtherPathIsUsedDirectly() {
        assertEquals(Target.Path("/storage/1234-ABCD/DCIM"), TreeStorage.of("raw:/storage/1234-ABCD/DCIM/", dl))
        assertEquals(Target.Path("/storage/1234-ABCD"), TreeStorage.of("/storage/1234-ABCD", dl))
    }

    @Test fun undeterminableMeansUnknown() {
        // Nummern-Kennungen des Download-Anbieters
        assertEquals(Target.Unknown, TreeStorage.of("msf:12", dl))
        assertEquals(Target.Unknown, TreeStorage.of("msd:690", dl))
        // fremder Anbieter mit «primary:»- oder Datenträger-ähnlicher Kennung
        assertEquals(Target.Unknown, TreeStorage.of("primary:Download", "com.example.cloud.documents"))
        assertEquals(Target.Unknown, TreeStorage.of("1234-ABCD:DCIM", "com.example.cloud.documents"))
        assertEquals(Target.Unknown, TreeStorage.of("1234-ABCD:DCIM", null))
        // Dokumentenwurzel, Zahl, Müll
        assertEquals(Target.Unknown, TreeStorage.of("home:Docs", ext))
        assertEquals(Target.Unknown, TreeStorage.of("12:abc", ext))
        assertEquals(Target.Unknown, TreeStorage.of("nocolon", ext))
        assertEquals(Target.Unknown, TreeStorage.of(":x", ext))
        assertEquals(Target.Unknown, TreeStorage.of("", ext))
        assertEquals(Target.Unknown, TreeStorage.of(null, ext))
        assertEquals(Target.Unknown, TreeStorage.of("raw:relativ/ohne/slash", dl))
        assertEquals(Target.Unknown, TreeStorage.of("raw:/", dl))
    }

    @Test fun sameVolumeIgnoresCaseAndNull() {
        assertTrue(TreeStorage.sameVolume("1234-ABCD", "1234-abcd"))
        assertTrue(TreeStorage.sameVolume("1234-ABCD", "1234-ABCD"))
        assertFalse(TreeStorage.sameVolume("1234-ABCD", "9999-ABCD"))
        assertFalse(TreeStorage.sameVolume("1234-ABCD", null))
        assertFalse(TreeStorage.sameVolume("", ""))
    }
}
