package examples.calendar

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path
import java.sql.DriverManager
import java.time.LocalDate

/** Calendar's own file: the birthdays it knows, and the number of the last change it read. */
class CalendarStore(file: Path) {
    private val url = "jdbc:sqlite:$file"

    init {
        val tables = """
            create table if not exists birthday (name text primary key, birthday text not null);
            create table if not exists last_read (number integer);
        """
        DriverManager.getConnection(url).use { it.createStatement().executeUpdate(tables) }
    }

    /** The birthdays by name. */
    val birthdays: StateFlow<Map<String, LocalDate>>
        field = MutableStateFlow(readBirthdays())

    /** The number of the last change that was applied, or 0. */
    fun lastRead(): Long = DriverManager.getConnection(url).use {
        it.createStatement().executeQuery("select max(number) from last_read").getLong(1)
    }

    /** Saves the birthday and the [number] of its change together. */
    fun applyChange(number: Long, name: String, birthday: LocalDate) {
        DriverManager.getConnection(url).use { connection ->
            connection.autoCommit = false
            val insert =
                connection.prepareStatement("insert or replace into birthday values (?, ?)")
            insert.setString(1, name)
            insert.setString(2, birthday.toString())
            insert.executeUpdate()
            connection.createStatement().executeUpdate("delete from last_read")
            connection.createStatement().executeUpdate("insert into last_read values ($number)")
            connection.commit()
        }
        birthdays.value = readBirthdays()
    }

    private fun readBirthdays(): Map<String, LocalDate> =
        DriverManager.getConnection(url).use { connection ->
            val rows = connection.createStatement()
                .executeQuery("select * from birthday order by name")
            buildMap {
                while (rows.next()) {
                    put(rows.getString("name"), LocalDate.parse(rows.getString("birthday")))
                }
            }
        }
}
