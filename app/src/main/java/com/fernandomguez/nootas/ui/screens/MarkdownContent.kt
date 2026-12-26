package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

/** Bloques del Markdown soportado por el renderizador ligero (sin librerías). */
internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String, val indent: Int) : MdBlock
    data class Task(val text: String, val checked: Boolean, val indent: Int) : MdBlock
    /** [marker] es el número tal cual está escrito, con su punto o paréntesis: «3.», «3)». */
    data class Numbered(val marker: String, val text: String, val indent: Int) : MdBlock
    /** La cabecera y todas las filas tienen el mismo número de celdas. */
    data class Table(val header: List<String>, val rows: List<List<String>>) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data object Rule : MdBlock
}

internal data class ParsedMarkdown(
    val frontmatter: List<Pair<String, String>>,
    val blocks: List<MdBlock>,
)

private val TASK_REGEX = Regex("^[-*+] \\[([ xX])] (.*)$")
private val BULLET_REGEX = Regex("^[-*+] (.*)$")
private val HEADING_REGEX = Regex("^(#{1,6}) +(.*)$")
// Como mucho tres cifras: «2024. Fue un año…» es el principio de un párrafo, no una lista.
private val NUMBERED_REGEX = Regex("^(\\d{1,3}[.)]) +(.*)$")
private val SEPARATOR_CELL_REGEX = Regex("^:?-+:?$")
private val BOLD_REGEX = Regex("\\*\\*(.+?)\\*\\*")

/** Separa el frontmatter YAML inicial (`---` … `---`) del cuerpo y trocea el cuerpo en bloques. */
internal fun parseMarkdown(source: String): ParsedMarkdown {
    var lines = source.replace("\r\n", "\n").lines()
    val frontmatter = mutableListOf<Pair<String, String>>()

    val firstContent = lines.indexOfFirst { it.isNotBlank() }
    if (firstContent >= 0 && lines[firstContent].trim() == "---") {
        val end = (firstContent + 1 until lines.size).firstOrNull { lines[it].trim() == "---" }
        if (end != null) {
            for (raw in lines.subList(firstContent + 1, end)) {
                if (raw.isBlank()) continue
                val trimmed = raw.trim()
                val isListItem = trimmed.startsWith("- ")
                val colon = trimmed.indexOf(':')
                if (isListItem && frontmatter.isNotEmpty()) {
                    // Valor de lista YAML: se añade a la clave anterior.
                    val (k, v) = frontmatter.removeAt(frontmatter.lastIndex)
                    val item = trimmed.removePrefix("- ").trim().trim('"', '\'')
                    frontmatter.add(k to listOf(v, item).filter { it.isNotBlank() }.joinToString(", "))
                } else if (colon > 0) {
                    val key = trimmed.substring(0, colon).trim()
                    val value = trimmed.substring(colon + 1).trim().trim('"', '\'')
                        .removePrefix("[").removeSuffix("]")
                    frontmatter.add(key to value)
                } else {
                    frontmatter.add("" to trimmed)
                }
            }
            lines = lines.subList(end + 1, lines.size)
        }
    }

    val blocks = mutableListOf<MdBlock>()
    val paragraph = StringBuilder()
    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paragraph.toString()))
            paragraph.clear()
        }
    }

    var index = 0
    while (index < lines.size) {
        val raw = lines[index]
        val indent = (raw.length - raw.trimStart().length) / 2
        val line = raw.trim()
        index++
        if (line.isEmpty()) {
            flushParagraph()
            continue
        }
        // Tabla: una fila con `|` y, justo debajo, la línea separadora.
        val header = tableRow(line)
        if (header != null && index < lines.size && isTableSeparator(lines[index].trim())) {
            flushParagraph()
            index++
            val rows = mutableListOf<List<String>>()
            while (index < lines.size) {
                rows.add(tableRow(lines[index].trim()) ?: break)
                index++
            }
            blocks.add(table(header, rows))
            continue
        }
        val heading = HEADING_REGEX.matchEntire(line)
        val task = TASK_REGEX.matchEntire(line)
        val bullet = BULLET_REGEX.matchEntire(line)
        val numbered = NUMBERED_REGEX.matchEntire(line)
        when {
            heading != null -> {
                flushParagraph()
                blocks.add(MdBlock.Heading(heading.groupValues[1].length, heading.groupValues[2].trim()))
            }
            line == "---" || line == "***" || line == "___" -> {
                flushParagraph()
                blocks.add(MdBlock.Rule)
            }
            task != null -> {
                flushParagraph()
                blocks.add(MdBlock.Task(task.groupValues[2], task.groupValues[1].isNotBlank(), indent))
            }
            bullet != null -> {
                flushParagraph()
                blocks.add(MdBlock.Bullet(bullet.groupValues[1], indent))
            }
            numbered != null -> {
                flushParagraph()
                blocks.add(MdBlock.Numbered(numbered.groupValues[1], numbered.groupValues[2], indent))
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line)
            }
        }
    }
    flushParagraph()
    return ParsedMarkdown(frontmatter, blocks)
}

