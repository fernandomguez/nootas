package com.fernandomguez.nootas.ui.screens

/** Una hora de la nota que se puede tocar: el texto en [range] y el momento [ms] al que salta. */
internal data class TimeLink(val range: IntRange, val ms: Long)

// Solo las horas que van detrás de una estrella: `⭐ (23:50)` o, en la transcripción, `⭐ [17:30]`.
private val TIME_AFTER_STAR = Regex("⭐\uFE0F?\\s*([\\[(](?:(\\d{1,2}):)?(\\d{1,3}):([0-5]\\d)[\\])])")

/** La IA puede equivocarse al copiar el minuto: hasta esta distancia se toma la marca real. */
private const val SNAP_MS = 60_000L

/**
 * Horas tocables de [text] (ya sin los `**`). Entre paréntesis son momentos marcados: solo valen si
 * hay una marca real en [markers] a menos de un minuto, y se salta a ella. Entre corchetes son
 * marcas de tiempo de la transcripción: valen si caben en [durationMs] (0 = desconocida).
 */
internal fun timeLinks(text: String, markers: List<Long>, durationMs: Long): List<TimeLink> =
    TIME_AFTER_STAR.findAll(text).mapNotNull { match ->
        val (token, hours, minutes, seconds) = match.destructured
        val written = ((hours.toLongOrNull() ?: 0) * 3600 + minutes.toLong() * 60 + seconds.toLong()) * 1000
        val ms = if (token.startsWith("(")) {
            markers.minByOrNull { kotlin.math.abs(it / 1000 * 1000 - written) }
                ?.takeIf { kotlin.math.abs(it / 1000 * 1000 - written) <= SNAP_MS }
        } else {
            written.takeIf { durationMs <= 0 || it <= durationMs }
        } ?: return@mapNotNull null
        TimeLink(match.groups[1]!!.range, ms)
    }.toList()

/** Si la nota ya lleva horas tocables, sobran los botones de momentos del reproductor. */
internal fun hasTimeLinks(markdown: String, markers: List<Long>, durationMs: Long): Boolean =
    timeLinks(markdown.replace("**", ""), markers, durationMs).isNotEmpty()
