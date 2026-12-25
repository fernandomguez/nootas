# Nootas

App Android para **grabar audio de larga duración** (conferencias, reuniones, conversaciones) y convertirlo en **notas estructuradas en Markdown** con la API de Gemini, usando **tu propia API Key**. Sin suscripciones, sin backend propio, sin cuentas.

> Proyecto personal publicado tal cual, por si a alguien le sirve. No es un producto: no hay soporte garantizado.

## Capturas

<p align="center">
  <img src="docs/screenshots/01-grabar.png" width="23%" alt="Grabar">
  <img src="docs/screenshots/02-notas.png" width="23%" alt="Notas">
  <img src="docs/screenshots/03-detalle.png" width="23%" alt="Detalle de una nota">
  <img src="docs/screenshots/04-ajustes.png" width="23%" alt="Ajustes">
</p>

## Qué hace

- Graba en segundo plano (pantalla bloqueada o con otra app abierta) en `.m4a` (AAC, mono, 16 kHz, 64 kbps), pensado para sesiones de 45–60 minutos o más.
- Guarda siempre el audio en el móvil **antes** de subir nada. Si falla la red, puedes reintentar sin perder la grabación.
- **Momentos importantes:** mientras grabas, toca **Importante** (en la app o en la notificación) cuando oigas algo que no quieres perder. La nota destaca ese tramo con ⭐ en su sitio, y desde el detalle puedes volver a escucharlo.
- **Tú decides al parar:** la app pregunta si quieres crear la nota, guardar solo el audio o descartar la grabación. No se envía nada hasta que tú lo pides; si guardas solo el audio, puedes crear la nota más tarde.
- Cuatro modos, cada uno con su plantilla de salida:
  - **Conferencia**: resumen, desarrollo detallado por temas, glosario y puntos importantes.
  - **Reunión**: acta con acuerdos y tareas pendientes.
  - **Conversación**: diálogo por personas.
  - **Transcripción**: texto completo con marcas de tiempo.
- Cada nota lleva frontmatter YAML y un título automático. Puedes verla, copiarla o compartirla como `.md` (o compartir el audio).
- **Editar:** corrige el título y el texto en Markdown de una nota (en una que es solo audio, el título). Si vuelves a procesar una nota que has editado, la app avisa antes de que se pierdan los cambios.
- **Buscar y filtrar:** busca por palabras en el título y el texto, sin importar mayúsculas ni tildes, y filtra por modo.
- Historial con tamaño del audio y borrado de varias notas a la vez.

## Privacidad

- El audio va directamente del dispositivo a la API de Google Gemini. No hay servidor intermedio.
- Al obtener la respuesta, el archivo subido a Gemini Files API se borra.
- Tu API Key se guarda cifrada en el dispositivo (`EncryptedSharedPreferences`).
- Con una clave gratuita de Google, Google puede usar los datos enviados para mejorar sus modelos. Para contenido confidencial, usa una clave con facturación.

## Instalar

1. Descarga el APK desde la sección [Releases](../../releases).
2. Ábrelo en el móvil y permite instalar apps de orígenes desconocidos.
3. Consigue una API Key en [Google AI Studio](https://aistudio.google.com/apikey) y pégala en **Ajustes**.
4. Elige un modo y pulsa Grabar. Al parar, elige **Crear nota**.

Requiere Android 9 (API 28) o superior.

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
