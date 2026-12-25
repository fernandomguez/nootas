package com.fernandomguez.nootas.ui.viewmodel

import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSearchTest {

    private fun note(id: Long, title: String, text: String? = null, mode: String = "CLASS") = NoteEntity(
        id = id,
        title = title,
        filePath = "/x/$id.m4a",
        templateType = mode,
        status = NoteStatus.COMPLETED,
        markdownContent = text,
        createdAt = 0,
    )

    private val notes = listOf(
        note(1, "Exámenes finales", "Fechas de entrega"),
        note(2, "Presupuesto", "Se habló del **examen** médico", "MEETING"),
        note(3, "Audio sin texto", null, "MEETING"),
    )

    private fun search(query: String, mode: String? = null) =
        NoteSearch().matchingIds(notes, NoteFilter(query, mode))

    @Test
    fun ignoraTildesYMayusculas() {
        assertEquals(setOf(1L, 2L), search("examen"))
        assertEquals(setOf(1L, 2L), search("EXÁMEN"))
        assertEquals(setOf(2L), search("medico"))
    }

    @Test
    fun laEnieSeTrataComoUnaMarca() {
        assertEquals("espana ano", normalizeForSearch("España Año"))
    }

    @Test
    fun busquedaVaciaDejaTodas() {
        assertEquals(setOf(1L, 2L, 3L), search(""))
        assertEquals(setOf(1L, 2L, 3L), search("   "))
        assertFalse(NoteFilter("  ").isActive)
        assertTrue(NoteFilter(templateType = "CLASS").isActive)
    }

    @Test
    fun notaSinTextoSeEncuentraPorElTitulo() {
        assertEquals(setOf(3L), search("sin texto"))
        assertEquals(emptySet<Long>(), search("zzz"))
    }

    @Test
    fun combinaBusquedaYModo() {
        assertEquals(setOf(2L), search("examen", "MEETING"))
        assertEquals(setOf(2L, 3L), search("", "MEETING"))
        assertEquals(emptySet<Long>(), search("fechas", "MEETING"))
    }

    @Test
    fun deLaCabeceraSoloBuscaLosValores() {
        val text = "---\ntipo: clase\ntitulo: \"Krebs\"\nasignatura_tema: \"Bioquímica\"\n---\nCuerpo: la **célula** viva"
        val found = { query: String ->
            NoteSearch().matchingIds(listOf(note(1, "x", text)), NoteFilter(query)).isNotEmpty()
        }
        assertTrue(found("bioquimica"))
        assertTrue(found("cuerpo: la celula viva"))
        assertFalse(found("clase"))
        assertFalse(found("titulo"))
        assertFalse(found("asignatura"))
    }

    @Test
    fun laCacheSigueLosCambiosDeLaNota() {
        val search = NoteSearch()
        val filter = NoteFilter("nuevo")
        assertEquals(emptySet<Long>(), search.matchingIds(listOf(note(1, "t", "viejo")), filter))
        assertEquals(setOf(1L), search.matchingIds(listOf(note(1, "t", "nuevo")), filter))
        assertEquals(emptySet<Long>(), search.matchingIds(listOf(note(1, "t", "otro")), filter))
    }

    @Test
    fun soloSeBorraLoSeleccionadoQueSeVe() {
        assertEquals(listOf(2L), idsToDelete(listOf(1L, 2L), listOf(2L, 3L), pending = false))
        assertEquals(emptyList<Long>(), idsToDelete(listOf(1L, 2L), listOf(1L, 2L), pending = true))
    }
}
