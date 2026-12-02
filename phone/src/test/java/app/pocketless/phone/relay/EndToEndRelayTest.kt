package app.pocketless.phone.relay

import app.pocketless.phone.api.AnthropicClient
import app.pocketless.phone.data.ClaudeModel
import app.pocketless.phone.data.RelaySettings
import app.pocketless.protocol.AskRequest
import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Protocol
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises the whole request path except the Bluetooth hop:
 * watch-side encoding → bytes → phone RelayHandler → real AnthropicClient → HTTP
 * (MockWebServer standing in for api.anthropic.com) → bytes → watch-side decoding.
 */
class EndToEndRelayTest {

    private lateinit var api: MockWebServer
    private lateinit var relay: RelayHandler
    private val key = "sk-ant-api03-fake-e2e-000000000000"

    @Before
    fun setUp() {
        api = MockWebServer().apply { start() }
        val settings = object : RelaySettings {
            override suspend fun apiKey() = key
            override suspend fun model() = ClaudeModel.HAIKU
        }
        relay = RelayHandler(settings, AnthropicClient(OkHttpClient(), api.url("/")), RateLimiter(100, 60_000))
    }

    @After
    fun tearDown() = api.close()

    private fun reply(text: String) = api.enqueue(
        MockResponse.Builder().code(200).addHeader("content-type", "application/json")
            .body("""{"content":[{"type":"text","text":${JsonPrimitive(text)}}]}""")
            .build(),
    )

    /** What the watch does: trim, encode, send bytes; then decode the bytes it gets back. */
    private suspend fun watchAsks(conversation: List<Turn>): AskResponse {
        val wire = Protocol.encodeRequest(AskRequest(Protocol.trimForRequest(conversation)))
        return Protocol.decodeResponse(relay.handle(Protocol.PATH_ASK, wire))
    }

    private fun sentMessages(): List<Pair<String, String>> {
        val body = Json.parseToJsonElement(api.takeRequest().body!!.utf8()).jsonObject
        return body["messages"]!!.jsonArray.map {
            it.jsonObject["role"]!!.jsonPrimitive.content to it.jsonObject["content"]!!.jsonPrimitive.content
        }
    }

    @Test
    fun questionAndFollowUpRoundTrip() = runTest {
        val convo = mutableListOf(Turn(Role.USER, "what's the closest star"))
        reply("Proxima Centauri, about 4.24 light-years away.")
        val first = watchAsks(convo) as AskResponse.Success
        assertEquals("Proxima Centauri, about 4.24 light-years away.", first.text)
        assertEquals(listOf("user" to "what's the closest star"), sentMessages())

        convo += Turn(Role.ASSISTANT, first.text)
        convo += Turn(Role.USER, "how long to get there")
        reply("With today's spacecraft, tens of thousands of years.")
        val second = watchAsks(convo) as AskResponse.Success
        assertTrue(second.text.startsWith("With today's spacecraft"))
        assertEquals(listOf("user", "assistant", "user"), sentMessages().map { it.first })
    }

    @Test
    fun veryLongConversationIsTrimmedAndStillAccepted() = runTest {
        val convo = (0 until 59).map { if (it % 2 == 0) Turn(Role.USER, "q$it") else Turn(Role.ASSISTANT, "a$it") }
        reply("ok")
        assertTrue(watchAsks(convo) is AskResponse.Success)
        val sent = sentMessages()
        assertTrue(sent.size <= Protocol.MAX_TURNS)
        assertEquals("user" to "q58", sent.last())
        assertEquals("user", sent.first().first)
    }

    @Test
    fun unicodeAndQuotesSurviveTheTrip() = runTest {
        val tricky = "Translate \"good night\" to Japanese 🌙 and 中文, then \\n escape test"
        reply("おやすみなさい / 晚安 🌙")
        val r = watchAsks(listOf(Turn(Role.USER, tricky))) as AskResponse.Success
        assertEquals("おやすみなさい / 晚安 🌙", r.text)
        assertEquals(tricky, sentMessages().single().second)
    }

    @Test
    fun rejectedKeyReachesTheWatchAsAFriendlyError() = runTest {
        api.enqueue(MockResponse.Builder().code(401).body("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""").build())
        val r = watchAsks(listOf(Turn(Role.USER, "hi"))) as AskResponse.Failure
        assertEquals(ErrorCode.INVALID_API_KEY, r.code)
        assertTrue(!r.message.contains(key))
    }
}
