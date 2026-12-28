package examples.connection

import io.nats.client.Connection
import io.nats.client.JetStreamApiException
import io.nats.client.JetStreamStatusCheckedException
import io.nats.client.Nats
import io.nats.client.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

private const val NO_SUCH_STREAM = 10059
private const val NOT_THE_NEXT_NUMBER = 10071

/**
 * Lets [talk] use a connection to [broker], and a new one each time it is lost, for as long as it
 * runs. Waits for a broker that is away, for a stream nobody made yet, and after another sender was
 * faster. Every other failure of [talk] is thrown.
 */
suspend fun stayConnected(broker: String, talk: suspend (Connection) -> Unit): Unit =
    withContext(Dispatchers.IO) {
        // By default the client gives up after a while. Publishing then fails with an
        // IllegalStateException, which is not taken for a broker that is away.
        val options = Options.builder().server(broker).maxReconnects(-1).build()
        var wait = 1.seconds
        while (true) {
            val reached = talkUntilLost(options, talk)
            wait = if (reached) 1.seconds else minOf(wait * 2, 30.seconds)
            delay(wait)
        }
    }

/** Whether the broker was there at all. */
private suspend fun talkUntilLost(options: Options, talk: suspend (Connection) -> Unit): Boolean {
    var reached = false
    try {
        Nats.connect(options).use {
            reached = true
            talk(it)
        }
    } catch (away: IOException) {
        System.err.println("Waits for the broker: $away")
    } catch (replaced: JetStreamStatusCheckedException) {
        System.err.println("Starts over, since the stream was replaced: $replaced")
    } catch (refused: JetStreamApiException) {
        if (refused.apiErrorCode !in setOf(NO_SUCH_STREAM, NOT_THE_NEXT_NUMBER)) throw refused
        System.err.println("Tries again after a refusal: $refused")
    }
    return reached
}
