package com.fernandomguez.nootas.data.remote

import java.util.Locale

object PromptTemplates {
    /** Sin [markersMs] el prompt es el de siempre; con ellas se añaden al final las instrucciones para destacarlas. */
    fun getSystemPrompt(template: NoteTemplate, markersMs: List<Long> = emptyList()): String {
        val baseRules = """
            Eres un asistente experto en síntesis y documentación técnica.
            Reglas estrictas:
            - Devuelve ÚNICAMENTE Markdown limpio, sin saludos ni comentarios introductorios.
            - Prioriza la completitud sobre la brevedad: no omitas contenido por ser largo; la nota puede ser extensa.
            - No inventes información que no esté en el audio. Si algo no se entiende, márcalo como [inaudible].
            - Empieza siempre con un bloque frontmatter YAML válido.
            - El frontmatter incluye siempre `titulo:` con un título corto (3-6 palabras, máximo 50
              caracteres) que diga de qué trata el audio y permita reconocerlo en una lista, por
              ejemplo "Derivadas parciales y gradiente" o "Presupuesto campaña de verano". Sin fecha,
              sin el tipo de nota y sin comillas dentro del texto.
        """.trimIndent()

        val specificStructure = when (template) {
            NoteTemplate.CLASS -> """
                Estructura obligatoria para CONFERENCIA / CLASE / FORMACIÓN:
                ---
                tipo: clase
                titulo: "[Título corto y reconocible]"
                asignatura_tema: "[Inferir título del tema]"
                ---
                # [Título descriptivo de la clase]
                
                ## Resumen ejecutivo
                (Párrafo de 3-4 líneas con el objetivo de la sesión. Es solo una introducción: el detalle va después)
                
                ## Desarrollo detallado
                (Es el cuerpo principal y debe ser EXHAUSTIVO. Sigue el orden de la clase y crea una
                subsección `###` por cada tema o bloque que se trate, en el mismo orden en que ocurre.
                En cada una recoge TODO lo que se explica: definiciones exactas, razonamientos paso a
                paso, fórmulas, datos, cifras, nombres, fechas, ejemplos y casos prácticos con su
                desarrollo completo, comparaciones, causas y consecuencias, y las preguntas o dudas
                de los asistentes con su respuesta. No resumas en una frase lo que el ponente tarda
                minutos en explicar: conserva el detalle y los matices. Usa viñetas anidadas, negrita
                para los términos clave y tablas cuando haya comparaciones o datos.)

                ## Glosario
                (Términos y conceptos técnicos que aparecen, cada uno con su definición tal como se
                explica. Omite la sección si no hay terminología relevante.)

                ## Puntos importantes
                (Lo que el ponente subraya como importante, advertencias y avisos de entregas o fechas.
                Si no hay nada de esto, omite la sección entera.)

                ## Posibles preguntas de examen
                (Incluye esta sección SOLO si en el audio se habla explícitamente de un examen,
                evaluación o prueba. Si no se menciona, NO la incluyas: ni el encabezado ni
                preguntas inventadas.)
            """.trimIndent()

            NoteTemplate.MEETING -> """
                Estructura obligatoria para REUNIÓN:
                ---
                tipo: reunion
                titulo: "[Título corto y reconocible]"
                asunto: "[Inferir asunto]"
                ---
                # Acta de reunión: [Asunto]
                
                ## Resumen ejecutivo
                (Contexto y objetivo principal en 3 líneas)
                
                ## Temas tratados
                (Puntos discutidos de forma objetiva y estructurada)
                
                ## Acuerdos y decisiones tomadas
                (Lista con viñetas de decisiones cerradas)
                
                ## Tareas pendientes (Action Items)
                - [ ] [Responsable si se menciona] — [Tarea y fecha límite si existe]
            """.trimIndent()

            NoteTemplate.CONVERSATION -> """
                Estructura obligatoria para CONVERSACIÓN:
                ---
                tipo: conversacion
                titulo: "[Título corto y reconocible]"
                tema: "[Inferir tema]"
                ---
                # Conversación: [Tema principal]
                
                ## Síntesis
                (Resumen breve de lo hablado y conclusiones, 2-3 líneas)

                ## Diálogo
                (Escribe la conversación como un diálogo, intervención por intervención y en el orden
                en que ocurre. Cada intervención va en su propio párrafo y empieza con la persona en
                negrita: **Persona 1:**, **Persona 2:**, **Persona 3:**... Numera a cada persona por
                orden de aparición y mantén siempre el mismo número para la misma voz. Si en el audio
                se dice el nombre de alguien, añádelo la primera vez entre paréntesis, por ejemplo
                **Persona 2 (Laura):**, y después sigue usando **Persona 2:**. Respeta lo que dice
                cada uno, quitando solo muletillas y repeticiones sin significado.)

                Ejemplo de formato:
                **Persona 1:** ¿Has terminado el informe?

                **Persona 2:** Casi, me falta revisar las cifras del último trimestre.
            """.trimIndent()

            NoteTemplate.TRANSCRIPT -> """
                Estructura obligatoria para TRANSCRIPCIÓN COMPLETA:
                ---
                tipo: transcripcion
                titulo: "[Título corto y reconocible]"
                tema: "[Inferir tema]"
                personas: [número de personas que hablan]
                ---
                # Transcripción: [Tema principal]

                (Transcribe TODO lo que se dice, de principio a fin y en orden. NO resumas, NO omitas
                partes y NO reordenes. Es una transcripción literal limpia: quita solo muletillas y
                repeticiones sin significado ("eh", "o sea", palabras repetidas), corrige la puntuación
                y respeta las palabras de quien habla.)

                (Divide el texto en párrafos por cambio de idea o de persona. Empieza cada párrafo con
                una marca de tiempo aproximada entre corchetes, por ejemplo **[00:00]**, **[03:15]**,
                **[1:02:40]**.)

                (Si habla más de una persona, antepón quién habla en negrita: **Persona 1:**,
                **Persona 2:**... con el nombre entre paréntesis la primera vez si se dice. Si solo
                habla una persona, no pongas etiqueta.)
            """.trimIndent()
        }

        // Las notas siempre en castellano (aunque la clase sea en inglés); la transcripción es literal.
        val language = if (template == NoteTemplate.TRANSCRIPT) {
            "Idioma de salida: el MISMO idioma en el que se habla en el audio. No traduzcas nada, " +
                "salvo el campo `titulo` del frontmatter, que va siempre en español."
        } else {
            "Idioma de salida: SIEMPRE en español de España, aunque el audio esté en otro idioma " +
                "(traduce el contenido). Los términos técnicos que no tengan traducción habitual " +
                "pueden quedarse en su idioma original."
        }

        val prompt = "$baseRules\n$language\n\n$specificStructure"
        return if (markersMs.isEmpty()) prompt else "$prompt\n\n${markerRules(template, markersMs)}"
    }

