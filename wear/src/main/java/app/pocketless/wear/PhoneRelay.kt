package app.pocketless.wear

import android.content.Context
import app.pocketless.protocol.AskRequest
import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Protocol
import app.pocketless.protocol.Turn
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** Sends a conversation to the phone and waits for Claude's answer. */
fun interface Asker {
    suspend fun ask(turns: List<Turn>): AskResponse
}

/**
 * Talks to the Pocketless phone app over the Wear OS Data Layer. The watch never
 * holds an API key and never touches the internet itself.
 */
class PhoneRelay(context: Context) : Asker {

    private val capabilities = Wearable.getCapabilityClient(context.applicationContext)
    private val messages = Wearable.getMessageClient(context.applicationContext)

    override suspend fun ask(turns: List<Turn>): AskResponse {
        val trimmed = Protocol.trimForRequest(turns)
        if (trimmed.isEmpty()) return AskResponse.Failure(ErrorCode.BAD_REQUEST, "Say something first.")

        return try {
            val nodes = capabilities
                .getCapability(Protocol.CAPABILITY_RELAY, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
            val phone = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                ?: return AskResponse.Failure(
                    ErrorCode.PHONE_UNREACHABLE,
                    "Can't reach your phone. Make sure Pocketless is installed there and Bluetooth is on.",
                )
            val reply = withTimeout(REQUEST_TIMEOUT_MS) {
                messages.sendRequest(phone.id, Protocol.PATH_ASK, Protocol.encodeRequest(AskRequest(trimmed))).await()
            }
            Protocol.decodeResponse(reply)
        } catch (e: TimeoutCancellationException) {
            AskResponse.Failure(ErrorCode.SERVICE_UNAVAILABLE, "No answer from your phone. Try again.")
        } catch (e: ApiException) {
            AskResponse.Failure(ErrorCode.PHONE_UNREACHABLE, "Lost connection to your phone. Try again.")
        }
    }

    private companion object {
        const val REQUEST_TIMEOUT_MS = 75_000L
    }
}
