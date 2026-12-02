package com.fernandomguez.nootas.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MicLevelTest {

    @Test
    fun silence_isZero() {
        assertEquals(0f, AudioRecordingService.amplitudeToLevel(0), 0f)
        assertEquals(0f, AudioRecordingService.amplitudeToLevel(-5), 0f)
    }

    @Test
    fun fullScale_isOne() {
        assertEquals(1f, AudioRecordingService.amplitudeToLevel(32767), 0.001f)
    }

    @Test
    fun belowNoiseFloor_isZero() {
        // -50 dB de 32767 ≈ 103: por debajo no se dibuja nada.
        assertEquals(0f, AudioRecordingService.amplitudeToLevel(50), 0f)
    }

    @Test
    fun normalSpeech_landsInTheMiddle() {
        // Voz a ~-20 dB (≈3277) => 0,6: se ve claramente sin saturar.
        val level = AudioRecordingService.amplitudeToLevel(3277)
        assertTrue(level in 0.55f..0.65f)
    }
}
