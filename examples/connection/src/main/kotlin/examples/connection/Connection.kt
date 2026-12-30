package examples.connection

import io.nats.client.Connection
import io.nats.client.ConnectionListener
import io.nats.client.IterableConsumer
import io.nats.client.JetStreamApiException
import io.nats.client.JetStreamStatusCheckedException
import io.nats.client.JetStreamStatusException
import io.nats.client.Message
import io.nats.client.Nats
import io.nats.client.Options
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val CONSUMER_DELETED = 409
private const val NO_SUCH_STREAM = 10059
private const val NOT_THE_NEXT_NUMBER = 10071

private val SHORTEST_WAIT = 100.milliseconds
private val LONGEST_WAIT = 30.seconds

/**
 * Lets [talk] use a connection to [broker], and starts it anew with a new one each time the
 * connection is lost, for as long as it runs. It also starts over when nobody made the stream yet,
 * when the stream was replaced, and when another sender was faster. Every other failure of [talk]
 * is thrown.
 */
suspend fun stayConnected(broker: String, talk: suspend (Connection) -> Unit): Unit =
    withContext(Dispatchers.IO) {
        var wait = SHORTEST_WAIT
        while (true) {
            val started = TimeSource.Monotonic.markNow()
            talkUntilLost(broker, talk)
            wait = nextWait(wait, started.elapsedNow())
            delay(wait)
        }
    }

/** The next message, or null when none comes within [timeout]. */
suspend fun IterableConsumer.next(timeout: Duration): Message? =
    runInterruptible { nextMessage(timeout.inWholeMilliseconds) }

/** Twice the last [wait], up to a limit, or the shortest again after a connection that [lasted]. */
internal fun nextWait(wait: Duration, lasted: Duration): Duration =
    if (lasted > LONGEST_WAIT) SHORTEST_WAIT else minOf(wait * 2, LONGEST_WAIT)

private suspend fun talkUntilLost(broker: String, talk: suspend (Connection) -> Unit) {
    try {
        talkOnce(broker, talk)
    } catch (away: IOException) {
        // Also a message that no stream takes: the next start makes the stream again.
        System.err.println("Lost the broker or the stream, and tries again: $away")
    } catch (replaced: JetStreamStatusCheckedException) {
        val status = (replaced.cause as? JetStreamStatusException)?.status
        if (status?.code != CONSUMER_DELETED) throw replaced
        System.err.println("Starts over, since the stream was replaced: $replaced")
    } catch (refused: JetStreamApiException) {
        if (refused.apiErrorCode !in setOf(NO_SUCH_STREAM, NOT_THE_NEXT_NUMBER)) throw refused
        System.err.println("Tries again after a refusal: $refused")
    }
}

private suspend fun talkOnce(broker: String, talk: suspend (Connection) -> Unit) {
    // The client reconnects by itself and tells nobody. But the broker may come back with older
    // data, so the first loss ends this connection.
    val lost = CompletableDeferred<Unit>()
    val listener = ConnectionListener { _, event ->
        if (event == ConnectionListener.Events.DISCONNECTED) lost.complete(Unit)
    }
    // With a limit, publishing after the last try fails with an IllegalStateException, which is not
    // taken for a lost connection.
    val options = Options.builder().server(broker).maxReconnects(-1).connectionListener(listener)
    coroutineScope {
        launch {
            lost.await()
            throw IOException("The connection was lost")
        }
        Nats.connect(options.build()).use { talk(it) }
    }
}
