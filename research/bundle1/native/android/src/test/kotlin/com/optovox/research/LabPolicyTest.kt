package com.optovox.research
import org.junit.Assert.*
import org.junit.Test
class LabPolicyTest {
    @Test fun bounds() {
        assertFalse(LabPolicy.levelAllowed(1,1))
        assertTrue(LabPolicy.levelAllowed(1,2))
        assertTrue(LabPolicy.levelAllowed(3,7))
        assertFalse(LabPolicy.levelAllowed(4,7))
        assertFalse(LabPolicy.levelAllowed(0,8))
        assertFalse(LabPolicy.levelAllowed(-1,8))
    }
    @Test fun timing() {
        assertEquals(15000L,LabPolicy.DURATION_MS)
        assertEquals(30000L,LabPolicy.COOLDOWN_MS)
        assertFalse(LabPolicy.expired(14999,15000))
        assertTrue(LabPolicy.expired(15000,15000))
    }
}
