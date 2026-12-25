package com.fernandomguez.nootas.ui.viewmodel

import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteEditTest {

    private val text = "---\ntipo: clase\ntitulo: \"Viejo\"\n---\n# Clase"

    private fun note(
        status: NoteStatus = NoteStatus.COMPLETED,
        markdown: String? = text,
        title: String = "Viejo",
        edited: Boolean = false,
    ) = NoteEntity(
        id = 1,
        title = title,
        filePath = "/data/rec_1.m4a",
        templateType = "CLASS",
        status = status,
        markdownContent = markdown,
        createdAt = 0,
        editedByUser = edited,
    )

    private fun plan(note: NoteEntity, title: String = note.title, markdown: String? = note.markdownContent) =
        NotesViewModel.planEdit(note, title, markdown, processingQueued = false)

    @Test
    fun emptyTitleIsRejected() {
        listOf("", "   ", "\n").forEach {
            assertTrue(plan(note(), title = it) is NoteEdit.Rejected)
            assertTrue(plan(note(markdown = null), title = it) is NoteEdit.Rejected)
        }
    }

    @Test
    fun emptyTextIsRejected() {
        listOf(null, "", " \n ").forEach {
            assertTrue(plan(note(), markdown = it) is NoteEdit.Rejected)
        }
    }

    @Test
    fun notesBeingRecordedOrProcessedAreNotEdited() {
        assertTrue(plan(note(NoteStatus.RECORDING), title = "Nuevo") is NoteEdit.Rejected)
        assertTrue(plan(note(NoteStatus.PROCESSING), title = "Nuevo") is NoteEdit.Rejected)
        // Encolada (p. ej. esperando red) aunque siga en PENDING.
        val queued = NotesViewModel.planEdit(note(NoteStatus.PENDING), "Nuevo", text, processingQueued = true)
        assertTrue(queued is NoteEdit.Rejected)
    }

    @Test
    fun withoutChangesNothingIsSaved() {
        assertEquals(NoteEdit.Unchanged, plan(note()))
        assertEquals(NoteEdit.Unchanged, plan(note(), title = " Viejo "))
        assertEquals(NoteEdit.Unchanged, plan(note(markdown = null)))
    }

    @Test
    fun changedTextMarksTheNoteAsEdited() {
        val changed = "$text\nMás"
        assertEquals(NoteEdit.Save("Viejo", changed, true), plan(note(), markdown = changed))
    }

    @Test
    fun changedTitleIsCopiedToTheText() {
        assertEquals(
            NoteEdit.Save("Nuevo", text.replace("\"Viejo\"", "\"Nuevo\""), true),
            plan(note(), title = " Nuevo "),
        )
    }

    @Test
    fun titleLineInTheTextChangesTheTitle() {
        val changed = text.replace("Viejo", "Del texto")
        assertEquals(NoteEdit.Save("Del texto", changed, true), plan(note(), markdown = changed))
    }

    @Test
    fun titleFieldWinsOverTheTitleLine() {
        assertEquals(
            NoteEdit.Save("Del campo", text.replace("Viejo", "Del campo"), true),
            plan(note(), title = "Del campo", markdown = text.replace("Viejo", "Del texto")),
        )
    }

    @Test
    fun untouchedTitleLineKeepsTheTitleOfTheNote() {
        val note = note(title = "Otro título")
        val changed = "$text\nMás"
        assertEquals(NoteEdit.Save("Otro título", changed, true), plan(note, markdown = changed))
        // Sin línea `titulo:` tampoco cambia.
        val withoutLine = "---\ntipo: clase\n---\n# Clase"
        assertEquals(NoteEdit.Save("Otro título", withoutLine, true), plan(note, markdown = withoutLine))
    }

    @Test
    fun audioOnlyNoteSavesOnlyTheTitle() {
        val note = note(NoteStatus.PENDING, markdown = null)
        assertEquals(NoteEdit.Save("Nuevo", null, false), plan(note, title = "Nuevo", markdown = ""))
    }

    @Test
    fun onlyEditedTextAsksBeforeReprocessing() {
        assertTrue(needsReprocessConfirmation(note(edited = true)))
        // También al reintentar tras un fallo o mientras está pendiente.
        assertTrue(needsReprocessConfirmation(note(NoteStatus.ERROR, edited = true)))
        assertTrue(needsReprocessConfirmation(note(NoteStatus.PENDING, edited = true)))
        assertFalse(needsReprocessConfirmation(note()))
        assertFalse(needsReprocessConfirmation(note(NoteStatus.PENDING, markdown = null, edited = true)))
    }
}
