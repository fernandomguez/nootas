package com.fernandomguez.nootas.data.local

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkersTest {

    @Test
    fun empty_hasNoMarkers() {
        assertEquals(emptyList<Long>(), parseMarkers(""))
        assertEquals("", formatMarkers(emptyList()))
    }

    @Test
    fun severalMarkers_areReadAndWrittenInOrder() {
        assertEquals(listOf(1_055_000L, 1_700_000L), parseMarkers("1700000,1055000"))
        assertEquals("1055000,1700000", formatMarkers(listOf(1_700_000L, 1_055_000L)))
    }

    @Test
    fun corruptText_keepsOnlyValidValues() {
        assertEquals(emptyList<Long>(), parseMarkers("basura"))
        assertEquals(
            listOf(0L, 2000L, 5000L),
            parseMarkers("5000, abc,,-1,1.5,99999999999999999999, 2000 ,0,"),
        )
        assertEquals("10", formatMarkers(listOf(-5L, 10L)))
    }

    @Test
    fun addMarker_appendsAtTheEnd() {
        assertEquals(listOf(1_000L), addMarker(emptyList(), 1_000L))
        assertEquals(listOf(1_000L, 2_500L), addMarker(listOf(1_000L), 2_500L))
        assertEquals(listOf(0L), addMarker(emptyList(), -3L))
    }

    @Test
    fun undoMarker_removesOnlyTheLastOne() {
        assertEquals(listOf(1_000L), undoMarker(listOf(1_000L, 2_500L)))
        assertEquals(emptyList<Long>(), undoMarker(listOf(1_000L)))
        assertEquals(emptyList<Long>(), undoMarker(emptyList()))
    }
}
