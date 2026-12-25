package com.fernandomguez.nootas.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class PromptTemplatesTest {

    private val expectedTipo = mapOf(
        NoteTemplate.CLASS to "tipo: clase",
        NoteTemplate.MEETING to "tipo: reunion",
        NoteTemplate.CONVERSATION to "tipo: conversacion",
        NoteTemplate.TRANSCRIPT to "tipo: transcripcion",
    )

    /** SHA-256 del texto, con los finales de línea unificados (Windows). */
    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.replace("\r\n", "\n").toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    @Test
    fun withoutMarkers_promptIsExactlyThePreviousOne() {
        // Hashes calculados con el prompt anterior a las marcas. Solo se cambian si se quiere cambiar el prompt.
        val expected = mapOf(
            NoteTemplate.CLASS to "31ffd984962cdb946667845b2ce5caee98a6dd97be8b98e2bcc9070758ae0236",
            NoteTemplate.MEETING to "9acfab4f381909de060dc0483ddd426857264fc00da21d576e2efc253e8d605c",
            NoteTemplate.CONVERSATION to "52f4911addb8455d3bbf5f39de2654cbe2780675c3b876e971adeab86df16cd9",
            NoteTemplate.TRANSCRIPT to "e4bbaa9c434efbd9929128f7c8e0f3e4e383b71aad4b3d70e1f6a4126fabf008",
        )
        assertEquals(expected, NoteTemplate.entries.associateWith { sha256(PromptTemplates.getSystemPrompt(it)) })
    }

    /** Lo que las marcas añaden al final del prompt de siempre. */
    private fun markerBlock(template: NoteTemplate, vararg markersMs: Long): String {
        val plain = PromptTemplates.getSystemPrompt(template)
        val marked = PromptTemplates.getSystemPrompt(template, markersMs.toList())
        assertTrue("$template cambia el prompt de siempre", marked.startsWith(plain))
        return marked.removePrefix(plain)
    }

    @Test
    fun withMarkers_everyTemplateGetsTheCommonRules() {
        NoteTemplate.entries.forEach { template ->
            val block = markerBlock(template, 1_055_000)
            listOf(
                "17:35",
                "unos segundos tarde",
                "explicación completa",
                "un solo tramo importante",
                "con ⭐ al principio, sin crear una sección aparte ni cambiar el orden",
                "No inventes nada para rellenar",
                "no restan detalle",
                "tampoco `titulo:`",
            ).forEach { assertTrue("$template sin '$it'", block.contains(it)) }
        }
    }

    @Test
    fun markerTimes_areSortedAndShowHoursFromOneHour() {
        val block = markerBlock(NoteTemplate.CLASS, 3_600_000, 5_999, 3_599_999, 3_725_000)
        assertTrue(block.contains("00:05, 59:59, 1:00:00, 1:02:05"))
    }

    @Test
    fun markers_inClass_goOnHeadingOrBulletWithMoreDetail() {
        val block = markerBlock(NoteTemplate.CLASS, 1_000)
        assertTrue(block.contains("encabezado `###`"))
        assertTrue(block.contains("viñeta"))
        assertTrue(block.contains("más detalle"))
    }

    @Test
    fun markers_inMeeting_goOnTopicAgreementOrTask() {
        val block = markerBlock(NoteTemplate.MEETING, 1_000)
        assertTrue(block.contains("tema, acuerdo o tarea"))
        assertTrue(block.contains("más detalle"))
    }

    @Test
    fun markers_inConversation_goOnInterventionsWithoutSummarizing() {
        val block = markerBlock(NoteTemplate.CONVERSATION, 1_000)
        assertTrue(block.contains("cada intervención"))
        assertTrue(block.contains("no resumas"))
    }

    @Test
    fun markers_inTranscript_goBeforeTimestampWithoutChangingWords() {
        val block = markerBlock(NoteTemplate.TRANSCRIPT, 1_000)
        assertTrue(block.contains("delante de la marca de tiempo"))
        assertTrue(block.contains("sin cambiar ninguna palabra"))
        assertFalse(block.contains("más detalle"))
    }

    @Test
    fun everyTemplateRequiresYamlFrontmatter() {
        NoteTemplate.entries.forEach { template ->
            val prompt = PromptTemplates.getSystemPrompt(template)
            assertTrue("$template sin '---'", prompt.contains("---"))
        }
    }

    @Test
    fun everyTemplateDeclaresItsTipo() {
        NoteTemplate.entries.forEach { template ->
            val prompt = PromptTemplates.getSystemPrompt(template)
            val tipo = expectedTipo.getValue(template)
            assertTrue("$template sin '$tipo'", prompt.contains(tipo))
        }
    }

    @Test
    fun everyTemplateMentionsInaudibleMarker() {
        NoteTemplate.entries.forEach { template ->
            val prompt = PromptTemplates.getSystemPrompt(template)
            assertTrue("$template sin '[inaudible]'", prompt.contains("[inaudible]"))
        }
    }

    @Test
    fun notesAreAlwaysInSpanish_transcriptKeepsOriginalLanguage() {
        NoteTemplate.entries.filter { it != NoteTemplate.TRANSCRIPT }.forEach { template ->
            assertTrue("$template sin español fijo", PromptTemplates.getSystemPrompt(template).contains("SIEMPRE en español"))
        }
        assertTrue(PromptTemplates.getSystemPrompt(NoteTemplate.TRANSCRIPT).contains("No traduzcas"))
    }

    @Test
    fun everyTemplateAsksForATitle() {
        NoteTemplate.entries.forEach { template ->
            assertTrue("$template sin 'titulo:'", PromptTemplates.getSystemPrompt(template).contains("titulo:"))
        }
    }

    @Test
    fun examQuestions_onlyWhenAnExamIsMentioned() {
        val prompt = PromptTemplates.getSystemPrompt(NoteTemplate.CLASS)
        assertTrue(prompt.contains("SOLO si en el audio se habla explícitamente de un examen"))
    }

    @Test
    fun extractTitle_readsFrontmatter() {
        val md = "---\ntipo: clase\ntitulo: \"Derivadas parciales\"\n---\n# Clase"
        assertEquals("Derivadas parciales", PromptTemplates.extractTitle(md))
    }

    @Test
    fun extractTitle_nullWhenMissingOrPlaceholder() {
        assertNull(PromptTemplates.extractTitle("# Sin frontmatter\ntitulo: x"))
        assertNull(PromptTemplates.extractTitle("---\ntipo: clase\n---\n# Clase"))
        assertNull(PromptTemplates.extractTitle("---\ntitulo: \"\"\n---"))
        assertNull(PromptTemplates.extractTitle("---\ntitulo: \"[Título corto y reconocible]\"\n---"))
        // `titulo:` en el cuerpo no cuenta.
        assertNull(PromptTemplates.extractTitle("---\ntipo: clase\n---\ntitulo: Otro"))
    }

    @Test
    fun extractTitle_truncatesLongTitles() {
        val title = PromptTemplates.extractTitle("---\ntitulo: ${"a".repeat(100)}\n---")!!
        assertTrue(title.length <= 61 && title.endsWith("…"))
    }

    @Test
    fun replaceTitle_changesOnlyTheTitleLine_keepingLineEndings() {
        val md = "\n---\r\ntipo: clase\r\ntitulo: Viejo\r\n---\r\n# Clase\ntitulo: cuerpo\n\n"
        assertEquals(md.replace("titulo: Viejo", "titulo: \"Nuevo\""), PromptTemplates.replaceTitle(md, "Nuevo"))
    }

    @Test
    fun replaceTitle_escapesQuotesAndReadsThemBack() {
        val md = "---\ntitulo: \"Viejo\"\n---"
        val title = "El \"gran\" tema \\ fin \$1"
        val result = PromptTemplates.replaceTitle(md, title)
        assertEquals("---\ntitulo: \"El \\\"gran\\\" tema \\\\ fin \$1\"\n---", result)
        assertEquals(title, PromptTemplates.extractTitle(result))
    }

    @Test
    fun replaceTitle_addsNothingWithoutFrontmatterOrTitleLine() {
        listOf(
            "",
            "# Sin frontmatter\ntitulo: x",
            "---\ntitulo: sin cerrar",
            "---\ntipo: clase\n---\ntitulo: Otro",
        ).forEach { assertEquals(it, PromptTemplates.replaceTitle(it, "Nuevo")) }
    }
}
