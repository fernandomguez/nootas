# Nootas

App Android para **grabar audio de larga duración** (conferencias, reuniones, conversaciones) y convertirlo en **notas estructuradas en Markdown** con la API de Gemini, usando **tu propia API Key**. Sin suscripciones, sin backend propio, sin cuentas.

> Proyecto personal publicado tal cual, por si a alguien le sirve. No es un producto: no hay soporte garantizado.

## Capturas

| Grabar y marcar momentos | Decidir al parar | Buscar y filtrar |
|:---:|:---:|:---:|
| <img src="docs/screenshots/01-grabar.png" width="240" alt="Pantalla de grabar con la línea de tiempo de momentos y el botón Importante"> | <img src="docs/screenshots/02-al-parar.png" width="240" alt="Pregunta al parar: crear nota, guardar solo el audio o descartar"> | <img src="docs/screenshots/03-notas.png" width="240" alt="Lista de notas con buscador y filtro por modo"> |
| **La hora de cada ⭐, en la nota** | **Pausar sin subir arriba** | **Editar en Markdown** |
| <img src="docs/screenshots/04-detalle.png" width="240" alt="Detalle de una nota con el reproductor y la hora de cada momento destacado dentro del texto"> | <img src="docs/screenshots/05-nota.png" width="240" alt="Texto de una nota sonando, con el botón de pausa en la barra inferior"> | <img src="docs/screenshots/06-editar.png" width="240" alt="Edición del título y el texto de una nota"> |
| **Ajustes y tema** | **Modo oscuro** | **Nota en oscuro** |
| <img src="docs/screenshots/07-ajustes.png" width="240" alt="Ajustes con la API key guardada y el selector de tema Auto, Claro u Oscuro"> | <img src="docs/screenshots/08-oscuro.png" width="240" alt="Pantalla de grabar en el tema oscuro"> | <img src="docs/screenshots/09-oscuro-nota.png" width="240" alt="Nota sonando en el tema oscuro"> |

*Las notas de las capturas son inventadas.*

## Novedades

<details open>
<summary><strong>0.3.0</strong> · 26 de diciembre de 2026 · Nuevo diseño</summary>

- **Diseño de cristal en negro**, con versión oscura y selector **Auto, Claro u Oscuro** en Ajustes.
- **La hora de cada ⭐, dentro de la nota:** tócala para escuchar ese momento, y pausa desde la barra inferior.
- **Resumen en Notas:** completadas, pendientes y minutos grabados.
- **Botón de grabar con relieve** y pantalla con más aire.

</details>

<details>
<summary><strong>0.2.0</strong> · 25 de diciembre de 2026</summary>

- **Momentos importantes:** márcalos mientras grabas y la nota los destaca con ⭐.
- **Tú decides al parar:** crear la nota, guardar solo el audio o descartar.
- **Edición:** corrige el título y el texto de tus notas.
- **Buscador** y filtro por modo.
- **Tablas y listas numeradas** en las notas.
- **Pantalla de grabar estable:** nada se mueve al empezar, y un doble toque no corta la grabación.

</details>

<details>
<summary><strong>0.1.0</strong> · 2 de diciembre de 2026 · Primera versión</summary>

- **Grabación larga en segundo plano**, con la pantalla bloqueada o desde otra app.
- **Cuatro modos:** Conferencia, Reunión, Conversación y Transcripción.
- **Notas en Markdown** con título automático, creadas con Gemini y tu propia clave.
- **El audio, a salvo:** se guarda en el móvil antes de subir nada, y puedes reintentar si falla la red.
- **Copiar y compartir** la nota como `.md`, o compartir el audio.
- **Historial** con el tamaño de cada audio y borrado de varias notas a la vez.

</details>

Todos los detalles, en el [historial de cambios](CHANGELOG.md).

## Cómo funciona

1. **Elige un modo** y pulsa Grabar. Puedes bloquear la pantalla o usar otras apps.
2. **Marca lo importante** con un toque mientras grabas.
3. **Decide al parar:** crear la nota, guardar solo el audio o descartar.
4. **Usa la nota:** léela, corrígela, cópiala o compártela como `.md`.

