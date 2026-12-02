package com.fernandomguez.nootas.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun frontmatterIsExtractedAsMetadata() {
        val md = "---\ntitulo: \"Clase 1\"\ntemas:\n  - uno\n  - dos\n---\n# Resumen\nTexto"
        val parsed = parseMarkdown(md)
        assertEquals(listOf("titulo" to "Clase 1", "temas" to "uno, dos"), parsed.frontmatter)
        assertEquals(MdBlock.Heading(1, "Resumen"), parsed.blocks.first())
        assertTrue(parsed.blocks.none { it is MdBlock.Paragraph && it.text.contains("titulo") })
    }

    @Test
    fun bulletsTasksAndParagraphs() {
        val md = "## Tareas\n- [ ] pendiente\n- [x] hecha\n- viñeta\n\nlinea uno\nlinea dos"
        val blocks = parseMarkdown(md).blocks
        assertEquals(
            listOf(
                MdBlock.Heading(2, "Tareas"),
                MdBlock.Task("pendiente", checked = false, indent = 0),
                MdBlock.Task("hecha", checked = true, indent = 0),
                MdBlock.Bullet("viñeta", 0),
                MdBlock.Paragraph("linea uno linea dos"),
            ),
            blocks,
        )
    }

    @Test
    fun withoutFrontmatterEverythingIsBody() {
        val parsed = parseMarkdown("Hola **mundo**")
        assertTrue(parsed.frontmatter.isEmpty())
        assertEquals(listOf(MdBlock.Paragraph("Hola **mundo**")), parsed.blocks)
    }

    @Test
    fun inlineBoldRemovesMarkers() {
        assertEquals("Hola mundo y más", inlineMarkdown("Hola **mundo** y **más**").text)
    }
}
