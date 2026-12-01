package app.pocketless.phone.relay

import app.pocketless.phone.api.Completer
import app.pocketless.phone.api.CompletionResult
import app.pocketless.phone.data.RelaySettings
import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Protocol
import app.pocketless.protocol.ProtocolException

/**
 * Turns raw request bytes from the watch into response bytes. Pure Kotlin with no
 * Android types, so every path (including hostile input) is covered by unit tests.
 * It never throws: every failure becomes a typed [AskResponse.Failure].
 */
class RelayHandler(
    private val settings: RelaySettings,
    private val completer: Completer,
    private val limiter: RateLimiter,
) {

    suspend fun handle(path: String, requestBytes: ByteArray): ByteArray =
        Protocol.encodeResponse(respond(path, requestBytes))

    private suspend fun respond(path: String, requestBytes: ByteArray): AskResponse {
        if (path != Protocol.PATH_ASK) {
            return AskResponse.Failure(ErrorCode.BAD_REQUEST, "Unknown request. Update Pocketless on both devices.")
        }
        val request = try {
            Protocol.decodeRequest(requestBytes)
        } catch (e: ProtocolException) {
            return AskResponse.Failure(ErrorCode.BAD_REQUEST, e.message ?: "Bad request")
        }
        if (!limiter.tryAcquire()) {
            return AskResponse.Failure(ErrorCode.RATE_LIMITED, "Slow down a little. Try again in a minute.")
        }
        val apiKey = settings.apiKey()
            ?: return AskResponse.Failure(ErrorCode.NO_API_KEY, "Open Pocketless on your phone and add your API key.")

        return when (
            val result = completer.complete(
                apiKey = apiKey,
                model = settings.model().apiId,
                system = SYSTEM_PROMPT,
                turns = request.turns,
                maxTokens = MAX_TOKENS,
            )
        ) {
            is CompletionResult.Ok -> AskResponse.Success(result.text)
            is CompletionResult.Error -> AskResponse.Failure(result.code, result.message)
        }
    }

    companion object {
        const val MAX_TOKENS = 400

        val SYSTEM_PROMPT = """
            You are being used through Pocketless, a smartwatch app. Replies are read on a small round
            screen, usually mid-activity. Answer in plain text with no markdown, headings, tables or
            code blocks. Lead with the answer. Keep it to 1-3 short sentences unless the user asks for
            more detail or a list. Input arrives through speech-to-text, so allow for small
            transcription errors.
        """.trimIndent().replace("\n", " ")
    }
}
