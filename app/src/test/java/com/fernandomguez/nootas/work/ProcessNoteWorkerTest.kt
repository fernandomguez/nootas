package com.fernandomguez.nootas.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ProcessNoteWorkerTest {

    @Test
    fun networkProblems_areRetried() {
        assertTrue(ProcessNoteWorker.isNetworkProblem(UnknownHostException("x")))
        assertTrue(ProcessNoteWorker.isNetworkProblem(SocketTimeoutException("x")))
        // Envuelto (p. ej. al ocultar la API key en el mensaje).
        assertTrue(ProcessNoteWorker.isNetworkProblem(IOException("x", UnknownHostException("y"))))
    }

    @Test
    fun apiErrors_areNotRetriedAsNetwork() {
        assertFalse(ProcessNoteWorker.isNetworkProblem(IOException("Error generateContent (400): bad")))
    }

    @Test
    fun noteId_isReadFromTags() {
        assertEquals(42L, ProcessNoteWorker.noteIdFrom(setOf(ProcessNoteWorker.TAG, "note:42")))
        assertNull(ProcessNoteWorker.noteIdFrom(setOf(ProcessNoteWorker.TAG)))
    }
}
