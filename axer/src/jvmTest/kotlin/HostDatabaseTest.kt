import io.github.orioneee.internal.ingest.AxerIngest
import io.github.orioneee.internal.ingest.IngestedDatabase
import io.github.orioneee.internal.ingest.IngestedRows
import io.github.orioneee.internal.processors.RoomReader
import io.github.orioneee.internal.room.HostConnection
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Databases the inspector reaches only through the app: it must not touch the app's connection state. */
class HostDatabaseTest {
    private val executed = mutableListOf<Pair<String, List<Any?>>>()

    private fun register(name: String, tag: String = "first") = AxerIngest.registerDatabase(name, IngestedDatabase { sql, args ->
        executed += sql to args
        when {
            "sqlite_master" in sql -> IngestedRows(listOf("name"), listOf(listOf("users")))
            "table_info" in sql -> IngestedRows(
                listOf("cid", "name", "type", "notnull", "dflt_value", "pk"),
                listOf(listOf(0L, "id", "INTEGER", 1L, null, 1L), listOf(1L, "title", "TEXT", 0L, null, 0L)),
            )

            "COUNT(*)" in sql -> IngestedRows(listOf("count"), listOf(listOf(1L)))
            "changes()" in sql -> IngestedRows(listOf("changes"), listOf(listOf(0L)))
            sql.startsWith("SELECT") -> IngestedRows(listOf("id", "title"), listOf(listOf(7L, tag)))
            else -> IngestedRows(emptyList(), emptyList())
        }
    })

    @Test
    fun readsThroughTheAppWithoutChangingItsConnection() = runBlocking {
        register("host-read")
        val reader = RoomReader()
        assertEquals(listOf("users"), reader.getAllTables("host-read").map { it.name })
        val row = reader.getTableContent("host-read", "users", page = 0, pageSize = 20).single()
        assertEquals(listOf("7", "first"), row.map { it?.value })
        assertEquals(listOf<Any?>(20L, 0L), executed.single { "LIMIT" in it.first }.second)
        assertTrue(executed.none { "foreign_keys" in it.first || "busy_timeout" in it.first })
    }

    @Test
    fun registeringAgainReplacesTheDatabase() = runBlocking {
        register("host-replaced")
        val reader = RoomReader()
        reader.getAllTables("host-replaced")
        register("host-replaced", tag = "second")
        val row = reader.getTableContent("host-replaced", "users", null, null).single()
        assertEquals("second", row.last()?.value)
    }

    @Test
    fun scriptsOpenNoTransactionOnTheAppsConnection() = runBlocking {
        register("host-script")
        val reader = RoomReader()
        reader.executeRawQuery("host-script", "DELETE FROM users; DELETE FROM users")
        assertTrue(executed.none { "SAVEPOINT" in it.first })
        assertFails { reader.executeRawQuery("host-script", "BEGIN") }
        assertTrue(executed.none { "BEGIN" in it.first })
    }

    @Test
    fun readOnlyQueriesCannotWrite() = runBlocking {
        register("host-read-only")
        val reader = RoomReader()
        assertEquals("7", reader.executeRawQuery("host-read-only", "SELECT * FROM users", readOnly = true).response.rows.single().cells.first()?.value)
        assertFails { reader.executeRawQuery("host-read-only", "DELETE FROM users", readOnly = true) }
        assertTrue(executed.none { "DELETE" in it.first })
        assertFalse(HostConnection.isReadOnlyStatement("WITH x AS (SELECT 1) DELETE FROM users"))
        assertFalse(HostConnection.isReadOnlyStatement("PRAGMA journal_mode(wal)"))
        assertTrue(HostConnection.isReadOnlyStatement("WITH x AS (SELECT 1) SELECT * FROM x"))
    }
}
