package app.pocketless.phone.api

import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class AnthropicClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: AnthropicClient
    private val key = "sk-ant-api03-test-key-0000000000000000"
    private val turns = listOf(Turn(Role.USER, "hi"), Turn(Role.ASSISTANT, "hello"), Turn(Role.USER, "time?"))

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = AnthropicClient(OkHttpClient(), server.url("/"))
    }

    @After
    fun tearDown() = server.close()

    private fun enqueue(code: Int, body: String) =
        server.enqueue(MockResponse.Builder().code(code).body(body).addHeader("content-type", "application/json").build())

    private suspend fun call() = client.complete(key, "claude-haiku-5-5", "be brief", turns, 400)

    @Test
    fun sendsCorrectRequestAndParsesText() = runTest {
        enqueue(
            200,
            """{"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5",
               "content":[{"type":"text","text":"It's 3pm."},{"type":"text","text":" Enjoy!"}],
               "stop_reason":"end_turn","usage":{"input_tokens":5,"output_tokens":4}}""",
        )

        assertEquals(CompletionResult.Ok("It's 3pm. Enjoy!"), call())

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/v1/messages", recorded.url.encodedPath)
        assertEquals(key, recorded.headers["x-api-key"])
        assertEquals("2023-06-01", recorded.headers["anthropic-version"])

        val sent = Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        assertEquals("claude-haiku-5-5", sent["model"]!!.jsonPrimitive.content)
        assertEquals(400, sent["max_tokens"]!!.jsonPrimitive.int)
        assertEquals("be brief", sent["system"]!!.jsonPrimitive.content)
        val roles = sent["messages"]!!.jsonArray.map { it.jsonObject["role"]!!.jsonPrimitive.content }
        assertEquals(listOf("user", "assistant", "user"), roles)
        assertFalse("key must not appear in body", recorded.body!!.utf8().contains(key))
    }

    @Test
    fun ignoresNonTextBlocks() = runTest {
        enqueue(200, """{"content":[{"type":"thinking","thinking":"..."},{"type":"text","text":"Yes."}]}""")
        assertEquals(CompletionResult.Ok("Yes."), call())
    }

    @Test
    fun emptyReplyIsAnError() = runTest {
        enqueue(200, """{"content":[]}""")
        assertEquals(ErrorCode.BAD_RESPONSE, (call() as CompletionResult.Error).code)
    }

    @Test
    fun mapsHttpErrors() = runTest {
        val cases = mapOf(
            401 to ErrorCode.INVALID_API_KEY,
            403 to ErrorCode.INVALID_API_KEY,
            429 to ErrorCode.RATE_LIMITED,
            500 to ErrorCode.SERVICE_UNAVAILABLE,
            529 to ErrorCode.SERVICE_UNAVAILABLE,
            400 to ErrorCode.UNKNOWN,
        )
        for ((status, expected) in cases) {
            enqueue(status, """{"type":"error","error":{"type":"x","message":"model: not found"}}""")
            val result = call() as CompletionResult.Error
            assertEquals("HTTP $status", expected, result.code)
            assertFalse(result.message.contains(key))
        }
    }

    @Test
    fun surfacesApiMessageForClientErrors() = runTest {
        enqueue(400, """{"type":"error","error":{"type":"invalid_request_error","message":"model: claude-x not found"}}""")
        assertEquals("model: claude-x not found", (call() as CompletionResult.Error).message)
    }

    @Test
    fun malformedBodyIsAnError() = runTest {
        enqueue(200, "<html>proxy error</html>")
        assertEquals(ErrorCode.BAD_RESPONSE, (call() as CompletionResult.Error).code)
    }

    @Test
    fun networkFailureIsAnError() = runTest {
        server.close()
        assertEquals(ErrorCode.NETWORK, (call() as CompletionResult.Error).code)
    }
}
