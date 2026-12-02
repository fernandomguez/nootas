package com.fernandomguez.nootas.ui.viewmodel

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Traduce los fallos de procesamiento a un mensaje corto para el usuario.
 * El detalle técnico (que puede incluir el cuerpo crudo del servidor) se guarda en
 * `NoteEntity.errorMessage`; nunca se muestran `cause` ni stack traces.
 */
object ErrorSummary {

    private const val MAX_DETAIL_LENGTH = 2_000

    /** Detalle técnico para persistir: solo `message` (sin `cause`), sin API key y acotado. */
    fun detail(e: Throwable, apiKey: String?): String {
        val base = when (e) {
            is UnknownHostException, is ConnectException -> "Sin conexión: no se pudo contactar con el servidor."
            is SocketTimeoutException -> "Tiempo de espera agotado en la conexión."
            else -> e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
        }
        val redacted = if (!apiKey.isNullOrBlank()) base.replace(apiKey, "***") else base
        return redacted.take(MAX_DETAIL_LENGTH)
    }

    /** Mensaje resumido para snackbar y cabecera de la nota. */
    fun summarize(detail: String?): String {
        val d = detail.orEmpty()
        return when {
            d.isBlank() -> "No se pudo procesar la nota. Puedes reintentarlo."
            d.startsWith("Sin conexión") || d.startsWith("Tiempo de espera agotado en la conexión") ->
                "Sin conexión con el servicio de IA. El audio sigue guardado; reinténtalo más tarde."
            d.contains("(400)") && d.contains("API key", ignoreCase = true) || d.contains("(401)") || d.contains("(403)") ->
                "La API key no es válida o no tiene permisos. Revísala en Ajustes."
            d.contains("(429)") -> "Se ha superado la cuota del servicio de IA. Reinténtalo más tarde."
            d.contains("(500)") || d.contains("(502)") || d.contains("(503)") || d.contains("(504)") ->
                "El servicio de IA no está disponible ahora. Reinténtalo más tarde."
            d.contains("vacío o inexistente") || d.contains("no existe o está vacío") ->
                "El audio de la nota no existe o está vacío."
            d.contains("API Key vacía") -> "Configura tu API key en Ajustes."
            d.contains("candidatos") || d.contains("sin texto") ->
                "El servicio de IA no devolvió una nota válida (posible bloqueo de contenido)."
            d.contains("state=FAILED") || d.contains("ACTIVE") -> "El servicio de IA no pudo preparar el audio. Reinténtalo."
            else -> "No se pudo procesar la nota. Puedes reintentarlo."
        }
    }
}
