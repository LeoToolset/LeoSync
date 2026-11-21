package com.sync2pc.app

import androidx.core.content.UnusedAppRestrictionsConstants
import com.sync2pc.app.ui.UnusedAppTip
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261120-497 (Punkt 7): Tipp «Berechtigungen behalten» nur bei aktiver Auto-Reset-Einschränkung, Fotoprofil, nicht zurückgestellt */
class UnusedAppTipTest {
    @Test fun restrictionActiveForApiStatuses() {
        assertTrue(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.API_30_BACKPORT))
        assertTrue(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.API_30))
        assertTrue(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.API_31))
    }

    @Test fun noRestrictionForDisabledErrorAndUnavailable() {
        assertFalse(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.DISABLED))
        assertFalse(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.ERROR))
        assertFalse(UnusedAppTip.isRestricting(UnusedAppRestrictionsConstants.FEATURE_NOT_AVAILABLE))
    }

    @Test fun showsOnlyWithPhotoProfileRestrictionAndNotSkipped() {
        assertTrue(UnusedAppTip.shouldShow(needsMedia = true, restricting = true, skipped = false))
        assertFalse(UnusedAppTip.shouldShow(needsMedia = false, restricting = true, skipped = false))
        assertFalse(UnusedAppTip.shouldShow(needsMedia = true, restricting = false, skipped = false))
        assertFalse(UnusedAppTip.shouldShow(needsMedia = true, restricting = true, skipped = true))
    }
}
