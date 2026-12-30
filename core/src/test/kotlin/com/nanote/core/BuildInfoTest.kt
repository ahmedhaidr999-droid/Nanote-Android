package com.nanote.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildInfoTest {
    @Test
    fun `version is semver`() {
        assertTrue(BuildInfo.APP_VERSION.matches(Regex("\\d+\\.\\d+\\.\\d+")))
    }

    @Test
    fun `web base version is 1_9_1`() {
        assertEquals("1.9.1", BuildInfo.WEB_BASE_VERSION)
    }
}
