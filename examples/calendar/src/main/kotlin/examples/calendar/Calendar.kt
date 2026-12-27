package examples.calendar

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.io.path.Path

/** Prints the birthdays, again after each change. Follows People when NATS_URL names a broker. */
suspend fun main(args: Array<String>) {
    val store = CalendarStore(Path(args.single()))
    // A scope of its own: when the exchange fails, the app goes on.
    val exchange = CoroutineScope(Dispatchers.IO)
    System.getenv("NATS_URL")?.let { broker -> exchange.launch { follow(store, broker) } }
    store.birthdays.collect(::println)
}
