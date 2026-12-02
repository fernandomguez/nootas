package com.fernandomguez.nootas.data.remote

object PromptTemplates {
    fun getSystemPrompt(template: NoteTemplate): String {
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

        return "$baseRules\n$language\n\n$specificStructure"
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
            ?.trim()?.trim('"', '\'')?.trim()
            ?: return null
        if (raw.isEmpty() || raw.startsWith("[")) return null
        return if (raw.length <= MAX_TITLE_LENGTH) raw else raw.take(MAX_TITLE_LENGTH).trimEnd() + "…"
    }

    private const val MAX_TITLE_LENGTH = 60
}
