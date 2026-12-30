package examples.agenda

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/** What Agenda reads of an appointment's message. */
@Serializable
data class Entry(val title: String, val day: String)

/** Agenda's own file: the appointments it has heard of. */
class AgendaStore(file: Path) {
    private val url = "jdbc:sqlite:$file"

    init {
        val table = "create table if not exists entry (id text primary key, title text, day text)"
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { it.executeUpdate(table) }
        }
    }

    /** The entries by their appointment's id. */
    val entries: StateFlow<Map<String, Entry>>
        field = MutableStateFlow(readEntries())

    /** Saves the entry, or removes it when it is null. Doing so twice does no harm. */
    fun save(id: String, entry: Entry?) {
        val sql =
            if (entry == null) {
                "delete from entry where id = ?"
            } else {
                "insert or replace into entry values (?, ?, ?)"
            }
        DriverManager.getConnection(url).use { connection ->
            connection.prepareStatement(sql).use { statement ->
                statement.bind(listOfNotNull(id, entry?.title, entry?.day))
                statement.executeUpdate()
            }
        }
        entries.value = readEntries()
    }

    private fun PreparedStatement.bind(values: List<String>) =
        values.forEachIndexed { i, value -> setString(i + 1, value) }

    private fun readEntries(): Map<String, Entry> =
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use {
                it.executeQuery("select id, title, day from entry order by day").toEntries()
            }
        }

    private fun ResultSet.toEntries(): Map<String, Entry> = buildMap {
        while (next()) {
            val id: String = getString(1)
            val title: String = getString(2)
            val day: String = getString(3)
            put(id, Entry(title, day))
        }
    }
}
