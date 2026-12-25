package com.fernandomguez.nootas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioPlayerTest {

    @Test
    fun `una marca suena desde 5 segundos antes`() {
        assertEquals(1_050_000L, markerStartMs(1_055_000, durationMs = 3_000_000))
    }

    @Test
    fun `nunca salta por debajo de cero`() {
        assertEquals(0L, markerStartMs(3_000, durationMs = 60_000))
        assertEquals(0L, markerStartMs(0, durationMs = 60_000))
        assertEquals(0L, markerStartMs(90_000, durationMs = 2_000))
    }

    @Test
    fun `una marca posterior al final suena desde los ultimos 5 segundos`() {
        assertEquals(55_000L, markerStartMs(90_000, durationMs = 60_000))
    }

    @Test
    fun `sin duracion conocida no se recorta`() {
        assertEquals(85_000L, markerStartMs(90_000, durationMs = 0))
    }

    @Test
    fun `dos marcas en el mismo segundo dan un solo boton`() {
        assertEquals(listOf(1_000L, 2_000L), markerButtons(listOf(1_000, 1_900, 2_000)))
        assertEquals(emptyList<Long>(), markerButtons(emptyList()))
    }
}
