package examples.people

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.nio.file.Path
import java.sql.DriverManager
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
        DriverManager.getConnection(url).use { it.createStatement().executeUpdate(tables) }
    }

    /** The number of the newest change, or 0. */
    val lastChange: StateFlow<Long>
        field = MutableStateFlow(readLastChange())

    /** Saves the birthday and its change together: neither is ever there alone. */
    fun setBirthday(name: String, birthday: LocalDate) {
        val inserts = listOf(
            "insert or replace into person (name, birthday) values (?, ?)",
            "insert into change (name, birthday) values (?, ?)",
        )
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            for (sql in inserts) {
                val insert = connection.prepareStatement(sql)
                insert.setString(1, name)
                insert.setString(2, birthday.toString())
                insert.executeUpdate()
            }
            connection.commit()
        }
        lastChange.value = readLastChange()
    }

    /** The changes after [number], oldest first. */
    fun changesAfter(number: Long): List<Change> =
        DriverManager.getConnection(url).use { connection ->
            val query = connection.prepareStatement(
                "select number, mark, name, birthday from change where number > ? order by number",
            )
            query.setLong(1, number)
            val rows = query.executeQuery()
            buildList {
                while (rows.next()) {
                    val (mark, name, birthday) = (2..4).map(rows::getString)
                    add(Change(rows.getLong(1), mark, name, birthday))
                }
            }
        }

    private fun readLastChange(): Long = DriverManager.getConnection(url).use {
        it.createStatement().executeQuery("select max(number) from change").getLong(1)
    }
}
