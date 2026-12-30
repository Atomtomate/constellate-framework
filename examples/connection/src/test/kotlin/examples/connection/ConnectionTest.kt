package examples.connection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ConnectionTest {
    @Test
    fun `waits grow to a limit, and start again after a connection that lasted`() {
        assertEquals(200.milliseconds, nextWait(100.milliseconds, lasted = 1.seconds))
        assertEquals(30.seconds, nextWait(20.seconds, lasted = 1.seconds))
        assertEquals(100.milliseconds, nextWait(30.seconds, lasted = 5.minutes))
    }
}