    /** Instrucciones para destacar los momentos que el usuario marcó mientras grababa. */
    private fun markerRules(template: NoteTemplate, markersMs: List<Long>): String {
        val times = markersMs.sorted().map { formatMarkerTime(it) }.distinct().joinToString(", ")
        val common = """
            Momentos importantes que el usuario marcó mientras grababa (tiempo desde el inicio del audio): $times
            - Cada minuto es un toque del usuario al oír algo importante, y puede llegar unos segundos tarde. Localiza de qué se habla ahí y trata como importante la explicación completa, desde que empieza la idea hasta que cambia el tema.
            - Varias marcas en un mismo tema forman un solo tramo importante.
            - Destaca cada tramo en su sitio, con ⭐ al principio, sin crear una sección aparte ni cambiar el orden.
            - No inventes nada para rellenar: si en ese punto no se dice nada relevante, no destaques nada.
            - Las marcas no restan detalle a lo demás: el resto de la nota se recoge igual de completo que si no hubiera marcas.
            - El frontmatter nunca lleva ⭐, tampoco `titulo:`.
        """.trimIndent()

        val byMode = when (template) {
            NoteTemplate.CLASS -> "- Pon el ⭐ en el encabezado `###` del tema o al principio de la viñeta que " +
                "corresponda, y desarrolla ese tramo con más detalle. Las marcas por sí solas no añaden nada a " +
                "\"Puntos importantes\", que sigue siendo solo para lo que subraya el ponente."
            NoteTemplate.MEETING -> "- Pon el ⭐ al principio del tema, acuerdo o tarea que corresponda (en las " +
                "tareas, después de la casilla `- [ ]`), y desarrolla ese punto con más detalle."
            NoteTemplate.CONVERSATION -> "- Pon el ⭐ al principio de cada intervención del tramo importante, " +
                "delante de quien habla, y no resumas esas intervenciones."
            NoteTemplate.TRANSCRIPT -> "- Pon el ⭐ al principio de cada párrafo del tramo importante, delante de " +
                "la marca de tiempo (por ejemplo ⭐ **[17:30]**), sin cambiar ninguna palabra: solo se añade el ⭐."
        }

        // La transcripción ya lleva su marca de tiempo detrás del ⭐; en el resto se pide la de la marca.
        val time = if (template == NoteTemplate.TRANSCRIPT) "" else "\n- Justo detrás de cada ⭐ escribe " +
            "entre paréntesis el minuto de la marca de ese tramo, tal cual está en la lista de arriba " +
            "(por ejemplo ⭐ (17:30)); si el tramo reúne varias marcas, usa la primera."

        return "$common\n$byMode$time"
    }

