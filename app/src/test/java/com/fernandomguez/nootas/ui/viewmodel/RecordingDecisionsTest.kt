package com.fernandomguez.nootas.ui.viewmodel

import com.fernandomguez.nootas.data.local.NoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingDecisionsTest {

    @Test
    fun onlyRecordingNotesCanBeDiscarded() {
        assertTrue(NotesViewModel.canDiscardRecording(NoteStatus.RECORDING))
        NoteStatus.entries.filter { it != NoteStatus.RECORDING }.forEach {
            assertFalse("$it no debe descartarse", NotesViewModel.canDiscardRecording(it))
        }
    }

    @Test
    fun unclosedRecorderIsNeverAutoProcessed() {
        assertEquals(AfterStop.KEEP_PENDING_UNCLOSED, NotesViewModel.afterStopAction(recorderClosed = false, hasApiKey = true))
        assertEquals(AfterStop.KEEP_PENDING_UNCLOSED, NotesViewModel.afterStopAction(recorderClosed = false, hasApiKey = false))
    }

    @Test
    fun closedRecorderProcessesOnlyWithApiKey() {
        assertEquals(AfterStop.PROCESS, NotesViewModel.afterStopAction(recorderClosed = true, hasApiKey = true))
        assertEquals(AfterStop.ASK_API_KEY, NotesViewModel.afterStopAction(recorderClosed = true, hasApiKey = false))
    }

    @Test
    fun retryBlockedWhileUnclosedFileIsStillBeingWritten() {
        val path = "/data/rec_1.m4a"
        assertTrue(NotesViewModel.isFileStillBeingWritten(true, path, unclosedPath = path, currentPath = null))
        assertTrue(NotesViewModel.isFileStillBeingWritten(true, path, unclosedPath = null, currentPath = path))
        // Servicio ya parado: se permite el reintento.
        assertFalse(NotesViewModel.isFileStillBeingWritten(false, path, unclosedPath = path, currentPath = path))
        // Otra nota mientras se graba: se permite.
        assertFalse(NotesViewModel.isFileStillBeingWritten(true, "/data/otra.m4a", unclosedPath = path, currentPath = path))
    }
}
