package examples.calendar

import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlin.io.path.Path

/** Prints the birthdays, again after each change. Follows People when NATS_URL names a broker. */
suspend fun main(args: Array<String>): Unit = supervisorScope {
    val store = CalendarStore(Path(args.single()))
    // The scope is a supervisor's: when the exchange fails, the app goes on.
    System.getenv("NATS_URL")?.let { broker -> launch { follow(store, broker) } }
    store.birthdays.collect(::println)
}