    /** `mm:ss`, o `h:mm:ss` desde una hora. */
    private fun formatMarkerTime(ms: Long): String {
        val totalSeconds = ms / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds)
        } else {
            "%02d:%02d".format(Locale.ROOT, minutes, seconds)
        }
    }

    /**
     * Lee `titulo:` del frontmatter YAML inicial de la respuesta. Devuelve null si no hay
     * frontmatter, no viene el campo o está vacío / sin rellenar.
     */
    fun extractTitle(markdown: String): String? {
        val lines = markdown.trimStart().lines()
        if (lines.firstOrNull()?.trim() != "---") return null
        val end = (1 until lines.size).firstOrNull { lines[it].trim() == "---" } ?: return null
        val raw = (1 until end).map { lines[it].trim() }
            .firstOrNull { it.startsWith("titulo:") }
            ?.removePrefix("titulo:")
            ?.trim()?.let(::unquote)?.trim()
            ?: return null
        if (raw.isEmpty() || raw.startsWith("[")) return null
        return if (raw.length <= MAX_TITLE_LENGTH) raw else raw.take(MAX_TITLE_LENGTH).trimEnd() + "…"
    }

    /** Quita las comillas del valor; entre comillas dobles deshace además los escapes `\"` y `\\`. */
    private fun unquote(value: String): String =
        if (value.length >= 2 && value.startsWith('"') && value.endsWith('"') && '\\' in value) {
            value.substring(1, value.length - 1).replace(Regex("""\\(["\\])"""), "$1")
        } else {
            value.trim('"', '\'')
        }

    /**
     * Cambia la línea `titulo:` del frontmatter inicial y deja el resto del texto tal cual, finales de
     * línea incluidos. Sin frontmatter o sin `titulo:` devuelve el texto sin tocar.
     */
    fun replaceTitle(markdown: String, title: String): String {
        // Cada trozo conserva su final de línea, para volver a juntarlos sin cambiarlo.
        val lines = markdown.split(Regex("(?<=\n)|(?<=\r)(?!\n)")).toMutableList()
        val start = lines.indexOfFirst { it.isNotBlank() }
        if (start < 0 || lines[start].trim() != "---") return markdown
        val end = (start + 1 until lines.size).firstOrNull { lines[it].trim() == "---" } ?: return markdown
        val index = (start + 1 until end).firstOrNull { lines[it].trim().startsWith("titulo:") } ?: return markdown
        val line = lines[index].trimEnd('\r', '\n')
        val indent = line.takeWhile { it.isWhitespace() }
        val escaped = title.replace("\\", "\\\\").replace("\"", "\\\"")
        lines[index] = "${indent}titulo: \"$escaped\"" + lines[index].substring(line.length)
        return lines.joinToString("")
    }

    private const val MAX_TITLE_LENGTH = 60
}
