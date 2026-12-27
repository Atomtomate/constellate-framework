package examples.people

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.io.path.Path

/** Reads lines such as `Ada 1990-05-01`. Announces them when NATS_URL names a broker. */
fun main(args: Array<String>) {
    val store = PeopleStore(Path(args.single()))
    // A scope of its own: when the exchange fails, the app goes on.
    val exchange = CoroutineScope(Dispatchers.IO)
    System.getenv("NATS_URL")?.let { broker -> exchange.launch { announce(store, broker) } }
    for (line in generateSequence(::readlnOrNull)) {
        val (name, birthday) = line.split(' ')
        store.setBirthday(name, LocalDate.parse(birthday))
    }
    // The client's threads would keep the app running.
    exchange.cancel()
}