### Modos

| Modo | Qué genera |
|---|---|
| **Conferencia** | Resumen, desarrollo detallado por temas, glosario y puntos importantes |
| **Reunión** | Acta con acuerdos y tareas pendientes |
| **Conversación** | Diálogo por personas |
| **Transcripción** | Texto completo con marcas de tiempo |

## Qué hace

### Al grabar
- **Sesiones largas en segundo plano:** pensada para 45-60 minutos o más. Guarda en `.m4a` (AAC, mono, 16 kHz, 64 kbps).
- **Momentos importantes:** toca **Importante**, en la app o en la notificación. Una línea de tiempo enseña los que llevas; puedes ver todas las horas o deshacer el último.
- **Pantalla estable:** nada se mueve al empezar a grabar, y un doble toque no corta la grabación.
- **El audio, a salvo:** se guarda en el móvil **antes** de subir nada. Si falla la red, puedes reintentar sin perder la grabación.

### Al parar
- **No se envía nada hasta que lo pides.** Si guardas solo el audio, puedes crear la nota más tarde.

### Con tus notas
- **Momentos destacados:** la nota señala con ⭐ lo que marcaste, con su hora: tócala para volver a escucharlo. Las notas de versiones anteriores, o las de solo audio, muestran las horas junto al reproductor.
- **Editar:** corrige el título y el texto en Markdown. Si vuelves a procesar una nota editada, la app avisa antes de que pierdas los cambios.
- **Buscar y filtrar:** por palabras del título y el texto, sin importar mayúsculas ni tildes, y por modo.
- **Compartir:** cada nota lleva frontmatter YAML y un título automático. Puedes copiarla, compartirla como `.md` o compartir el audio.
- **Historial:** resume lo grabado, muestra lo que ocupa cada audio y permite borrar varias notas a la vez.

### Aspecto
- **Tema claro u oscuro**, o el del teléfono, a elegir en **Ajustes**.

## Privacidad

- El audio va directamente del dispositivo a la API de Google Gemini. No hay servidor intermedio.
- Al obtener la respuesta, el archivo subido a Gemini Files API se borra.
- Tu API Key se guarda cifrada en el dispositivo (`EncryptedSharedPreferences`).
- Con una clave gratuita de Google, Google puede usar los datos enviados para mejorar sus modelos. Para contenido confidencial, usa una clave con facturación.

## Instalar

1. Descarga el APK de la [última versión](../../releases/latest).
2. Ábrelo en el móvil y permite instalar apps de orígenes desconocidos.
3. Consigue una API Key en [Google AI Studio](https://aistudio.google.com/apikey) y pégala en **Ajustes**.

Requiere Android 9 (API 28) o superior. Para actualizar, instala el APK nuevo encima: se conservan tus notas y tu clave.

## Compilar

Necesitas JDK 17+ y el Android SDK.

```bash
./gradlew assembleDebug      # APK de depuración
./gradlew testDebugUnitTest  # tests
```

El APK queda en `app/build/outputs/apk/debug/`.

Para un build `release` firmado, crea un `keystore.properties` en la raíz (está en `.gitignore`):

```properties
storeFile=/ruta/a/tu.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Stack y arquitectura

Kotlin, Jetpack Compose (Material 3), Room, WorkManager, OkHttp y `MediaRecorder`. Servicio en primer plano con `foregroundServiceType="microphone"` y `PARTIAL_WAKE_LOCK`.

- `data/local`: Room y almacenamiento cifrado de la clave.
- `data/remote`: interfaz `AudioProcessor` (la UI no conoce a Gemini), `GeminiAudioProcessor` y las plantillas de prompt.
- `service`: grabación aislada de la UI.
- `ui`: pantallas y `NotesViewModel`.
- `work`: procesado robusto de audios largos.

Los audios se suben en streaming desde el archivo, sin cargarlos enteros en memoria.

## Notas

- El modelo y los prompts están pensados para notas **en castellano**. Se pueden cambiar en `GeminiAudioProcessor.kt` y `PromptTemplates.kt`.

## Licencia

[MIT](LICENSE)
