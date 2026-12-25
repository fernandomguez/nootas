package com.fernandomguez.nootas.ui.viewmodel

import com.fernandomguez.nootas.data.local.NoteEntity
import java.text.Normalizer
import java.util.Locale

/** Lo que se ha escrito y el modo elegido en Notas. [templateType] null es «Todas». */
data class NoteFilter(val query: String = "", val templateType: String? = null) {
    val isActive: Boolean get() = query.isNotBlank() || templateType != null
}

/** Resultado de aplicar [filter]; [ids] null si no filtra nada. */
data class SearchResult(val filter: NoteFilter = NoteFilter(), val ids: Set<Long>? = null)

private val MARKS = Regex("\\p{Mn}+")

/** Sin mayúsculas ni tildes. La «ñ» queda como «n», igual que el resto de marcas. */
internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

/**
 * El texto en el que se busca: de la cabecera solo los valores (sin `tipo:`, que repite el modo y haría
 * que «clase» o «titulo» aparecieran en todas), y sin los `**` de la negrita.
 */
internal fun searchableText(markdown: String): String {
    var lines = markdown.lines()
    val start = lines.indexOfFirst { it.isNotBlank() }
    if (start >= 0 && lines[start].trim() == "---") {
        val end = (start + 1 until lines.size).firstOrNull { lines[it].trim() == "---" }
        if (end != null) {
            val values = lines.subList(start + 1, end)
                .filterNot { it.trim().startsWith("tipo:") }
                .map { it.substringAfter(':').trim() }
            lines = values + lines.subList(end + 1, lines.size)
        }
    }
    return lines.joinToString("\n").replace("**", "")
}

/**
 * Busca en memoria y guarda normalizado cada título y texto mientras no cambien, para no repetirlo
 * con cada letra. No admite llamadas simultáneas.
 */
internal class NoteSearch {
    private class Entry(val title: String, val markdown: String?) {
        val normalizedTitle = normalizeForSearch(title)
        val normalizedText = normalizeForSearch(searchableText(markdown.orEmpty()))
    }

    private val cache = HashMap<Long, Entry>()

    /** [checkCancelled] se llama antes de cada nota, para abandonar una búsqueda ya superada. */
    fun matchingIds(notes: List<NoteEntity>, filter: NoteFilter, checkCancelled: () -> Unit = {}): Set<Long> {
        cache.keys.retainAll(notes.mapTo(HashSet()) { it.id })
        val query = normalizeForSearch(filter.query.trim())
        val ids = HashSet<Long>()
        for (note in notes) {
            checkCancelled()
            if (filter.templateType != null && note.templateType != filter.templateType) continue
            if (query.isEmpty() || matches(note, query)) ids += note.id
        }
        return ids
    }

    private fun matches(note: NoteEntity, query: String): Boolean {
        val cached = cache[note.id]?.takeIf { it.title == note.title && it.markdown == note.markdownContent }
        val entry = cached ?: Entry(note.title, note.markdownContent).also { cache[note.id] = it }
        return query in entry.normalizedTitle || query in entry.normalizedText
    }
}

/**
 * Notas que se pueden borrar de una selección: solo las que están a la vista. Con [pending] (la lista
 * aún no corresponde a la búsqueda o al filtro actuales), ninguna.
 */
internal fun idsToDelete(selected: Collection<Long>, visibleSelectable: Collection<Long>, pending: Boolean): List<Long> {
    if (pending) return emptyList()
    val visible = visibleSelectable.toHashSet()
    return selected.filter { it in visible }
}
