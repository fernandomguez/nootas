package com.fernandomguez.nootas.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fernandomguez.nootas.data.local.NoteStatus
import com.fernandomguez.nootas.ui.theme.LocalGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** `mm:ss` o `h:mm:ss`. */
internal fun formatElapsed(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

internal fun formatDate(epochMs: Long): String =
    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(epochMs))

internal fun statusLabel(status: NoteStatus): String = when (status) {
    NoteStatus.RECORDING -> "Grabando"
    NoteStatus.PENDING -> "Pendiente"
    NoteStatus.PROCESSING -> "Procesando"
    NoteStatus.COMPLETED -> "Completada"
    NoteStatus.ERROR -> "Error"
}

/** Color de cada estado: rojo para grabando/error, naranja pendiente y verde completada. */
@Composable
internal fun statusColor(status: NoteStatus): Color = when (status) {
    NoteStatus.RECORDING, NoteStatus.ERROR -> MaterialTheme.colorScheme.error
    NoteStatus.PENDING -> MaterialTheme.colorScheme.tertiary
    NoteStatus.PROCESSING -> MaterialTheme.colorScheme.secondary
    NoteStatus.COMPLETED -> if (LocalGlass.current.isDark) Color(0xFF5FD3AE) else Color(0xFF00684F)
}

/** Píldora de estado: punto de color + texto, sobre un tinte translúcido del mismo color. */
@Composable
internal fun StatusPill(status: NoteStatus, modifier: Modifier = Modifier) {
    val color = statusColor(status)
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.14f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(7.dp).background(color, CircleShape))
        Text(statusLabel(status), style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/** Tamaño de un archivo en formato legible (KB / MB). */
internal fun formatSize(bytes: Long): String = when {
    bytes <= 0 -> "—"
    bytes < 1024 * 1024 -> "${maxOf(1, bytes / 1024)} KB"
    else -> String.format(java.util.Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
}
