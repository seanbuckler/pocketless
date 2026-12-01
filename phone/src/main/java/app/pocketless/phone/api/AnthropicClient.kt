package app.pocketless.phone.api

import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Role
import app.pocketless.protocol.Turn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface CompletionResult {
    data class Ok(val text: String) : CompletionResult
    data class Error(val code: ErrorCode, val message: String) : CompletionResult
}

/** Abstraction over the Messages API so the relay logic can be tested without HTTP. */
fun interface Completer {
    suspend fun complete(
        apiKey: String,
        model: String,
        system: String,
        turns: List<Turn>,
        maxTokens: Int,
    ): CompletionResult
}

/**
 * Minimal client for the Claude Messages API.
 *
 * Security notes:
 * - The API key is sent only in the `x-api-key` header to [baseUrl], which is
 *   fixed to api.anthropic.com in production.
 * - No HTTP logging interceptor is installed, and error messages never contain
 *   the key or request bodies.
 */
class AnthropicClient(
    private val http: OkHttpClient,
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL,
) : Completer {

    override suspend fun complete(
        apiKey: String,
        model: String,
        system: String,
        turns: List<Turn>,
        maxTokens: Int,
    ): CompletionResult {
        val body = MessagesRequest(
            model = model,
            maxTokens = maxTokens,
            system = system,
            messages = turns.map {
                ApiMessage(role = if (it.role == Role.USER) "user" else "assistant", content = it.text)
            },
        )
        val request = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("v1/messages").build())
            .header("x-api-key", apiKey)
            .header("anthropic-version", API_VERSION)
            .header("content-type", "application/json")
            .post(json.encodeToString(MessagesRequest.serializer(), body).toRequestBody(JSON_MEDIA))
            .build()

        val response = try {
            http.newCall(request).await()
        } catch (e: IOException) {
            return CompletionResult.Error(ErrorCode.NETWORK, "Your phone couldn't reach Claude. Check its connection.")
        }

        return response.use { parse(it) }
    }

    private fun parse(response: Response): CompletionResult {
        val raw = response.body.string()
        if (!response.isSuccessful) return mapError(response.code, raw)
        return try {
            val parsed = json.decodeFromString(MessagesResponse.serializer(), raw)
            val text = parsed.content.filter { it.type == "text" }.mapNotNull { it.text }.joinToString("").trim()
            if (text.isEmpty()) {
                CompletionResult.Error(ErrorCode.BAD_RESPONSE, "Claude returned an empty reply.")
            } else {
                CompletionResult.Ok(text)
            }
        } catch (e: SerializationException) {
            CompletionResult.Error(ErrorCode.BAD_RESPONSE, "Couldn't read Claude's reply.")
        } catch (e: IllegalArgumentException) {
            CompletionResult.Error(ErrorCode.BAD_RESPONSE, "Couldn't read Claude's reply.")
        }
    }

    private fun mapError(status: Int, raw: String): CompletionResult.Error {
        val apiMessage = try {
            json.decodeFromString(ErrorEnvelope.serializer(), raw).error?.message
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
        return when (status) {
            401, 403 -> CompletionResult.Error(
                ErrorCode.INVALID_API_KEY,
                "Your API key was rejected. Check it in Pocketless on your phone.",
            )
            429 -> CompletionResult.Error(ErrorCode.RATE_LIMITED, "Rate limited by Anthropic. Try again shortly.")
            in 500..599 -> CompletionResult.Error(
                ErrorCode.SERVICE_UNAVAILABLE,
                "Claude is busy right now. Try again in a moment.",
            )
            else -> CompletionResult.Error(
                ErrorCode.UNKNOWN,
                // API error messages describe the request (e.g. "model not found"), never the key.
                apiMessage?.take(200) ?: "Request failed (HTTP $status).",
            )
        }
    }

    companion object {
        val DEFAULT_BASE_URL: HttpUrl = "https://api.anthropic.com/".toHttpUrl()
        const val API_VERSION = "2023-06-01"
        private val JSON_MEDIA = "application/json".toMediaType()
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
}

@Serializable
private data class MessagesRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String,
    val messages: List<ApiMessage>,
)

@Serializable
private data class ApiMessage(val role: String, val content: String)

@Serializable
private data class MessagesResponse(val content: List<ContentBlock> = emptyList())

@Serializable
private data class ContentBlock(val type: String, val text: String? = null)

@Serializable
private data class ErrorEnvelope(val error: ErrorBody? = null)

@Serializable
private data class ErrorBody(val type: String? = null, val message: String? = null)