/**
 * Celdas de una línea de tabla, o `null` si no lo es: no tiene ningún `|` sin escapar, o es un
 * encabezado o un elemento de lista (que solo cuentan como fila si empiezan por `|`).
 */
private fun tableRow(line: String): List<String>? {
    if (HEADING_REGEX.matches(line) || BULLET_REGEX.matches(line) || NUMBERED_REGEX.matches(line)) return null
    val cells = mutableListOf<String>()
    val cell = StringBuilder()
    var i = 0
    while (i < line.length) {
        when {
            line.startsWith("\\|", i) -> {
                cell.append('|')
                i++
            }
            line[i] == '|' -> {
                cells.add(cell.toString().trim())
                cell.clear()
            }
            else -> cell.append(line[i])
        }
        i++
    }
    if (cells.isEmpty()) return null
    cells.add(cell.toString().trim())
    // Los `|` de los extremos son opcionales y no abren ninguna celda.
    if (line.startsWith("|")) cells.removeAt(0)
    if (cells.size > 1 && cells.last().isEmpty() && line.endsWith("|")) cells.removeAt(cells.lastIndex)
    return cells
}

/** `|---|:---:|` y variantes. */
private fun isTableSeparator(line: String): Boolean =
    tableRow(line)?.all { SEPARATOR_CELL_REGEX.matches(it) } == true

/**
 * Iguala el número de celdas. Si a una fila le sobran, se añaden columnas sin título en vez de
 * recortarla, para no perder texto; si le faltan, quedan vacías.
 */
private fun table(header: List<String>, rows: List<List<String>>): MdBlock.Table {
    val columns = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    fun List<String>.padded() = this + List(columns - size) { "" }
    return MdBlock.Table(header.padded(), rows.map { it.padded() })
}

/** Qué horas de la nota se pueden tocar y qué pasa al tocarlas. */
internal class NoteTimeActions(val markers: List<Long>, val durationMs: Long, val onPlay: (Long) -> Unit)

private val LocalNoteTimes = staticCompositionLocalOf<NoteTimeActions?> { null }

/** `**negrita**` → SpanStyle en negrita. Con [times], las horas tras una ⭐ se pueden tocar. */
internal fun inlineMarkdown(text: String, times: NoteTimeActions? = null): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in BOLD_REGEX.findAll(text)) {
        append(text.substring(last, match.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(match.groupValues[1]) }
        last = match.range.last + 1
    }
    append(text.substring(last))
    if (times != null) {
        val style = TextLinkStyles(SpanStyle(fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline))
        timeLinks(toAnnotatedString().text, times.markers, times.durationMs).forEach { link ->
            addLink(
                LinkAnnotation.Clickable("time", style) { times.onPlay(link.ms) },
                link.range.first,
                link.range.last + 1,
            )
        }
    }
}

@Composable
private fun noteText(text: String): AnnotatedString {
    val times = LocalNoteTimes.current
    return remember(text, times) { inlineMarkdown(text, times) }
}

