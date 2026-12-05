package com.skime.pro

import org.junit.Assert.assertEquals
import org.junit.Test

class FoundationTest {
    @Test fun appIdentifierMatchesMandate() {
        assertEquals("com.skime.pro", Foundation.applicationId)
    }
}
