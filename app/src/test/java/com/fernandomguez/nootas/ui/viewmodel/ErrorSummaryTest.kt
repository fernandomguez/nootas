package com.fernandomguez.nootas.ui.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class ErrorSummaryTest {

    @Test
    fun detailRedactsApiKeyAndIgnoresCause() {
        val e = IOException("Error upload (400): key=AIzaSECRET", RuntimeException("cause-secret"))
        val detail = ErrorSummary.detail(e, "AIzaSECRET")
        assertFalse(detail.contains("AIzaSECRET"))
        assertFalse(detail.contains("cause-secret"))
    }

    @Test
    fun summaryHidesRawServerBody() {
        val detail = ErrorSummary.detail(IOException("Error generateContent (429): {\"error\": {\"raw\": true}}"), "k")
        val summary = ErrorSummary.summarize(detail)
        assertFalse(summary.contains("{"))
        assertTrue(summary.contains("cuota"))
    }

    @Test
    fun networkErrorsAreSummarizedAsOffline() {
        val detail = ErrorSummary.detail(UnknownHostException("generativelanguage.googleapis.com"), null)
        assertTrue(ErrorSummary.summarize(detail).startsWith("Sin conexión"))
    }

    @Test
    fun maskKey() {
        assertEquals("AIza…xyz1", NotesViewModel.maskKey("AIzaSyABCDEFxyz1"))
    }

    @Test
    fun exportNameHasDateKeywordsAndSuffix() {
        val createdAt = java.util.Calendar.getInstance().apply { set(2026, 11, 2, 10, 30) }.timeInMillis
        assertEquals(
            "20261202_Ciclo_Krebs_Respiracion_Celular_Noota",
            NotesViewModel.exportBaseName("El ciclo de Krebs y la respiración celular", createdAt),
        )
        assertEquals(
            "20261202_Reunion_Equipo_Presupuesto_2027_Plan_Marketing_Noota",
            NotesViewModel.exportBaseName("Reunión de equipo: presupuesto 2027, plan de marketing y contratación", createdAt),
        )
        // Título por defecto (aún sin procesar): se quitan la fecha y la hora.
        assertEquals("20261202_Conferencia_Noota", NotesViewModel.exportBaseName("Conferencia · 02/12 10:30", createdAt))
        assertEquals("20261202_Noota", NotesViewModel.exportBaseName("…", createdAt))
    }
}
