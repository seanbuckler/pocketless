package app.pocketless.phone.relay

import app.pocketless.phone.api.Completer
import app.pocketless.phone.api.CompletionResult
import app.pocketless.phone.data.ClaudeModel
import app.pocketless.phone.data.RelaySettings
import app.pocketless.protocol.AskRequest
import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Protocol
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayHandlerTest {

    private class FakeSettings(var key: String? = "sk-ant-api03-fake-0000000000000", var model: ClaudeModel = ClaudeModel.SONNET) :
        RelaySettings {
        override suspend fun apiKey() = key
        override suspend fun model() = model
    }

    private class RecordingCompleter(private val result: CompletionResult = CompletionResult.Ok("Sure.")) : Completer {
        val calls = mutableListOf<Triple<String, String, List<Turn>>>()
        override suspend fun complete(apiKey: String, model: String, system: String, turns: List<Turn>, maxTokens: Int): CompletionResult {
            calls += Triple(apiKey, model, turns)
            return result
        }
    }

    private val ask = Protocol.encodeRequest(AskRequest(listOf(Turn(Role.USER, "Remind me what a parsec is"))))

    private fun handler(
        settings: RelaySettings = FakeSettings(),
        completer: Completer = RecordingCompleter(),
        limiter: RateLimiter = RateLimiter(100, 60_000),
    ) = RelayHandler(settings, completer, limiter)

    private suspend fun RelayHandler.respond(path: String = Protocol.PATH_ASK, bytes: ByteArray = ask) =
        Protocol.decodeResponse(handle(path, bytes))

    @Test
    fun forwardsValidRequestWithSavedKeyAndModel() = runTest {
        val completer = RecordingCompleter(CompletionResult.Ok("About 3.26 light-years."))
        val response = handler(completer = completer).respond()
        assertEquals(AskResponse.Success("About 3.26 light-years."), response)
        val (key, model, turns) = completer.calls.single()
        assertEquals("sk-ant-api03-fake-0000000000000", key)
        assertEquals("claude-sonnet-5-5", model)
        assertEquals("Remind me what a parsec is", turns.single().text)
    }

    @Test
    fun noKeyGivesFriendlyErrorWithoutCallingApi() = runTest {
        val completer = RecordingCompleter()
        val response = handler(settings = FakeSettings(key = null), completer = completer).respond()
        assertEquals(ErrorCode.NO_API_KEY, (response as AskResponse.Failure).code)
        assertTrue(completer.calls.isEmpty())
    }

    @Test
    fun unknownPathRejected() = runTest {
        val completer = RecordingCompleter()
        val response = handler(completer = completer).respond(path = "/evil")
        assertEquals(ErrorCode.BAD_REQUEST, (response as AskResponse.Failure).code)
        assertTrue(completer.calls.isEmpty())
    }

    @Test
    fun malformedPayloadRejectedWithoutCallingApi() = runTest {
        val completer = RecordingCompleter()
        listOf("garbage".encodeToByteArray(), ByteArray(0), ByteArray(Protocol.MAX_REQUEST_BYTES + 10)).forEach {
            val response = handler(completer = completer).respond(bytes = it)
            assertEquals(ErrorCode.BAD_REQUEST, (response as AskResponse.Failure).code)
        }
        assertTrue(completer.calls.isEmpty())
    }

    @Test
    fun rateLimitStopsFloodBeforeSpendingCredit() = runTest {
        val completer = RecordingCompleter()
        val h = handler(completer = completer, limiter = RateLimiter(2, 60_000) { 0L })
        assertTrue(h.respond() is AskResponse.Success)
        assertTrue(h.respond() is AskResponse.Success)
        val third = h.respond()
        assertEquals(ErrorCode.RATE_LIMITED, (third as AskResponse.Failure).code)
        assertEquals(2, completer.calls.size)
    }

    @Test
    fun apiErrorsPassThroughAsTypedFailures() = runTest {
        val completer = RecordingCompleter(CompletionResult.Error(ErrorCode.INVALID_API_KEY, "rejected"))
        assertEquals(
            AskResponse.Failure(ErrorCode.INVALID_API_KEY, "rejected"),
            handler(completer = completer).respond(),
        )
    }
}
