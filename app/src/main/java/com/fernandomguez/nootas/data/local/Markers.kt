package com.fernandomguez.nootas.data.local

/*
 * Formato de `NoteEntity.markersMs`: milisegundos desde el inicio de la grabación,
 * separados por comas (`1055000,1700000`).
 */

/** Lee las marcas ordenadas; lo que no sea un número de milisegundos válido se ignora. */
internal fun parseMarkers(markersMs: String): List<Long> =
    markersMs.split(',')
        .mapNotNull { it.trim().toLongOrNull() }
        .filter { it >= 0 }
        .sorted()

/** Escribe las marcas ordenadas, sin las negativas. */
internal fun formatMarkers(markers: List<Long>): String =
    markers.filter { it >= 0 }.sorted().joinToString(",")

/** Añade una marca al final; [elapsedMs] es el tiempo desde el inicio de la grabación. */
internal fun addMarker(markers: List<Long>, elapsedMs: Long): List<Long> = markers + elapsedMs.coerceAtLeast(0)

/** Quita la última marca; sin marcas no hace nada. */
internal fun undoMarker(markers: List<Long>): List<Long> = markers.dropLast(1)
