package examples.people

import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.time.LocalDate
import kotlin.io.path.Path

/**
 * Reads lines such as `Ada 1990-05-01`. When NATS_URL names a broker it announces them, and goes on
 * after the end of the input until it is stopped, so that nothing stays unsent.
 */
suspend fun main(args: Array<String>): Unit = supervisorScope {
    val store = PeopleStore(Path(args.single()))
    // The scope is a supervisor's: when the exchange fails, the app goes on.
    System.getenv("NATS_URL")?.let { broker -> launch { announce(store, broker) } }
    for (line in generateSequence(::readlnOrNull)) {
        val (name, birthday) = line.split(' ')
        store.setBirthday(name, LocalDate.parse(birthday))
    }
}
