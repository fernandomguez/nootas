package com.fernandomguez.nootas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun `menos de una hora se escribe como mm ss`() {
        assertEquals("00:00", formatElapsed(0))
        assertEquals("17:35", formatElapsed(1_055_000))
        assertEquals("59:59", formatElapsed(3_599_999))
    }

    @Test
    fun `desde una hora se escribe como h mm ss`() {
        assertEquals("1:00:00", formatElapsed(3_600_000))
        assertEquals("1:02:05", formatElapsed(3_725_000))
    }
}
