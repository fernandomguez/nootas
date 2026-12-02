package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Bloques del Markdown soportado por el renderizador ligero (sin librerías). */
internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Bullet(val text: String, val indent: Int) : MdBlock
    data class Task(val text: String, val checked: Boolean, val indent: Int) : MdBlock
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

    for (raw in lines) {
        val indent = (raw.length - raw.trimStart().length) / 2
        val line = raw.trim()
        if (line.isEmpty()) {
            flushParagraph()
            continue
        }
        val heading = HEADING_REGEX.matchEntire(line)
        val task = TASK_REGEX.matchEntire(line)
        val bullet = BULLET_REGEX.matchEntire(line)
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
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(line)
            }
        }
    }
    flushParagraph()
    return ParsedMarkdown(frontmatter, blocks)
}

/** `**negrita**` → SpanStyle en negrita. */
internal fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (match in BOLD_REGEX.findAll(text)) {
        append(text.substring(last, match.range.first))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(match.groupValues[1]) }
        last = match.range.last + 1
    }
    append(text.substring(last))
}

@Composable
internal fun MarkdownContent(markdown: String, modifier: Modifier = Modifier) {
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
                        text = inlineMarkdown(block.text),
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
                        Text(inlineMarkdown(block.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    is MdBlock.Task -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                        Icon(
                            if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = if (block.checked) "Hecho" else "Pendiente",
                            tint = if (block.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp).size(20.dp),
                        )
                        Text(" ", modifier = Modifier.width(6.dp))
                        Text(inlineMarkdown(block.text), style = MaterialTheme.typography.bodyLarge)
                    }
                    is MdBlock.Paragraph -> Text(inlineMarkdown(block.text), style = MaterialTheme.typography.bodyLarge)
                    MdBlock.Rule -> HorizontalDivider()
                }
            }
        }
    }
}
