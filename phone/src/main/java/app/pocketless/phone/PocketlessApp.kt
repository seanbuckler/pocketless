package app.pocketless.phone

import android.app.Application
import app.pocketless.phone.api.AnthropicClient
import app.pocketless.phone.data.SettingsStore
import app.pocketless.phone.relay.RateLimiter
import app.pocketless.phone.relay.RelayHandler
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Tiny manual dependency container. The app is small enough not to need a DI framework. */
class PocketlessApp : Application() {

    val settings: SettingsStore by lazy { SettingsStore(this) }

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    val claude: AnthropicClient by lazy { AnthropicClient(http) }

    val relayHandler: RelayHandler by lazy {
        RelayHandler(
            settings = settings,
            completer = claude,
            limiter = RateLimiter(maxRequests = 12, windowMillis = 60_000),
        )
    }
}
