package examples.people

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.LocalDate

/**
 * A birthday that was set, with its place in the list of all changes. It is also the message that
 * is sent, so other apps read these field names. The [mark] is random: a list that went on from an
 * older copy differs from the first even where the birthdays are alike.
 */
@Serializable
data class Change(val number: Long, val mark: String, val name: String, val birthday: String)

/** People's own file: the birthdays, and the numbered list of every change to them. */
class PeopleStore(file: Path) {
    private val url = "jdbc:sqlite:$file"

    init {
        // SQLite numbers the changes 1, 2, 3 without gaps, as long as none is deleted.
        val tables = """
            create table if not exists person (name text primary key, birthday text not null);
            create table if not exists change (
                number integer primary key,
                mark text not null default (hex(randomblob(16))),
                name text not null,
                birthday text not null
            );
        """
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use { it.executeUpdate(tables) }
        }
    }

    /** The number of the newest change, or 0. */
    val lastChange: StateFlow<Long>
        field = MutableStateFlow(readLastChange())

    /** Saves the birthday and its change together: neither is ever there alone. */
    suspend fun setBirthday(name: String, birthday: LocalDate) = withContext(Dispatchers.IO) {
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            val person = "insert or replace into person (name, birthday) values (?, ?)"
            val change = "insert into change (name, birthday) values (?, ?)"
            for (sql in listOf(person, change)) {
                connection.insert(sql, name, birthday)
            }
            connection.commit()
        }
        lastChange.value = readLastChange()
    }

    private fun Connection.insert(sql: String, name: String, birthday: LocalDate) {
        prepareStatement(sql).use { insert ->
            insert.setString(1, name)
            insert.setString(2, birthday.toString())
            insert.executeUpdate()
        }
    }

    /** The changes after [number], oldest first. */
    fun changesAfter(number: Long): List<Change> {
        val sql = "select number, mark, name, birthday from change where number > ? order by number"
        return DriverManager.getConnection(url).use { connection ->
            connection.prepareStatement(sql).use { query ->
                query.setLong(1, number)
                query.executeQuery().toChanges()
            }
        }
    }

    private fun ResultSet.toChanges(): List<Change> = buildList {
        while (next()) {
            add(Change(getLong(1), getString(2), getString(3), getString(4)))
        }
    }

    private fun readLastChange(): Long = DriverManager.getConnection(url).use { connection ->
        connection.createStatement().use {
            it.executeQuery("select coalesce(max(number), 0) from change").getLong(1)
        }
    }
}
