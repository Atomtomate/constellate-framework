package examples.people

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.io.path.Path

/**
 * Reads lines such as `Ada 1990-05-01`. When NATS_URL names a broker it announces them, and goes on
 * after the end of the input until it is stopped, so that nothing stays unsent.
 */
suspend fun main(args: Array<String>) {
    val store = PeopleStore(Path(args.single()))
    // A scope of its own: when the exchange fails, the app goes on.
    val exchange = CoroutineScope(Dispatchers.IO)
    val announcing = System.getenv("NATS_URL")?.let { broker ->
        exchange.launch { announce(store, broker) }
    }
    for (line in generateSequence(::readlnOrNull)) {
        val (name, birthday) = line.split(' ')
        store.setBirthday(name, LocalDate.parse(birthday))
    }
    announcing?.join()
}
