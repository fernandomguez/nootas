package com.fernandomguez.nootas.ui.viewmodel

import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.service.AudioRecordingService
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
    fun unclosedRecorderIsNotAsked() {
        assertEquals(AfterStop.KEEP_PENDING_UNCLOSED, NotesViewModel.afterStopAction(recorderClosed = false, stopFailed = false))
        assertEquals(AfterStop.KEEP_PENDING_UNCLOSED, NotesViewModel.afterStopAction(recorderClosed = false, stopFailed = true))
    }

    @Test
    fun validRecordingAsksInsteadOfProcessing() {
        assertEquals(AfterStop.ASK, NotesViewModel.afterStopAction(recorderClosed = true, stopFailed = false))
    }

    @Test
    fun failedStopIsNotAsked() {
        assertEquals(AfterStop.KEEP_PENDING_DAMAGED, NotesViewModel.afterStopAction(recorderClosed = true, stopFailed = true))
    }

    @Test
    fun cleanStopDiscardsOnlyRecordingsUnderOneSecond() {
        assertTrue(AudioRecordingService.shouldDiscardAudio(999, stopFailed = false))
        assertFalse(AudioRecordingService.shouldDiscardAudio(1_000, stopFailed = false))
    }

    @Test
    fun failedStopDiscardsOnlyRecordingsUnderTwoSeconds() {
        assertTrue(AudioRecordingService.shouldDiscardAudio(1_999, stopFailed = true))
        assertFalse(AudioRecordingService.shouldDiscardAudio(2_000, stopFailed = true))
    }

    @Test
    fun missingAudioIsBlamedOnDurationOnlyWhenShort() {
        assertEquals("La grabación era demasiado corta y se ha descartado.", NotesViewModel.noAudioMessage(1_999))
        assertEquals("No se pudo guardar la grabación.", NotesViewModel.noAudioMessage(2_000))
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

    @Test
    fun notificationShowsTheNumberOfMarks() {
        assertEquals("La grabación continúa aunque bloquees la pantalla", AudioRecordingService.notificationText(0))
        assertEquals("1 momento importante", AudioRecordingService.notificationText(1))
        assertEquals("3 momentos importantes", AudioRecordingService.notificationText(3))
    }
}
