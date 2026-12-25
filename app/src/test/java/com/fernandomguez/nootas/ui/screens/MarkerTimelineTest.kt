package com.fernandomguez.nootas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkerTimelineTest {

    @Test
    fun `cada marca se situa segun cuando ocurrio`() {
        assertEquals(0f, markerFraction(0, 60_000), 0.001f)
        assertEquals(0.5f, markerFraction(30_000, 60_000), 0.001f)
        assertEquals(1f, markerFraction(60_000, 60_000), 0.001f)
    }

    @Test
    fun `una marca por delante del cronometro queda al final de la linea`() {
        assertEquals(1f, markerFraction(60_400, 60_000), 0.001f)
        assertEquals(1f, markerFraction(300, 0), 0.001f)
    }
}
