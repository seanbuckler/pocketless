package app.pocketless.phone.relay

import app.pocketless.phone.PocketlessApp
import app.pocketless.protocol.AskResponse
import app.pocketless.protocol.ErrorCode
import app.pocketless.protocol.Protocol
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.TaskCompletionSource
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Entry point for requests from the watch (MessageClient.sendRequest). Google Play
 * services binds to this service only for messages from our own app, signed with
 * our certificate, on a paired watch.
 */
class RelayService : WearableListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onRequest(nodeId: String, path: String, request: ByteArray): Task<ByteArray> {
        val handler = (application as PocketlessApp).relayHandler
        val result = TaskCompletionSource<ByteArray>()
        scope.launch {
            val bytes = try {
                withTimeout(REQUEST_TIMEOUT_MS) { handler.handle(path, request) }
            } catch (e: TimeoutCancellationException) {
                Protocol.encodeResponse(
                    AskResponse.Failure(ErrorCode.SERVICE_UNAVAILABLE, "Claude took too long to answer. Try again."),
                )
            }
            result.trySetResult(bytes)
        }
        return result.task
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_TIMEOUT_MS = 60_000L
    }
}
