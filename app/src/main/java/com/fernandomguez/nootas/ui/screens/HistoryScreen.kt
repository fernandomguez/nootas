package com.fernandomguez.nootas.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.fernandomguez.nootas.ui.theme.LocalGlass
import kotlin.math.roundToInt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import java.io.File
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.automirrored.rounded.Subject
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.data.local.NoteEntity
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.data.remote.NoteTemplate
import com.fernandomguez.nootas.ui.theme.GlassPanel
import com.fernandomguez.nootas.ui.theme.LargeTitle
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.glass
import com.fernandomguez.nootas.ui.viewmodel.NoteFilter
import com.fernandomguez.nootas.ui.viewmodel.SearchResult
import com.fernandomguez.nootas.ui.viewmodel.idsToDelete
import com.fernandomguez.nootas.ui.viewmodel.needsReprocessConfirmation

/** Por debajo de esta altura (clase compacta de Material) la cabecera no se queda fija. */
private const val COMPACT_HEIGHT_DP = 480

@Composable
fun HistoryScreen(
    notes: List<NoteEntity>,
    processingIds: Set<Long>,
    searchQuery: TextFieldState,
    modeFilter: String?,
    searchResult: SearchResult,
    onSelectMode: (String?) -> Unit,
    onClearSearch: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onStartRecording: () -> Unit,
    onRetry: (Long) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<NoteEntity?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var confirmBulk by remember { mutableStateOf(false) }
    // Solo el id, para que el aviso sobreviva a un giro.
    var pendingReprocessId by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected = remember { mutableStateListOf<Long>() }
    fun isSelectable(n: NoteEntity) = n.status != NoteStatus.RECORDING && n.id !in processingIds
    val filter = NoteFilter(searchQuery.text.toString(), modeFilter)
    // Mientras no llega el resultado de lo último escrito, se sigue viendo el anterior.
    val pending = filter.isActive && searchResult.filter != filter
    val visibleIds = searchResult.ids.takeIf { filter.isActive }
    val visible = remember(notes, visibleIds) {
        if (visibleIds == null) notes else notes.filter { it.id in visibleIds }
    }
    val selectableIds = visible.filter { isSelectable(it) }.map { it.id }
    // Lo que se puede borrar ahora mismo: nunca una nota que no esté a la vista.
    val deletable = idsToDelete(selected, selectableIds, pending)
    // Si una nota desaparece, deja de verse o empieza a procesarse, sale de la selección.
    LaunchedEffect(selectableIds) {
        selected.retainAll(selectableIds.toSet())
    }
    LaunchedEffect(notes.isEmpty()) {
        if (notes.isEmpty()) selecting = false
    }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun hideKeyboard() {
        focusManager.clearFocus()
        keyboard?.hide()
    }
    // La cápsula queda debajo del teclado: con él abierto, el hueco es el del teclado.
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val bottomInset = maxOf(LocalFloatingBarInset.current, imeBottom + 16.dp)

    // Con poca altura (horizontal), título, buscador y chips se desplazan con la lista.
    val compact = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

    // Al girar, el buscador recupera el foco (y el teclado) si lo tenía. Se guarda la orientación
    // para no reabrirlo al volver de otra pestaña.
    val orientation = LocalConfiguration.current.orientation
    var focusedInOrientation by rememberSaveable { mutableStateOf<Int?>(null) }
    var refocusSearch by remember {
        mutableStateOf(focusedInOrientation != null && focusedInOrientation != orientation)
    }
    val searchFocus = remember { FocusRequester() }
    val activity = LocalActivity.current

    val title: @Composable () -> Unit = {
        LargeTitle(
            title = "Notas",
            subtitle = when {
                notes.isEmpty() -> null
                else -> {
                    val total = if (notes.size == 1) "1 grabación" else "${notes.size} grabaciones"
                    if (visibleIds == null) total else "${visible.size} de $total"
                }
            },
        )
    }
    val searchAndFilter: @Composable () -> Unit = {
        SearchBar(
            searchQuery,
            onSearch = ::hideKeyboard,
            modifier = Modifier
                .focusRequester(searchFocus)
                .onFocusChanged {
                    // Al destruirse por el giro también «pierde» el foco: eso no cuenta.
                    if (it.isFocused) focusedInOrientation = orientation
                    else if (activity?.isChangingConfigurations != true) focusedInOrientation = null
                },
        )
        LaunchedEffect(Unit) {
            if (refocusSearch) {
                refocusSearch = false
                searchFocus.requestFocus()
            }
        }
        ModeFilter(modeFilter, onSelectMode)
        // Buscando o con el teclado abierto, el alto es para los resultados.
        if (!filter.isActive && imeBottom == 0.dp) NoteStats(notes)
    }
    val showSelectionRow = visible.isNotEmpty() || (selecting && notes.isNotEmpty())
    val selectionRow: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (selecting) {
                TextButton(onClick = { selecting = false; selected.clear() }) { Text("Cancelar") }
                Text("${deletable.size} seleccionadas", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val allSelected = selectableIds.isNotEmpty() && deletable.size == selectableIds.size
                    TextButton(
                        onClick = {
                            selected.clear()
                            if (!allSelected) selected.addAll(selectableIds)
                        },
                        enabled = !pending && selectableIds.isNotEmpty(),
                    ) { Text(if (allSelected) "Ninguna" else "Todas") }
                    IconButton(onClick = { confirmBulk = true }, enabled = deletable.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Borrar seleccionadas",
                            tint = if (deletable.isNotEmpty()) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        )
                    }
                }
            } else {
                Spacer(Modifier.size(1.dp))
                TextButton(onClick = { selecting = true }) { Text("Seleccionar") }
            }
        }
    }
    val clearSearch = {
        hideKeyboard()
        onClearSearch()
    }
    val noteRow: @Composable (NoteEntity) -> Unit = { note ->
        NoteRow(
            note = note,
            isProcessing = note.id in processingIds,
            selecting = selecting,
            selectable = isSelectable(note),
            checked = note.id in selected,
            onToggle = {
                if (note.id in selected) selected.remove(note.id) else selected.add(note.id)
            },
            onLongPress = {
                if (isSelectable(note)) {
                    selecting = true
                    if (note.id !in selected) selected.add(note.id)
                }
            },
            onClick = {
                hideKeyboard()
                onOpenNote(note.id)
            },
            onRetry = {
                if (needsReprocessConfirmation(note)) pendingReprocessId = note.id else onRetry(note.id)
            },
            onDelete = { pendingDelete = note },
        )
    }

    Column(Modifier.fillMaxSize().then(if (compact) Modifier.statusBarsPadding() else Modifier)) {
        if (!compact) {
            title()
            if (notes.isNotEmpty()) searchAndFilter()
        }
        // Seleccionando queda siempre fija, para no perder «Cancelar» ni el borrado.
        if (showSelectionRow && (!compact || selecting)) selectionRow()

        if (compact) {
            // La cabecera va en la misma lista en todos los estados: así el buscador conserva el foco.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomInset),
            ) {
                item(key = "title") { title() }
                if (notes.isNotEmpty()) {
                    item(key = "search") { Column { searchAndFilter() } }
                }
                if (showSelectionRow && !selecting) {
                    item(key = "select") { selectionRow() }
                }
                if (notes.isEmpty()) {
                    item(key = "empty") {
                        EmptyPanel(onStartRecording, Modifier.padding(horizontal = 20.dp))
                    }
                } else if (visible.isEmpty()) {
                    item(key = "noResults") {
                        NoResultsPanel(clearSearch, Modifier.padding(horizontal = 20.dp))
                    }
                } else {
                    items(visible, key = { it.id }) { note ->
                        Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { noteRow(note) }
                    }
                }
            }
        } else if (notes.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = bottomInset),
                contentAlignment = Alignment.Center,
            ) {
                EmptyPanel(onStartRecording)
            }
        } else if (visible.isEmpty()) {
            // Con scroll: con el teclado abierto puede no caber.
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = bottomInset)
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter,
            ) {
                NoResultsPanel(clearSearch)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomInset),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(visible, key = { it.id }) { note -> noteRow(note) }
            }
        }
    }

    if (confirmBulk) {
        AlertDialog(
            onDismissRequest = { confirmBulk = false },
            title = { Text("Borrar ${deletable.size} notas") },
            text = { Text("Se borrarán las notas seleccionadas y sus audios. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Se vuelve a comprobar al confirmar qué está a la vista.
                        val stillPending = NoteFilter(searchQuery.text.toString(), modeFilter)
                            .let { it.isActive && it != searchResult.filter }
                        idsToDelete(selected, selectableIds, stillPending).forEach(onDelete)
                        selected.clear()
                        selecting = false
                        confirmBulk = false
                    },
                    enabled = deletable.isNotEmpty(),
                ) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmBulk = false }) { Text("Cancelar") } },
        )
    }

    notes.find { it.id == pendingReprocessId && it.id !in processingIds }?.let { note ->
        ReprocessConfirmDialog(
            noteTitle = note.title,
            onConfirm = {
                pendingReprocessId = null
                onRetry(note.id)
            },
            onDismiss = { pendingReprocessId = null },
        )
    }

    pendingDelete?.let { note ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Borrar nota") },
            text = { Text("Se borrarán la nota «${note.title}» y su audio. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(note.id)
                    pendingDelete = null
                }) { Text("Borrar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun SearchBar(query: TextFieldState, onSearch: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        state = query,
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        placeholder = { Text("Buscar en las notas") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = if (query.text.isEmpty()) null else {
            {
                IconButton(onClick = { query.edit { replace(0, length, "") } }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda")
                }
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = LocalGlass.current.control,
            focusedContainerColor = LocalGlass.current.control,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { onSearch() },
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
private fun ModeFilter(selected: String?, onSelect: (String?) -> Unit) {
    val scroll = rememberScrollState()
    val sidePadding = with(LocalDensity.current) { 20.dp.roundToPx() }
    // Posición horizontal de cada chip dentro de la fila.
    val bounds = remember { mutableMapOf<String?, IntRange>() }
    fun chip(key: String?) = Modifier.onPlaced {
        val x = it.positionInParent().x.toInt()
        bounds[key] = x..(x + it.size.width)
    }
    // El elegido queda a la vista (p. ej. «Todas» al quitar el filtro). Solo mueve la fila, no la lista.
    LaunchedEffect(selected, scroll.viewportSize) {
        val range = bounds[selected] ?: return@LaunchedEffect
        if (range.first + sidePadding < scroll.value) {
            scroll.animateScrollTo(range.first)
        } else if (range.last + sidePadding > scroll.value + scroll.viewportSize) {
            scroll.animateScrollTo(range.last + 2 * sidePadding - scroll.viewportSize)
        }
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("Todas") },
            modifier = chip(null),
            shape = CircleShape,
        )
        NoteTemplate.entries.forEach { template ->
            FilterChip(
                selected = selected == template.name,
                onClick = { onSelect(template.name) },
                label = { Text(template.displayName) },
                modifier = chip(template.name),
                shape = CircleShape,
            )
        }
    }
}

/** Completadas, pendientes y minutos grabados, cada uno con un gráfico mínimo de sus datos. */
@Composable
private fun NoteStats(notes: List<NoteEntity>) {
    val completed = notes.count { it.status == NoteStatus.COMPLETED }
    val pending = notes.count { it.status == NoteStatus.PENDING }
    // Las tres últimas grabaciones (la lista viene de la más nueva a la más antigua).
    val latest = notes.take(3).map { it.durationMs }
    val longest = latest.maxOfOrNull { it } ?: 0L
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatCard("Completadas", "$completed", Modifier.weight(1f)) { Dots(completed, notes.size) }
        StatCard("Pendientes", "$pending", Modifier.weight(1f)) { Dots(pending, notes.size) }
        StatCard("Minutos", "${notes.sumOf { it.durationMs } / 60_000}", Modifier.weight(1f)) {
            Bars(latest.map { if (longest > 0) it.toFloat() / longest else 0f })
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, graph: @Composable () -> Unit) {
    GlassPanel(modifier, contentPadding = 12.dp) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1, modifier = Modifier.weight(1f))
            graph()
        }
    }
}

/** Cuatro puntos: la parte del total que representa [count] (al menos uno si hay alguno). */
@Composable
private fun Dots(count: Int, total: Int) {
    val filled = if (count == 0 || total == 0) 0 else ((count * 4f / total).roundToInt()).coerceIn(1, 4)
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.padding(bottom = 6.dp).size(width = 33.dp, height = 6.dp)) {
        val radius = size.height / 2
        repeat(4) { i ->
            drawCircle(
                if (i < filled) color else color.copy(alpha = 0.22f),
                radius,
                Offset(radius + i * 9.dp.toPx(), radius),
            )
        }
    }
}

@Composable
private fun Bars(values: List<Float>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.padding(bottom = 4.dp).size(width = 21.dp, height = 20.dp)) {
        val width = 5.dp.toPx()
        val corner = CornerRadius(width / 2)
        values.forEachIndexed { i, value ->
            val x = i * 8.dp.toPx()
            drawRoundRect(color.copy(alpha = 0.14f), Offset(x, 0f), Size(width, size.height), corner)
            val height = (size.height * value).coerceAtLeast(width)
            drawRoundRect(color, Offset(x, size.height - height), Size(width, height), corner)
        }
    }
}

