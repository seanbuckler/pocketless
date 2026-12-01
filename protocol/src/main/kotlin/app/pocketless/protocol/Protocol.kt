package app.pocketless.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Wire format between the watch and the phone, sent over the Wear OS Data Layer
 * (MessageClient request/response). Google Play services only delivers these
 * messages between apps with the same package name AND signing certificate,
 * and encrypts them end to end when they are routed through the cloud.
 *
 * Even so, the phone treats every incoming request as untrusted input and
 * validates it with [decodeRequest] before acting on it.
 */
object Protocol {
    /** Bump when the wire format changes incompatibly. */
    const val VERSION = 1

    /** MessageClient path for an "ask" request. */
    const val PATH_ASK = "/pocketless/v1/ask"

    /** Capability advertised by the phone app (see phone res/values/wear.xml). */
    const val CAPABILITY_RELAY = "pocketless_relay"

    /** Hard limits enforced by the phone. Keep requests small: they come from a watch. */
    const val MAX_TURNS = 20
    const val MAX_TURN_CHARS = 4_000
    const val MAX_TOTAL_CHARS = 24_000
    const val MAX_REQUEST_BYTES = 64 * 1024

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun encodeRequest(request: AskRequest): ByteArray =
        json.encodeToString(AskRequest.serializer(), request).encodeToByteArray()

    /**
     * Parses and validates a request. Throws [ProtocolException] on anything
     * malformed, oversized, or out of order, so callers never see bad input.
     */
    fun decodeRequest(bytes: ByteArray): AskRequest {
        if (bytes.size > MAX_REQUEST_BYTES) throw ProtocolException("Request too large")
        val request = try {
            json.decodeFromString(AskRequest.serializer(), bytes.decodeToString())
        } catch (e: SerializationException) {
            throw ProtocolException("Malformed request")
        } catch (e: IllegalArgumentException) {
            throw ProtocolException("Malformed request")
        }
        validate(request)
        return request
    }

    fun encodeResponse(response: AskResponse): ByteArray =
        json.encodeToString(AskResponse.serializer(), response).encodeToByteArray()

    fun decodeResponse(bytes: ByteArray): AskResponse = try {
        json.decodeFromString(AskResponse.serializer(), bytes.decodeToString())
    } catch (e: SerializationException) {
        AskResponse.Failure(ErrorCode.BAD_RESPONSE, "Couldn't read the phone's reply")
    } catch (e: IllegalArgumentException) {
        AskResponse.Failure(ErrorCode.BAD_RESPONSE, "Couldn't read the phone's reply")
    }

    /**
     * Fits a running conversation inside the request limits: drops the oldest
     * exchanges first, keeps the first turn a user turn, and truncates any single
     * oversized turn. The newest user turn is always kept.
     */
    fun trimForRequest(turns: List<Turn>): List<Turn> {
        var result = turns
            .filter { it.text.isNotBlank() }
            .map { if (it.text.length > MAX_TURN_CHARS) it.copy(text = it.text.take(MAX_TURN_CHARS)) else it }
        while (result.size > MAX_TURNS || result.sumOf { it.text.length } > MAX_TOTAL_CHARS) {
            if (result.size <= 1) break
            result = result.drop(1)
        }
        while (result.isNotEmpty() && result.first().role != Role.USER) result = result.drop(1)
        return result
    }

    private fun validate(request: AskRequest) {
        if (request.version != VERSION) {
            throw ProtocolException("Unsupported protocol version ${request.version}")
        }
        val turns = request.turns
        if (turns.isEmpty()) throw ProtocolException("No message")
        if (turns.size > MAX_TURNS) throw ProtocolException("Too many turns")
        if (turns.last().role != Role.USER) throw ProtocolException("Last turn must be from the user")
        turns.zipWithNext().forEach { (a, b) ->
            if (a.role == b.role) throw ProtocolException("Turns must alternate")
        }
        if (turns.first().role != Role.USER) throw ProtocolException("First turn must be from the user")
        var total = 0
        for (turn in turns) {
            if (turn.text.isBlank()) throw ProtocolException("Empty turn")
            if (turn.text.length > MAX_TURN_CHARS) throw ProtocolException("Turn too long")
            total += turn.text.length
        }
        if (total > MAX_TOTAL_CHARS) throw ProtocolException("Conversation too long")
    }
}

class ProtocolException(message: String) : Exception(message)

@Serializable
enum class Role {
    @SerialName("user") USER,
    @SerialName("assistant") ASSISTANT,
}

@Serializable
data class Turn(val role: Role, val text: String)

@Serializable
data class AskRequest(
    val turns: List<Turn>,
    val version: Int = Protocol.VERSION,
)

@Serializable
enum class ErrorCode {
    /** No API key saved on the phone yet. */
    NO_API_KEY,
    /** Anthropic rejected the key (401/403). */
    INVALID_API_KEY,
    /** Too many requests, either our local limiter or Anthropic's 429. */
    RATE_LIMITED,
    /** Anthropic is overloaded or returned a 5xx. */
    SERVICE_UNAVAILABLE,
    /** The phone couldn't reach the internet. */
    NETWORK,
    /** The watch sent something the phone refused. */
    BAD_REQUEST,
    /** The reply couldn't be parsed. */
    BAD_RESPONSE,
    /** Watch-side only: no phone with Pocketless is reachable. */
    PHONE_UNREACHABLE,
    UNKNOWN,
}

@Serializable
sealed interface AskResponse {
    @Serializable
    @SerialName("ok")
    data class Success(val text: String) : AskResponse

    @Serializable
    @SerialName("error")
    data class Failure(val code: ErrorCode, val message: String) : AskResponse
}
