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
    fun numberedListsKeepTheWrittenNumberAndIndent() {
        val md = "1. uno\n2) dos\n   7. anidado\n\n10. diez"
        assertEquals(
            listOf(
                MdBlock.Numbered("1.", "uno", 0),
                MdBlock.Numbered("2)", "dos", 0),
                MdBlock.Numbered("7.", "anidado", 1),
                MdBlock.Numbered("10.", "diez", 0),
            ),
            parseMarkdown(md).blocks,
        )
    }

    @Test
    fun numberedListRightAfterParagraph() {
        assertEquals(
            listOf(MdBlock.Paragraph("Pasos:"), MdBlock.Numbered("1.", "⭐ abrir", 0)),
            parseMarkdown("Pasos:\n1. ⭐ abrir").blocks,
        )
    }

    @Test
    fun yearsAndDecimalsAreNotLists() {
        assertEquals(
            listOf(MdBlock.Paragraph("2024. Fue un año")),
            parseMarkdown("2024. Fue un año").blocks,
        )
        assertEquals(listOf(MdBlock.Paragraph("1.5 horas")), parseMarkdown("1.5 horas").blocks)
    }

    @Test
    fun tableWithAndWithoutOuterPipes() {
        val expected = listOf(
            MdBlock.Table(listOf("Concepto", "Valor"), listOf(listOf("**uno**", "1"), listOf("dos", "2"))),
        )
        assertEquals(
            expected,
            parseMarkdown("| Concepto | Valor |\n|---|:---:|\n| **uno** | 1 |\n| dos | 2 |").blocks,
        )
        assertEquals(
            expected,
            parseMarkdown("Concepto | Valor\n :--- | ---: \n**uno** | 1\ndos | 2").blocks,
        )
    }

    @Test
    fun tableKeepsEscapedPipesAndEmptyCells() {
        val md = "| a | b |\n|---|---|\n| x \\| y | |\n| | z\\| |"
        assertEquals(
            listOf(MdBlock.Table(listOf("a", "b"), listOf(listOf("x | y", ""), listOf("", "z|")))),
            parseMarkdown(md).blocks,
        )
    }

    @Test
    fun tableWithUnevenRowsKeepsAllTheText() {
        val md = "| a | b |\n|---|---|\n| 1 |\n| 1 | 2 | 3 |"
        assertEquals(
            listOf(
                MdBlock.Table(
                    listOf("a", "b", ""),
                    listOf(listOf("1", "", ""), listOf("1", "2", "3")),
                ),
            ),
            parseMarkdown(md).blocks,
        )
    }

    @Test
    fun tableEndsAtTheNextBlock() {
        val md = "⭐ Antes\n| a |\n|---|\n| 1 |\n- viñeta | con barra\n\n| a |\n|---|\n## Fin | ya"
        val table = MdBlock.Table(listOf("a"), listOf(listOf("1")))
        assertEquals(
            listOf(
                MdBlock.Paragraph("⭐ Antes"),
                table,
                MdBlock.Bullet("viñeta | con barra", 0),
                MdBlock.Table(listOf("a"), emptyList()),
                MdBlock.Heading(2, "Fin | ya"),
            ),
            parseMarkdown(md).blocks,
        )
    }

    @Test
    fun pipeWithoutSeparatorIsAParagraph() {
        assertEquals(
            listOf(MdBlock.Paragraph("a | b c | d")),
            parseMarkdown("a | b\nc | d").blocks,
        )
        assertEquals(
            listOf(MdBlock.Paragraph("a | b"), MdBlock.Rule),
            parseMarkdown("a | b\n---").blocks,
        )
    }

    @Test
    fun inlineBoldRemovesMarkers() {
        assertEquals("Hola mundo y más", inlineMarkdown("Hola **mundo** y **más**").text)
    }
}
