package dev.drift.data.pricing

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dev.drift.core.ModConstants
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/**
 * Separate SQLite DB for full island visit blocks (from /is until leave island).
 * Used for post-session review and future model training — not trade-automation.db.
 */
object IslandSessionLogDatabase {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-session-log")
    private val gson = Gson()

    private val configDir: Path = FabricLoader.getInstance().configDir.resolve(ModConstants.MOD_ID)
    private val dbPath: Path = configDir.resolve("island-session-log.db")
    private val schemaVersionPath: Path = configDir.resolve("island-session-log-schema-version")
    private val jdbcUrl = "jdbc:sqlite:${dbPath.toAbsolutePath()}"

    private const val DB_SCHEMA_VERSION = 1

    @Volatile
    private var initialized = false

    @Volatile
    private var activeSessionId: Long? = null

    fun init() {
        if (initialized) return
        configDir.toFile().mkdirs()
        ensureFreshDatabaseFile()
        connection().use { conn ->
            conn.createStatement().use { st ->
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS island_sessions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        started_at_ms INTEGER NOT NULL,
                        ended_at_ms INTEGER,
                        guest_count INTEGER NOT NULL DEFAULT 0,
                        notes TEXT
                    )
                    """.trimIndent(),
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS island_session_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        session_id INTEGER NOT NULL,
                        ts_ms INTEGER NOT NULL,
                        kind TEXT NOT NULL,
                        player_name TEXT,
                        payload_json TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
        initialized = true
        log.info("Island session log DB at {}", dbPath.toAbsolutePath())
    }

    fun beginIslandBlock(guestCount: Int) {
        init()
        endIslandBlock("superseded")
        try {
            connection().use { conn ->
                conn.prepareStatement(
                    "INSERT INTO island_sessions(started_at_ms, guest_count) VALUES (?, ?)",
                ).use { ps ->
                    ps.setLong(1, System.currentTimeMillis())
                    ps.setInt(2, guestCount.coerceAtLeast(0))
                    ps.executeUpdate()
                }
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT last_insert_rowid()").use { rs ->
                        if (rs.next()) activeSessionId = rs.getLong(1)
                    }
                }
            }
            event("island_block_start", null, mapOf("guest_count" to guestCount))
            log.info("Island session log #{} started ({} guests)", activeSessionId, guestCount)
        } catch (e: Exception) {
            log.warn("Failed to begin island session log", e)
        }
    }

    fun endIslandBlock(reason: String = "left_island") {
        val id = activeSessionId ?: return
        try {
            event("island_block_end", null, mapOf("reason" to reason))
            connection().use { conn ->
                conn.prepareStatement(
                    "UPDATE island_sessions SET ended_at_ms = ?, notes = ? WHERE id = ?",
                ).use { ps ->
                    ps.setLong(1, System.currentTimeMillis())
                    ps.setString(2, reason.take(200))
                    ps.setLong(3, id)
                    ps.executeUpdate()
                }
            }
            log.info("Island session log #{} ended ({})", id, reason)
        } catch (e: Exception) {
            log.warn("Failed to end island session log", e)
        } finally {
            activeSessionId = null
        }
    }

    fun activeSession(): Long? = activeSessionId

    fun event(kind: String, playerName: String? = null, payload: Map<String, Any?> = emptyMap()) {
        val id = activeSessionId ?: return
        init()
        try {
            val json = gson.toJson(payload)
            connection().use { conn ->
                conn.prepareStatement(
                    """
                    INSERT INTO island_session_events(session_id, ts_ms, kind, player_name, payload_json)
                    VALUES (?, ?, ?, ?, ?)
                    """.trimIndent(),
                ).use { ps ->
                    ps.setLong(1, id)
                    ps.setLong(2, System.currentTimeMillis())
                    ps.setString(3, kind)
                    ps.setString(4, playerName)
                    ps.setString(5, json)
                    ps.executeUpdate()
                }
            }
        } catch (e: Exception) {
            log.debug("Session log event failed: {}", kind, e)
        }
    }

    fun recentSessions(limit: Int = 10): List<SessionSummary> {
        init()
        return connection().use { conn ->
            conn.prepareStatement(
                """
                SELECT s.id, s.started_at_ms, s.ended_at_ms, s.guest_count, s.notes,
                    (SELECT COUNT(*) FROM island_session_events e WHERE e.session_id = s.id) AS event_count
                FROM island_sessions s
                ORDER BY s.id DESC
                LIMIT ?
                """.trimIndent(),
            ).use { ps ->
                ps.setInt(1, limit.coerceIn(1, 50))
                ps.executeQuery().use { rs ->
                    val out = mutableListOf<SessionSummary>()
                    while (rs.next()) {
                        out += SessionSummary(
                            id = rs.getLong("id"),
                            startedAtMs = rs.getLong("started_at_ms"),
                            endedAtMs = rs.getLong("ended_at_ms").takeIf { !rs.wasNull() },
                            guestCount = rs.getInt("guest_count"),
                            notes = rs.getString("notes"),
                            eventCount = rs.getInt("event_count"),
                        )
                    }
                    out
                }
            }
        }
    }

    fun eventsForSession(sessionId: Long, limit: Int = 500): List<SessionEventRow> {
        init()
        return connection().use { conn ->
            conn.prepareStatement(
                """
                SELECT ts_ms, kind, player_name, payload_json
                FROM island_session_events
                WHERE session_id = ?
                ORDER BY id ASC
                LIMIT ?
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, sessionId)
                ps.setInt(2, limit.coerceIn(1, 2000))
                ps.executeQuery().use { rs ->
                    val out = mutableListOf<SessionEventRow>()
                    while (rs.next()) {
                        val json = rs.getString("payload_json") ?: "{}"
                        val payload: Map<String, Any?> = try {
                            val type = object : TypeToken<Map<String, Any?>>() {}.type
                            gson.fromJson(json, type)
                        } catch (_: Exception) {
                            mapOf("raw" to json)
                        }
                        out += SessionEventRow(
                            tsMs = rs.getLong("ts_ms"),
                            kind = rs.getString("kind"),
                            playerName = rs.getString("player_name"),
                            payload = payload,
                        )
                    }
                    out
                }
            }
        }
    }

    fun databasePath(): String = dbPath.toAbsolutePath().toString()

    private fun ensureFreshDatabaseFile() {
        val stored = if (Files.exists(schemaVersionPath)) {
            Files.readString(schemaVersionPath).trim().toIntOrNull() ?: 0
        } else {
            0
        }
        if (stored == DB_SCHEMA_VERSION && Files.exists(dbPath)) return
        if (Files.exists(dbPath)) Files.delete(dbPath)
        Files.writeString(schemaVersionPath, DB_SCHEMA_VERSION.toString())
    }

    private fun connection(): Connection = DriverManager.getConnection(jdbcUrl)
}

data class SessionSummary(
    val id: Long,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val guestCount: Int,
    val notes: String?,
    val eventCount: Int,
)

data class SessionEventRow(
    val tsMs: Long,
    val kind: String,
    val playerName: String?,
    val payload: Map<String, Any?>,
)
