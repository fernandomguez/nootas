package com.fernandomguez.nootas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteTimesTest {

    private val markers = listOf(494_700L, 1_430_000L, 3_725_000L)

    private fun times(text: String, duration: Long = 4_000_000) = timeLinks(text, markers, duration).map { it.ms }

    @Test
    fun timeAfterStar_jumpsToTheRealMarker() {
        assertEquals(listOf(494_700L, 3_725_000L), times("⭐ (08:14) uno\n⭐ (1:02:05) dos"))
    }

    @Test
    fun slightlyWrongTime_snapsToTheNearestMarker() {
        assertEquals(listOf(1_430_000L), times("⭐ (23:10) idea"))
    }

    @Test
    fun timeFarFromEveryMarker_orWithoutStar_isNotALink() {
        assertTrue(times("⭐ (40:00) inventada").isEmpty())
        assertTrue(times("quedamos (08:14) mañana").isEmpty())
    }

    @Test
    fun transcriptTimestamp_isALinkWhileItFitsInTheAudio() {
        assertEquals(listOf(1_050_000L), times("⭐ [17:30] frase"))
        assertTrue(times("⭐ [17:30] frase", duration = 60_000).isEmpty())
    }

    @Test
    fun range_coversOnlyTheTime() {
        val text = "⭐ (08:14) uno"
        assertEquals("(08:14)", text.substring(timeLinks(text, markers, 0).single().range))
    }

    @Test
    fun hasTimeLinks_ignoresBoldAndOldNotes() {
        assertTrue(hasTimeLinks("⭐ **(08:14)** uno", markers, 0))
        assertFalse(hasTimeLinks("⭐ Nota de antes, sin horas", markers, 0))
    }
}
