package app.pocketless.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {

    private fun user(text: String) = Turn(Role.USER, text)
    private fun assistant(text: String) = Turn(Role.ASSISTANT, text)

    @Test
    fun requestRoundTrips() {
        val request = AskRequest(listOf(user("hi"), assistant("hello"), user("weather?")))
        val decoded = Protocol.decodeRequest(Protocol.encodeRequest(request))
        assertEquals(request, decoded)
    }

    @Test
    fun responsesRoundTrip() {
        val ok = AskResponse.Success("Sunny, 72°F.")
        val err = AskResponse.Failure(ErrorCode.NO_API_KEY, "Add your key on the phone")
        assertEquals(ok, Protocol.decodeResponse(Protocol.encodeResponse(ok)))
        assertEquals(err, Protocol.decodeResponse(Protocol.encodeResponse(err)))
    }

    @Test
    fun garbageResponseBecomesFailureNotCrash() {
        val decoded = Protocol.decodeResponse("not json".encodeToByteArray())
        assertTrue(decoded is AskResponse.Failure)
        assertEquals(ErrorCode.BAD_RESPONSE, (decoded as AskResponse.Failure).code)
    }

    @Test
    fun rejectsMalformedJson() {
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest("{oops".encodeToByteArray())
        }
    }

    @Test
    fun rejectsOversizedPayloadBeforeParsing() {
        val huge = ByteArray(Protocol.MAX_REQUEST_BYTES + 1) { 'a'.code.toByte() }
        assertThrows(ProtocolException::class.java) { Protocol.decodeRequest(huge) }
    }

    @Test
    fun rejectsWrongVersion() {
        val bytes = Protocol.encodeRequest(AskRequest(listOf(user("hi")), version = 99))
        assertThrows(ProtocolException::class.java) { Protocol.decodeRequest(bytes) }
    }

    @Test
    fun rejectsEmptyAndBlankTurns() {
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(emptyList())))
        }
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(listOf(user("   ")))))
        }
    }

    @Test
    fun rejectsBadTurnOrder() {
        listOf(
            listOf(assistant("I go first?"), user("no")),
            listOf(user("a"), user("b")),
            listOf(user("a"), assistant("b")),
        ).forEach { turns ->
            assertThrows(ProtocolException::class.java) {
                Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(turns)))
            }
        }
    }

    @Test
    fun rejectsTooManyOrTooLongTurns() {
        val tooLong = user("x".repeat(Protocol.MAX_TURN_CHARS + 1))
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(listOf(tooLong))))
        }
        val many = (0 until Protocol.MAX_TURNS + 1).map { if (it % 2 == 0) user("q") else assistant("a") }
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(many)))
        }
    }

    @Test
    fun rejectsTooLongConversation() {
        val chunk = "x".repeat(Protocol.MAX_TURN_CHARS)
        val turns = (0 until 7).map { if (it % 2 == 0) user(chunk) else assistant(chunk) }
        assertThrows(ProtocolException::class.java) {
            Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(turns)))
        }
    }

    @Test
    fun trimKeepsShortConversationsIntact() {
        val turns = listOf(user("a"), assistant("b"), user("c"))
        assertEquals(turns, Protocol.trimForRequest(turns))
    }

    @Test
    fun trimDropsOldestTurnsAndAlwaysProducesAValidRequest() {
        val long = (0 until 41).map { if (it % 2 == 0) user("q$it") else assistant("a$it") }
        val trimmed = Protocol.trimForRequest(long)
        assertTrue(trimmed.size <= Protocol.MAX_TURNS)
        assertEquals("q40", trimmed.last().text)
        // Must pass the phone's validation.
        Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(trimmed)))
    }

    @Test
    fun trimRespectsTotalCharacterBudget() {
        val chunk = "x".repeat(Protocol.MAX_TURN_CHARS)
        val turns = (0 until 9).map { if (it % 2 == 0) user(chunk) else assistant(chunk) }
        val trimmed = Protocol.trimForRequest(turns)
        assertTrue(trimmed.sumOf { it.text.length } <= Protocol.MAX_TOTAL_CHARS)
        Protocol.decodeRequest(Protocol.encodeRequest(AskRequest(trimmed)))
    }

    @Test
    fun trimTruncatesAnOversizedTurn() {
        val trimmed = Protocol.trimForRequest(listOf(user("y".repeat(Protocol.MAX_TURN_CHARS * 2))))
        assertEquals(Protocol.MAX_TURN_CHARS, trimmed.single().text.length)
    }

    @Test
    fun ignoresUnknownFieldsForForwardCompatibility() {
        val json = """{"version":1,"turns":[{"role":"user","text":"hi","extra":1}],"future":true}"""
        val decoded = Protocol.decodeRequest(json.encodeToByteArray())
        assertEquals("hi", decoded.turns.single().text)
    }
}
