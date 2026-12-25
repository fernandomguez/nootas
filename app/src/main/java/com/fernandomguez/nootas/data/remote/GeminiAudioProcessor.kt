package com.fernandomguez.nootas.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Implementación de [AudioProcessor] sobre Gemini Files API (subida resumable en streaming)
 * + generateContent. El archivo remoto se borra siempre al terminar (privacidad).
 *
 * @param client cliente HTTP inyectable (tests); por defecto, uno con timeouts amplios para audios largos.
 */
class GeminiAudioProcessor(
    private val client: OkHttpClient = defaultClient(),
) : AudioProcessor {

    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com"

        /** La API key viaja en cabecera, nunca en la URL (no aparece en logs de URLs ni en mensajes). */
        private const val API_KEY_HEADER = "x-goog-api-key"

        /** Modelo principal. Si está saturado o retirado, se buscan reservas con ListModels. */
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val MIME_TYPE_M4A = "audio/mp4"
        private const val POLL_INTERVAL_MS = 2_000L
        private const val MAX_POLL_ATTEMPTS = 60

        /** Esperas entre reintentos de generateContent cuando el modelo está saturado (503/429/5xx). */
        internal val RETRY_DELAYS_MS = listOf(4_000L, 10_000L, 20_000L)

        /** Modelos de reserva como máximo, descubiertos con ListModels si el principal no responde. */
        private const val MAX_FALLBACK_MODELS = 3

        /**
         * 429 que no se arregla esperando unos segundos: el modelo no tiene cuota gratuita (`limit: 0`)
         * o se agotó la cuota diaria. En ese caso se prueba directamente otro modelo.
         */
        internal fun isQuotaExhausted(body: String): Boolean =
            "limit: 0" in body || "PerDay" in body || "per day" in body

        /** Texto y motivo de fin de una respuesta de generateContent. */
        internal data class ModelAnswer(val text: String, val finishReason: String?, val blockReason: String?)

        /**
         * Junta el texto de las partes del primer candidato que no son "pensamiento" y lee el
         * finishReason (y el bloqueo, si lo hubo).
         */
        internal fun parseAnswer(json: JSONObject): ModelAnswer {
            val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotEmpty() }
            val candidate = json.optJSONArray("candidates")?.optJSONObject(0)
                ?: return ModelAnswer("", null, blockReason)
            val text = StringBuilder()
            val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    if (part.optBoolean("thought", false)) continue
                    text.append(part.optString("text"))
                }
            }
            val finishReason = candidate.optString("finishReason").takeIf { it.isNotEmpty() }
            return ModelAnswer(text.toString(), finishReason, blockReason)
        }

        /**
         * Aviso que se añade al final de la nota si Gemini no confirmó que terminó con normalidad
         * (STOP). Mejor una nota marcada que una nota cortada en silencio.
         */
        internal fun truncationNotice(finishReason: String?): String? = when (finishReason) {
            "STOP" -> null
            null, "", "FINISH_REASON_UNSPECIFIED" -> "\n\n---\n\n**Aviso:** el servicio de IA no confirmó que la " +
                "respuesta estuviera completa. Revisa que el final de la nota corresponda al final del audio."
            "MAX_TOKENS" -> "\n\n---\n\n**Aviso:** la respuesta se cortó porque alcanzó la longitud máxima " +
                "que permite el modelo. Lo anterior es correcto, pero puede faltar el final del audio."
            else -> "\n\n---\n\n**Aviso:** el servicio de IA interrumpió la respuesta ($finishReason). " +
                "Puede faltar parte del contenido."
        }

        /** Saturación o fallo temporal del servidor: merece la pena reintentar. */
        internal fun isRetryable(code: Int): Boolean = code == 429 || code in 500..599

        /**
         * Elige modelos de reserva de la respuesta de ListModels: modelos "flash" de texto que admiten
         * generateContent, sin los ya probados, los más nuevos primero.
         */
        internal fun pickFallbackModels(listModelsJson: String, exclude: Set<String>): List<String> {
            val models = JSONObject(listModelsJson).optJSONArray("models") ?: return emptyList()
            val excludedWords = listOf("image", "tts", "live", "embedding", "audio", "native", "exp", "preview")
            return (0 until models.length())
                .map { models.getJSONObject(it) }
                .filter { m ->
                    val methods = m.optJSONArray("supportedGenerationMethods")
                    methods != null && (0 until methods.length()).any { methods.getString(it) == "generateContent" }
                }
                .map { it.getString("name").removePrefix("models/") }
                .filter { name -> "flash" in name && excludedWords.none { it in name } && name !in exclude }
                .sortedDescending()
                .take(MAX_FALLBACK_MODELS)
        }
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val CODE_FENCE_REGEX =
            Regex("^```[\\w-]*[ \\t]*\\r?\\n(.*?)\\r?\\n?```$", RegexOption.DOT_MATCHES_ALL)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(600, TimeUnit.SECONDS)
            .build()

        /**
         * Hace `trim()` y quita una posible valla de código envolvente (```markdown … ```).
         * No exige que el resultado empiece por `---`.
         */
        internal fun cleanMarkdown(raw: String): String {
            val trimmed = raw.trim()
            val match = CODE_FENCE_REGEX.matchEntire(trimmed) ?: return trimmed
            return match.groupValues[1].trim()
        }
    }

    override suspend fun processAudio(
        audioFile: File,
        template: NoteTemplate,
        apiKey: String,
        markersMs: List<Long>,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            // resetInterrupted puede devolver a PENDING notas con el .m4a borrado o vacío: validar antes de subir.
            if (!audioFile.isFile || audioFile.length() == 0L) {
                return@withContext Result.failure(IllegalArgumentException("Archivo vacío o inexistente"))
            }
            if (apiKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("API Key vacía"))
            }
            var uploadedFileName: String? = null
            try {
                val uploaded = uploadAudioToFilesApi(audioFile, apiKey)
                uploadedFileName = uploaded.name
                if (uploaded.state != "ACTIVE") {
                    waitUntilActive(uploaded.name, apiKey)
                }
                val systemPrompt = PromptTemplates.getSystemPrompt(template, markersMs)
                val markdown = generateWithRetryAndFallback(uploaded.uri, systemPrompt, apiKey)
                Result.success(markdown)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(redactApiKey(e, apiKey))
            } finally {
                uploadedFileName?.let { deleteRemoteFile(it, apiKey) }
            }
        }

    private data class UploadedFile(val uri: String, val name: String, val state: String?)

    private fun uploadAudioToFilesApi(file: File, apiKey: String): UploadedFile {
        val fileSize = file.length()
        val metadataJson = JSONObject().apply {
            put("file", JSONObject().apply { put("display_name", file.name) })
        }.toString()

        val initRequest = Request.Builder()
            .url("$BASE_URL/upload/v1beta/files")
            .addHeader(API_KEY_HEADER, apiKey)
            .addHeader("X-Goog-Upload-Protocol", "resumable")
            .addHeader("X-Goog-Upload-Command", "start")
            .addHeader("X-Goog-Upload-Header-Content-Length", fileSize.toString())
            .addHeader("X-Goog-Upload-Header-Content-Type", MIME_TYPE_M4A)
            .post(metadataJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val uploadUrl = client.newCall(initRequest).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Error init upload (${resp.code}): ${resp.body?.string()}")
            resp.header("X-Goog-Upload-URL") ?: throw IOException("Falta X-Goog-Upload-URL")
        }

        // Zero OOM: el .m4a se envía en streaming desde disco, nunca como ByteArray/Base64.
        val uploadRequest = Request.Builder()
            .url(uploadUrl)
            .addHeader(API_KEY_HEADER, apiKey)
            .addHeader("Content-Length", fileSize.toString())
            .addHeader("X-Goog-Upload-Offset", "0")
            .addHeader("X-Goog-Upload-Command", "upload, finalize")
            .post(file.asRequestBody(MIME_TYPE_M4A.toMediaType()))
            .build()

        client.newCall(uploadRequest).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Error upload (${resp.code}): $body")
            val json = JSONObject(body).getJSONObject("file")
            return UploadedFile(
                uri = json.getString("uri"),
                name = json.getString("name"),
                state = json.optString("state").takeIf { it.isNotEmpty() },
            )
        }
    }

    /** Consulta el estado del archivo cada 2 s (máx. 60 intentos) hasta que sea ACTIVE. */
    private suspend fun waitUntilActive(fileName: String, apiKey: String) {
        repeat(MAX_POLL_ATTEMPTS) { attempt ->
            val request = Request.Builder()
                .url("$BASE_URL/v1beta/$fileName")
                .addHeader(API_KEY_HEADER, apiKey)
                .get()
                .build()
            val state = client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IOException("Error consultando estado del archivo (${resp.code}): $body")
                JSONObject(body).optString("state")
            }
            when (state) {
                "ACTIVE" -> return
                "FAILED" -> throw IOException("Gemini no pudo procesar el archivo de audio (state=FAILED)")
            }
            if (attempt < MAX_POLL_ATTEMPTS - 1) delay(POLL_INTERVAL_MS)
        }
        throw IOException("Tiempo de espera agotado: el archivo no llegó a ACTIVE")
    }

    /** outputTokenLimit de cada modelo (consultado una vez por proceso). */
    private val outputLimits = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Máximo de tokens de salida del modelo, para pedirlo explícitamente. Null si no se puede saber. */
    private fun outputTokenLimit(model: String, apiKey: String): Int? {
        outputLimits[model]?.let { return it }
        val request = Request.Builder()
            .url("$BASE_URL/v1beta/models/$model")
            .addHeader(API_KEY_HEADER, apiKey)
            .get()
            .build()
        val limit = runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                JSONObject(resp.body?.string().orEmpty()).optInt("outputTokenLimit", 0).takeIf { it > 0 }
            }
        }.getOrNull() ?: return null
        outputLimits[model] = limit
        return limit
    }

    /** Error HTTP de generateContent con su código, para decidir si reintentar. */
    private class GenerateHttpException(val code: Int, message: String) : IOException(message)

    /**
     * generateContent con reintentos (saturación 503/429/5xx, sin volver a subir el audio) y, si el
     * modelo principal sigue sin responder o ya no existe (404), prueba con modelos de reserva.
     * Si todo falla, lanza el último error (el resumen para el usuario se hace en la UI).
     */
    private suspend fun generateWithRetryAndFallback(fileUri: String, systemPrompt: String, apiKey: String): String {
        val tried = mutableSetOf<String>()
        var lastError: IOException? = null
        var candidates = listOf(MODEL_NAME)
        var fallbacksLoaded = false
        while (true) {
            for (model in candidates) {
                if (!tried.add(model)) continue
                for (attempt in 0..RETRY_DELAYS_MS.size) {
                    try {
                        return generateStructuredNotes(model, fileUri, systemPrompt, apiKey)
                    } catch (e: GenerateHttpException) {
                        lastError = e
                        // Cuota a cero en el plan gratuito o diaria agotada: esperar no sirve, se salta de modelo.
                        if (e.code == 429 && isQuotaExhausted(e.message.orEmpty())) break
                        if (isRetryable(e.code) && attempt < RETRY_DELAYS_MS.size) {
                            delay(RETRY_DELAYS_MS[attempt])
                            continue
                        }
                        if (isRetryable(e.code) || e.code == 404) break // siguiente modelo
                        throw e // 400, 401, 403...: reintentar no lo arregla
                    }
                }
            }
            if (fallbacksLoaded) break
            fallbacksLoaded = true
            candidates = runCatching { pickFallbackModels(listModels(apiKey), tried) }.getOrDefault(emptyList())
            if (candidates.isEmpty()) break
        }
        throw lastError ?: IOException("No hay ningún modelo disponible")
    }

    private fun listModels(apiKey: String): String {
        val request = Request.Builder()
            .url("$BASE_URL/v1beta/models?pageSize=200")
            .addHeader(API_KEY_HEADER, apiKey)
            .get()
            .build()
        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("Error listando modelos (${resp.code})")
            return body
        }
    }

    private fun generateStructuredNotes(model: String, fileUri: String, systemPrompt: String, apiKey: String): String {
        val payload = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().apply { put(JSONObject().put("text", systemPrompt)) })
            })
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("file_data", JSONObject().apply {
                                put("mime_type", MIME_TYPE_M4A)
                                put("file_uri", fileUri)
                            })
                        })
                        put(JSONObject().put("text", "Analiza el audio adjunto y genera las notas siguiendo estrictamente tus instrucciones de formato."))
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                // Las transcripciones de una hora son largas: se pide el máximo que admite el modelo.
                outputTokenLimit(model, apiKey)?.let { put("maxOutputTokens", it) }
            })
        }.toString()

        // Respuesta completa de una vez (no streaming): el streaming dejaba notas cortadas sin aviso
        // en el móvil real. El tiempo de espera de lectura es amplio (10 min) porque el procesado ya
        // corre en una tarea en primer plano y una transcripción de una hora tarda en generarse.
        val request = Request.Builder()
            .url("$BASE_URL/v1beta/models/$model:generateContent")
            .addHeader(API_KEY_HEADER, apiKey)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw GenerateHttpException(resp.code, "Error generateContent (${resp.code}): $body")
            val answer = parseAnswer(JSONObject(body))
            if (answer.text.isBlank()) {
                val why = answer.blockReason?.let { "bloqueada: $it" } ?: "finishReason=${answer.finishReason ?: "desconocido"}"
                throw IOException("Gemini devolvió una respuesta sin texto ($why)")
            }
            return cleanMarkdown(answer.text) + (truncationNotice(answer.finishReason) ?: "")
        }
    }

    private fun deleteRemoteFile(fileName: String, apiKey: String) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL/v1beta/$fileName")
                .addHeader(API_KEY_HEADER, apiKey)
                .delete()
                .build()
            client.newCall(req).execute().close()
        } catch (_: Exception) {
            // Best effort: Gemini borra los archivos automáticamente a las 48 h.
        }
    }

    /** Defensa en profundidad: aunque la key va en cabecera, nunca dejar que aparezca en un mensaje de error. */
    private fun redactApiKey(e: Exception, apiKey: String): Exception {
        val message = e.message ?: return e
        if (!message.contains(apiKey)) return e
        return IOException(message.replace(apiKey, "***"))
    }
}