@Composable
internal fun MarkdownContent(markdown: String, modifier: Modifier = Modifier, times: NoteTimeActions? = null) {
    CompositionLocalProvider(LocalNoteTimes provides times) { MarkdownBlocks(markdown, modifier) }
}

@Composable
private fun MarkdownBlocks(markdown: String, modifier: Modifier) {
    val parsed = remember(markdown) { parseMarkdown(markdown) }
    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (parsed.frontmatter.isNotEmpty()) {
                // Metadatos del frontmatter: bloque tintado con el acento, dentro del panel de vidrio.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), MaterialTheme.shapes.medium)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    run {
                        parsed.frontmatter.forEach { (key, value) ->
                            Row {
                                if (key.isNotEmpty()) {
                                    Text(
                                        text = "$key: ",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(text = value, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
            parsed.blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> Text(
                        text = noteText(block.text),
                        style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.titleMedium
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    is MdBlock.Bullet -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Text("•", style = MaterialTheme.typography.bodyLarge)
                        Text(" ", modifier = Modifier.width(4.dp))
                        Text(noteText(block.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    is MdBlock.Task -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Icon(
                            if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = if (block.checked) "Hecho" else "Pendiente",
                            tint = if (block.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp).size(20.dp),
                        )
                        Text(" ", modifier = Modifier.width(6.dp))
                        Text(noteText(block.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    is MdBlock.Numbered -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Text(block.marker, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.width(6.dp))
                        Text(noteText(block.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    is MdBlock.Table -> MarkdownTable(block)
                    is MdBlock.Paragraph -> Text(noteText(block.text), style = MaterialTheme.typography.bodyLarge)
                    MdBlock.Rule -> HorizontalDivider()
                }
            }
        }
    }
}

/** Ancho máximo de una columna, con sus márgenes; el texto más largo parte en varias líneas. */
private val MAX_COLUMN_WIDTH = 200.dp

/**
 * Tabla con desplazamiento horizontal si no cabe. Cada celda se mide una sola vez (sin medidas
 * intrínsecas): la columna toma el ancho de su celda más ancha y la fila, el alto de la más alta.
 */
@Composable
private fun MarkdownTable(table: MdBlock.Table) {
    val rows = listOf(table.header) + table.rows
    val columns = table.header.size
    val headerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Layout(
            modifier = Modifier.semantics {
                isTraversalGroup = true
                collectionInfo = CollectionInfo(rowCount = rows.size, columnCount = columns)
            },
            // En este orden: fondo de la cabecera, una línea bajo cada fila y las celdas por filas.
            content = {
                Box(Modifier.background(headerColor, MaterialTheme.shapes.extraSmall))
                repeat(rows.size) { HorizontalDivider() }
                rows.forEachIndexed { rowIndex, row ->
                    row.forEachIndexed { columnIndex, cell ->
                        Text(
                            text = noteText(cell),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (rowIndex == 0) FontWeight.Bold else null,
                            modifier = Modifier
                                .semantics {
                                    collectionItemInfo = CollectionItemInfo(rowIndex, 1, columnIndex, 1)
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
            },
        ) { measurables, _ ->
            val cellConstraints = Constraints(maxWidth = MAX_COLUMN_WIDTH.roundToPx())
            val cells = measurables.drop(1 + rows.size).map { it.measure(cellConstraints) }.chunked(columns)
            val widths = IntArray(columns) { column -> cells.maxOf { it[column].width } }
            val heights = cells.map { row -> row.maxOf { it.height } }
            val width = widths.sum()
            val background = measurables[0].measure(Constraints.fixed(width, heights.first()))
            val dividers = measurables.subList(1, 1 + rows.size)
                .map { it.measure(Constraints(minWidth = width, maxWidth = width)) }

            layout(width, heights.sum()) {
                background.place(0, 0)
                var y = 0
                cells.forEachIndexed { rowIndex, row ->
                    var x = 0
                    row.forEachIndexed { columnIndex, cell ->
                        cell.place(x, y)
                        x += widths[columnIndex]
                    }
                    y += heights[rowIndex]
                    dividers[rowIndex].place(0, y - dividers[rowIndex].height)
                }
            }
        }
    }
}
