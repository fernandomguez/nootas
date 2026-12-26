# Cambios

Novedades de cada versión de Nootas, de la más reciente a la más antigua.

## [0.3.0] - 2026-12-26

### Añadido
- **Selector de tema** en Ajustes: Auto, Claro u Oscuro.
- **Horas tocables en la nota:** cada ⭐ lleva el minuto de tu marca, y al tocarlo suena desde 5 segundos antes. Mientras suena hay un botón de pausa en la barra inferior.
- **Resumen en Notas:** completadas, pendientes y minutos grabados.

### Cambiado
- **Diseño nuevo:** cristal sobre fondo pastel con el negro como color principal, en claro y en oscuro. Ya no toma los colores del fondo de pantalla.
- Botón de grabar con relieve, pantalla de grabar con el nombre de la app y sin subtítulo, y más espacio entre elementos.
- En Ajustes, con una API key guardada solo queda «Eliminar API key»; para cambiarla se elimina y se pega la nueva.
- «Compartir audio» va a la derecha en el reproductor.

Las notas creadas antes de esta versión muestran las horas junto al reproductor hasta que se vuelvan a procesar.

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

[0.3.0]: https://github.com/fernandomguez/nootas/releases/tag/v0.3.0
[0.2.0]: https://github.com/fernandomguez/nootas/releases/tag/v0.2.0
[0.1.0]: https://github.com/fernandomguez/nootas/releases/tag/v0.1.0
