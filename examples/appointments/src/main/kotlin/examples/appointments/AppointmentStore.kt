package examples.appointments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.ResultSet

/** What an appointment says. It is also the message: other apps read these field names. */
@Serializable
data class Appointment(val title: String, val day: String)

/** The newest state of the thing [id], null once deleted, and the number of its last change. */
data class Change(val id: String, val number: Long, val appointment: Appointment?)

/** The app's own file: the newest state of each appointment, and no older one. */
class AppointmentStore(file: Path) {
    private val url = "jdbc:sqlite:$file"

    init {
        // A deleted appointment keeps its row, so that its deletion can still be announced.
        val tables = """
            create table if not exists appointment (
                id text primary key, number integer not null, title text, day text,
                check ((title is null) = (day is null))
            );
            create table if not exists last_number (number integer not null);
            insert into last_number select 0 where not exists (select * from last_number);
        """
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { it.executeUpdate(tables) }
        }
    }

    /** The number of the newest change, or 0. */
    val lastNumber: StateFlow<Long>
        field = MutableStateFlow(readLastNumber())

    /**
     * Saves the appointment under the next number, or its deletion when it is null. The [id] is one
     * part of a subject: not empty, and without spaces, dots, `*` and `>`.
     */
    suspend fun save(id: String, appointment: Appointment?) = withContext(Dispatchers.IO) {
        require(id.isNotEmpty() && id.none { it.isWhitespace() || it in ".*>" }) {
            "Not a possible id: '$id'"
        }
        write(id, appointment)
        lastNumber.value = readLastNumber()
    }

    private fun write(id: String, appointment: Appointment?) {
        val row = "insert or replace into appointment select ?, number, ?, ? from last_number"
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            connection.createStatement().use {
                it.executeUpdate("update last_number set number = number + 1")
            }
            connection.prepareStatement(row).use {
                it.setString(1, id)
                it.setString(2, appointment?.title)
                it.setString(3, appointment?.day)
                it.executeUpdate()
            }
            connection.commit()
        }
    }

    /** What changed after [number], in the order of the last changes. */
    fun changesAfter(number: Long): List<Change> {
        val sql = "select id, number, title, day from appointment where number > ? order by number"
        return DriverManager.getConnection(url).use { connection ->
            connection.prepareStatement(sql).use { query ->
                query.setLong(1, number)
                query.executeQuery().toChanges()
            }
        }
    }

    private fun ResultSet.toChanges(): List<Change> = buildList {
        while (next()) {
            val id: String = getString(1)
            val title: String? = getString(3)
            val day: String? = getString(4)
            val appointment = title?.let { Appointment(it, checkNotNull(day)) }
            add(Change(id, getLong(2), appointment))
        }
    }

    private fun readLastNumber(): Long = DriverManager.getConnection(url).use { connection ->
        connection.createStatement().use {
            it.executeQuery("select number from last_number").getLong(1)
        }
    }
}
