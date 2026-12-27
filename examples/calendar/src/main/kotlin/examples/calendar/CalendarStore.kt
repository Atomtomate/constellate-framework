package examples.calendar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.LocalDate

/** Calendar's own file: the birthdays it knows, and the number of the last change it read. */
class CalendarStore(file: Path) {
    private val url = "jdbc:sqlite:$file"

    init {
        val tables = """
            create table if not exists birthday (name text primary key, birthday text not null);
            create table if not exists last_read (number integer);
        """
        DriverManager.getConnection(url).use { it.execute(tables) }
    }

    /** The birthdays by name. */
    val birthdays: StateFlow<Map<String, LocalDate>>
        field = MutableStateFlow(readBirthdays())

    /** The number of the last change that was applied, or 0. */
    fun lastRead(): Long = DriverManager.getConnection(url).use { connection ->
        connection.createStatement().use {
            it.executeQuery("select coalesce(max(number), 0) from last_read").getLong(1)
        }
    }

    /** Saves the birthday and the [number] of its change together. */
    fun applyChange(number: Long, name: String, birthday: LocalDate) {
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            connection.prepareStatement("insert or replace into birthday values (?, ?)").use {
                it.setString(1, name)
                it.setString(2, birthday.toString())
                it.executeUpdate()
            }
            connection.execute("delete from last_read")
            connection.execute("insert into last_read values ($number)")
            connection.commit()
        }
        birthdays.value = readBirthdays()
    }

    private fun readBirthdays(): Map<String, LocalDate> =
        DriverManager.getConnection(url).use { connection ->
            connection.createStatement().use {
                it.executeQuery("select name, birthday from birthday order by name").toBirthdays()
            }
        }

    private fun ResultSet.toBirthdays(): Map<String, LocalDate> = buildMap {
        while (next()) {
            val name: String = getString(1)
            val birthday: String = getString(2)
            put(name, LocalDate.parse(birthday))
        }
    }

    private fun Connection.execute(sql: String) {
        createStatement().use { it.executeUpdate(sql) }
    }
}