@Composable
private fun EmptyPanel(onStartRecording: () -> Unit, modifier: Modifier = Modifier) {
    GlassPanel(modifier.fillMaxWidth(), contentPadding = 28.dp) {
        Box(
            Modifier
                .size(64.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), CircleShape)
                .align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Aún no hay grabaciones",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Graba una clase y aquí aparecerá su nota.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onStartRecording, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Grabar")
        }
    }
}

@Composable
private fun NoResultsPanel(onClear: () -> Unit, modifier: Modifier = Modifier) {
    GlassPanel(modifier.fillMaxWidth().padding(top = 16.dp), contentPadding = 28.dp) {
        Text(
            "Ninguna nota coincide",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onClear, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Quitar búsqueda y filtro")
        }
    }
}

internal fun templateIcon(templateType: String): ImageVector = when (templateType) {
    "MEETING" -> Icons.Rounded.Groups
    "CONVERSATION" -> Icons.Rounded.Forum
    "TRANSCRIPT" -> Icons.AutoMirrored.Rounded.Subject
    else -> Icons.Rounded.School
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(
    note: NoteEntity,
    isProcessing: Boolean,
    selecting: Boolean,
    selectable: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
) {
    val status = if (isProcessing) NoteStatus.PROCESSING else note.status
    val sizeText = remember(note.filePath, note.status) { formatSize(File(note.filePath).length()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glass(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = { if (selecting) { if (selectable) onToggle() } else onClick() },
                onLongClick = onLongPress,
            )
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (selecting) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() }, enabled = selectable)
        }
        Box(
            Modifier
                .size(44.dp)
                .background(LocalGlass.current.control, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(templateIcon(note.templateType), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // El título ya no lleva la fecha (lo pone la IA), así que va aquí junto a la duración.
            Text(
                "${formatDate(note.createdAt)} · ${formatElapsed(note.durationMs)} · $sizeText",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusPill(status)
        }
        if (!selecting) {
        val canRetry = (note.status == NoteStatus.PENDING || note.status == NoteStatus.ERROR) && !isProcessing
        when {
            isProcessing -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
            }
            canRetry -> IconButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reintentar", tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (note.status != NoteStatus.RECORDING && !isProcessing) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        }
    }
}
