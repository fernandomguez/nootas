package com.fernandomguez.nootas.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptTemplatesTest {

    private val expectedTipo = mapOf(
        NoteTemplate.CLASS to "tipo: clase",
        NoteTemplate.MEETING to "tipo: reunion",
        NoteTemplate.CONVERSATION to "tipo: conversacion",
        NoteTemplate.TRANSCRIPT to "tipo: transcripcion",
    )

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
}
