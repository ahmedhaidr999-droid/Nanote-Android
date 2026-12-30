package com.nanote.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UidTest {
    private val shape = Regex("^[a-z0-9]+-[a-z0-9]+-[a-z0-9]{8}$")

    @Test
    fun `format matches web uid`() {
        val id = Uid.uid()
        assertTrue("uid shape: $id", shape.matches(id))
    }

    @Test
    fun `uids are unique`() {
        val a = Uid.uid()
        val b = Uid.uid()
        assertNotEquals(a, b)
    }
}

class HexColorTest {
    @Test
    fun `hex to rgb24 and back`() {
        assertEquals(0x1E6FF2, HexColor.hexToRgb24("#1E6FF2"))
        assertEquals("#1e6ff2", HexColor.rgb24ToHex(0x1E6FF2))
        assertEquals(0, HexColor.hexToRgb24("#000000"))
        assertEquals("#000000", HexColor.rgb24ToHex(0))
    }

    @Test
    fun `3-digit shorthand expands`() {
        assertEquals(0x11EEFF, HexColor.hexToRgb24("#1EF"))
    }
}
