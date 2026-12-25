# Cambios

Novedades de cada versión de Nootas, de la más reciente a la más antigua.

## [0.2.0] - 2026-12-25

### Añadido
- **Momentos importantes:** toca «Importante» mientras grabas, en la app o en la notificación. Una línea de tiempo muestra los que llevas, la nota los destaca con ⭐ y desde el detalle puedes volver a escucharlos.
- **Elegir al parar:** crear la nota, guardar solo el audio o descartar. No se envía nada hasta que lo eliges.
- **Editar notas:** título y texto en Markdown, con aviso antes de volver a procesar una nota editada.
- **Buscar y filtrar:** por palabras, sin importar tildes ni mayúsculas, y por modo.
- **Tablas y listas numeradas** en el detalle de la nota.

### Cambiado
- Nada se mueve en la pantalla de grabar al empezar, y un doble toque no corta la grabación.
- Se descartan las grabaciones de menos de un segundo.

## [0.1.0] - 2026-12-02

Primera versión.

- Grabación larga en segundo plano, con la pantalla bloqueada o desde otra app.
- Cuatro modos: Conferencia, Reunión, Conversación y Transcripción.
- Notas en Markdown con frontmatter YAML y título automático, creadas con la API de Gemini y tu propia clave.
- El audio se guarda en el móvil antes de subir nada, y se puede reintentar si falla la red.
- Copiar la nota, compartirla como `.md` o compartir el audio.
- Historial con el tamaño de cada audio y borrado de varias notas a la vez.
- API Key cifrada en el dispositivo.

[0.2.0]: https://github.com/fernandomguez/nootas/releases/tag/v0.2.0
[0.1.0]: https://github.com/fernandomguez/nootas/releases/tag/v0.1.0
