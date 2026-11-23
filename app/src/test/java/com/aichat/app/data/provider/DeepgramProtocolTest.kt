package com.aichat.app.data.provider

import com.aichat.app.core.audio.deepgramTextChunks
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepgramProtocolTest {

    @Test
    fun `transcript is read from the first channel`() {
        val body = """
            {
              "results": {
                "channels": [
                  {
                    "alternatives": [
                      { "transcript": "Add two bottles of Barolo.", "confidence": 0.99 }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        assertEquals("Add two bottles of Barolo.", parseDeepgramTranscript(body))
    }

    @Test
    fun `missing transcript returns null`() {
        assertNull(parseDeepgramTranscript("""{"results":{"channels":[]}}"""))
    }

    @Test
    fun `listen url carries the model and language`() {
        val url = deepgramListenUrl("nova-3", "en-US").toHttpUrl()

        assertEquals("https", url.scheme)
        assertEquals("api.deepgram.com", url.host)
        assertEquals("/v1/listen", url.encodedPath)
        assertEquals("nova-3", url.queryParameter("model"))
        assertEquals("en-US", url.queryParameter("language"))
        assertEquals("true", url.queryParameter("smart_format"))
        assertEquals("true", url.queryParameter("punctuate"))
    }

    @Test
    fun `speak url requests raw 24 kHz pcm`() {
        val url = deepgramSpeakUrl("aura-2-thalia-en").toHttpUrl()

        assertEquals("/v1/speak", url.encodedPath)
        assertEquals("aura-2-thalia-en", url.queryParameter("model"))
        assertEquals("linear16", url.queryParameter("encoding"))
        assertEquals("none", url.queryParameter("container"))
        assertEquals("24000", url.queryParameter("sample_rate"))
    }

    @Test
    fun `deepgram errors use err_msg`() {
        val body = """{"err_code":"INVALID_AUTH","err_msg":"Invalid credentials.","request_id":"abc"}"""

        assertEquals("Invalid credentials.", deepgramErrorMessage(body))
    }

    @Test
    fun `long speech is split below the character limit`() {
        val chunks = deepgramTextChunks("one two three four", limit = 10)

        assertTrue(chunks.all { it.length <= 10 })
        assertEquals("one two three four", chunks.joinToString(" "))
    }
}
