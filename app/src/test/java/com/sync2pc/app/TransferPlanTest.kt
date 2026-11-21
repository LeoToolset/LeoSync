package com.sync2pc.app

import com.sync2pc.app.mirror.TransferPlan
import org.junit.Assert.assertEquals
import org.junit.Test

class TransferPlanTest {
    @Test fun smallFilesFirst() {
        val sizes = listOf(500L, 3L, 70L, 3L)
        assertEquals(listOf(3L, 3L, 70L, 500L), TransferPlan.smallFirst(sizes) { it })
    }
}
