package com.fernandomguez.nootas.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GeminiAudioProcessorTest {

    private var networkCalls = 0

    /** Cliente que registra cualquier intento de red: estos casos nunca deben tocarla. */
    private val noNetworkClient = OkHttpClient.Builder()
        .addInterceptor(Interceptor { chain ->
            networkCalls++
            throw AssertionError("Llamada de red inesperada: ${chain.request().url.encodedPath}")
        })
        .build()

    private val processor = GeminiAudioProcessor(noNetworkClient)
    private val tempFiles = mutableListOf<File>()

    @After
    fun tearDown() {
        tempFiles.forEach { it.delete() }
    }

    private fun tempFile(content: String?): File =
        File.createTempFile("voicenote", ".m4a").also { file ->
            tempFiles += file
            content?.let { file.writeText(it) }
        }

    @Test
    fun missingFile_failsWithIllegalArgument() = runTest {
        val missing = File(System.getProperty("java.io.tmpdir"), "no_existe_${System.nanoTime()}.m4a")

        val result = processor.processAudio(missing, NoteTemplate.CLASS, "fake-key")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, networkCalls)
    }

    @Test
    fun emptyFile_fails() = runTest {
        val empty = tempFile(content = null)

        val result = processor.processAudio(empty, NoteTemplate.MEETING, "fake-key")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, networkCalls)
    }

    @Test
    fun blankApiKey_withValidFile_fails() = runTest {
        val audio = tempFile(content = "not really audio")

        val result = processor.processAudio(audio, NoteTemplate.CONVERSATION, "   ")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, networkCalls)
    }

    @Test
    fun cleanMarkdown_trimsAndRemovesWrappingFence() {
        val raw = "  \n```markdown\n---\ntipo: clase\n---\n# Título\n```\n  "
        assertEquals("---\ntipo: clase\n---\n# Título", GeminiAudioProcessor.cleanMarkdown(raw))
    }

    @Test
    fun cleanMarkdown_removesBareFence() {
        val raw = "```\n---\ntipo: reunion\n---\n```"
        assertEquals("---\ntipo: reunion\n---", GeminiAudioProcessor.cleanMarkdown(raw))
    }

    @Test
    fun cleanMarkdown_keepsTextWithoutFrontmatter() {
        val raw = "  # Sin frontmatter\n\ntexto  "
        val cleaned = GeminiAudioProcessor.cleanMarkdown(raw)
        assertEquals("# Sin frontmatter\n\ntexto", cleaned)
        assertFalse(cleaned.startsWith("---"))
    }

    @Test
    fun cleanMarkdown_keepsInnerFences() {
        val raw = "---\ntipo: clase\n---\n# T\n\n```kotlin\nval x = 1\n```"
        assertEquals(raw, GeminiAudioProcessor.cleanMarkdown(raw))
    }

    @Test
    fun apiKey_travelsInHeader_neverInUrl() = runTest {
        val requests = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                requests += chain.request()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("error")
                    .body("{\"error\":\"boom\"}".toResponseBody())
                    .build()
            })
            .build()
        val audio = tempFile("audio-falso")

        val result = GeminiAudioProcessor(client).processAudio(audio, NoteTemplate.CLASS, "SECRET-KEY-123")

        assertTrue(result.isFailure)
        assertFalse(result.exceptionOrNull()?.message.orEmpty().contains("SECRET-KEY-123"))
        assertTrue("sin peticiones: ${result.exceptionOrNull()}", requests.isNotEmpty())
        requests.forEach { req ->
            assertNull(req.url.queryParameter("key"))
            assertFalse(req.url.toString().contains("SECRET-KEY-123"))
            assertEquals("SECRET-KEY-123", req.header("x-goog-api-key"))
        }
    }

    @Test
    fun isRetryable_onlyForSaturationAndServerErrors() {
        assertTrue(GeminiAudioProcessor.isRetryable(503))
        assertTrue(GeminiAudioProcessor.isRetryable(429))
        assertTrue(GeminiAudioProcessor.isRetryable(500))
        assertFalse(GeminiAudioProcessor.isRetryable(400))
        assertFalse(GeminiAudioProcessor.isRetryable(401))
        assertFalse(GeminiAudioProcessor.isRetryable(404))
    }

    @Test
    fun pickFallbackModels_keepsTextFlashModelsWithGenerateContent() {
        val json = """
            {"models": [
              {"name": "models/gemini-3.8-flash", "supportedGenerationMethods": ["generateContent"]},
              {"name": "models/gemini-3.8-flash-lite", "supportedGenerationMethods": ["generateContent", "countTokens"]},
              {"name": "models/gemini-3.5-flash", "supportedGenerationMethods": ["generateContent"]},
              {"name": "models/gemini-3.8-flash-image", "supportedGenerationMethods": ["generateContent"]},
              {"name": "models/gemini-3.8-pro", "supportedGenerationMethods": ["generateContent"]},
              {"name": "models/text-embedding-9", "supportedGenerationMethods": ["embedContent"]}
            ]}
        """.trimIndent()
        val picked = GeminiAudioProcessor.pickFallbackModels(json, exclude = setOf("gemini-3.8-flash"))
        assertEquals(listOf("gemini-3.8-flash-lite", "gemini-3.5-flash"), picked)
    }

    @Test
    fun pickFallbackModels_emptyWhenNoModels() {
        assertTrue(GeminiAudioProcessor.pickFallbackModels("{}", emptySet()).isEmpty())
    }

    @Test
    fun isQuotaExhausted_detectsZeroFreeTierAndDailyLimits() {
        assertTrue(GeminiAudioProcessor.isQuotaExhausted("Quota exceeded ... limit: 0, model: x"))
        assertTrue(GeminiAudioProcessor.isQuotaExhausted("quotaId: GenerateRequestsPerDayPerProjectPerModel-FreeTier"))
        assertFalse(GeminiAudioProcessor.isQuotaExhausted("Resource exhausted, please retry"))
    }

    @Test
    fun parseAnswer_joinsPartsSkipsThoughtsAndReadsFinishReason() {
        val json = org.json.JSONObject(
            """{"candidates":[{"content":{"parts":[
                {"text":"pensando","thought":true},
                {"text":"---\ntipo: clase\n---\n"},
                {"text":"# Título"}
            ]},"finishReason":"STOP"}]}"""
        )
        val answer = GeminiAudioProcessor.parseAnswer(json)
        assertEquals("---\ntipo: clase\n---\n# Título", answer.text)
        assertEquals("STOP", answer.finishReason)
    }

    @Test
    fun parseAnswer_reportsBlockReason() {
        val answer = GeminiAudioProcessor.parseAnswer(org.json.JSONObject("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))
        assertTrue(answer.text.isEmpty())
        assertEquals("SAFETY", answer.blockReason)
    }

    @Test
    fun truncationNotice_onlyWhenNotFinishedNormally() {
        assertNull(GeminiAudioProcessor.truncationNotice("STOP"))
        // Sin finishReason no se puede dar por completa: se marca.
        assertTrue(GeminiAudioProcessor.truncationNotice(null)!!.contains("no confirmó"))
        assertTrue(GeminiAudioProcessor.truncationNotice("MAX_TOKENS")!!.contains("longitud máxima"))
        assertTrue(GeminiAudioProcessor.truncationNotice("SAFETY")!!.contains("SAFETY"))
    }
}
