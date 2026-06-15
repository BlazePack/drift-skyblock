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
 * Single SQLite file with exactly two tables:
 * - [lowball_visitor_offers] — items offered to you (item_name, attributes_json)
 * - [island_purchases] — items you bought on island
 */
object TradeAutomationDatabase {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-trade-db")
    private val gson = Gson()

    private val configDir: Path = FabricLoader.getInstance().configDir.resolve(ModConstants.MOD_ID)
    private val dbPath: Path = configDir.resolve("trade-automation.db")
    private val schemaVersionPath: Path = configDir.resolve("db-schema-version")
    private val jdbcUrl = "jdbc:sqlite:${dbPath.toAbsolutePath()}"

    /** Bump when the on-disk DB layout changes (triggers one-time delete + recreate). */
    private const val DB_SCHEMA_VERSION = 6

    @Volatile
    private var initialized = false

    fun init() {
        if (initialized) return
        configDir.toFile().mkdirs()
        ensureFreshDatabaseFile()
        connection().use { conn ->
            conn.createStatement().use { st ->
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS lowball_visitor_offers (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        item_name TEXT NOT NULL,
                        attributes_json TEXT NOT NULL,
                        player_name TEXT,
                        session_id TEXT,
                        price REAL,
                        first_offer REAL,
                        max_offer REAL,
                        market_comps_json TEXT
                    )
                    """.trimIndent(),
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS island_purchases (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        ts_ms INTEGER NOT NULL,
                        player_name TEXT NOT NULL,
                        display_name TEXT NOT NULL,
                        internal_id TEXT,
                        item_fingerprint TEXT NOT NULL,
                        paid_price REAL NOT NULL,
                        fair_value REAL,
                        first_offer REAL,
                        max_offer REAL,
                        recommended_sell REAL,
                        listed_price REAL,
                        attributes_json TEXT
                    )
                    """.trimIndent(),
                )
            }
        }
        initialized = true
        log.info(
            "Drift DB ready at {} (tables: lowball_visitor_offers, island_purchases)",
            dbPath.toAbsolutePath(),
        )
    }

    /**
     * Deletes [trade-automation.db] once when schema version changes, then creates an empty file.
     */
    private fun ensureFreshDatabaseFile() {
        val stored = if (Files.exists(schemaVersionPath)) {
            Files.readString(schemaVersionPath).trim().toIntOrNull() ?: 0
        } else {
            0
        }
        if (stored == DB_SCHEMA_VERSION && Files.exists(dbPath)) {
            return
        }
        if (Files.exists(dbPath)) {
            Files.delete(dbPath)
            log.info("Deleted old trade-automation.db at {}", dbPath.toAbsolutePath())
        }
        Files.writeString(schemaVersionPath, DB_SCHEMA_VERSION.toString())
    }

    fun logVisitorOffer(
        details: TradeItemAttributes.ItemDetails,
        playerName: String? = null,
        sessionId: String? = null,
        price: Double? = null,
        firstOffer: Double? = null,
        maxOffer: Double? = null,
    ): Long? {
        init()
        try {
            return connection().use { conn ->
                conn.prepareStatement(
                    """
                    INSERT INTO lowball_visitor_offers(
                        item_name, attributes_json, player_name, session_id,
                        price, first_offer, max_offer, market_comps_json
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    java.sql.Statement.RETURN_GENERATED_KEYS,
                ).use { ps ->
                    ps.setString(1, details.displayName)
                    ps.setString(2, details.attributesJson())
                    ps.setString(3, playerName)
                    ps.setString(4, sessionId)
                    ps.setObject(5, price)
                    ps.setObject(6, firstOffer)
                    ps.setObject(7, maxOffer)
                    ps.setString(8, null)
                    ps.executeUpdate()
                    ps.generatedKeys.use { keys ->
                        if (keys.next()) keys.getLong(1) else null
                    }
                }
            }.also {
                log.info(
                    "Saved lowball offer → {} | db={}",
                    details.displayName,
                    dbPath.toAbsolutePath(),
                )
            }
        } catch (e: Exception) {
            log.error("Failed to save lowball offer at {}", dbPath.toAbsolutePath(), e)
            return null
        }
    }

    fun updateVisitorOfferPricing(
        rowId: Long,
        price: Double,
        firstOffer: Double,
        maxOffer: Double,
        marketComps: List<StoredMarketComp>,
    ) {
        init()
        try {
            connection().use { conn ->
                conn.prepareStatement(
                    """
                    UPDATE lowball_visitor_offers
                    SET price = ?, first_offer = ?, max_offer = ?, market_comps_json = ?
                    WHERE id = ?
                    """.trimIndent(),
                ).use { ps ->
                    ps.setDouble(1, price)
                    ps.setDouble(2, firstOffer)
                    ps.setDouble(3, maxOffer)
                    ps.setString(4, gson.toJson(marketComps))
                    ps.setLong(5, rowId)
                    ps.executeUpdate()
                }
            }
        } catch (e: Exception) {
            log.error("Failed to update visitor offer pricing for row {}", rowId, e)
        }
    }

    fun recordIslandPurchase(
        playerName: String,
        displayName: String,
        internalId: String?,
        fingerprint: String,
        paidPrice: Double,
        fairValue: Double?,
        firstOffer: Double?,
        maxOffer: Double?,
        recommendedSell: Double?,
        listedPrice: Double?,
        attributesJson: String,
    ) {
        init()
        connection().use { conn ->
            conn.prepareStatement(
                """
                INSERT INTO island_purchases(
                    ts_ms, player_name, display_name, internal_id, item_fingerprint,
                    paid_price, fair_value, first_offer, max_offer, recommended_sell, listed_price, attributes_json
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use { ps ->
                ps.setLong(1, System.currentTimeMillis())
                ps.setString(2, playerName)
                ps.setString(3, displayName)
                ps.setString(4, internalId)
                ps.setString(5, fingerprint)
                ps.setDouble(6, paidPrice)
                ps.setObject(7, fairValue)
                ps.setObject(8, firstOffer)
                ps.setObject(9, maxOffer)
                ps.setObject(10, recommendedSell)
                ps.setObject(11, listedPrice)
                ps.setString(12, attributesJson)
                ps.executeUpdate()
            }
        }
    }

    fun recentVisitorOffers(limit: Int = 50): List<VisitorOfferRow> {
        init()
        return connection().use { conn ->
            conn.prepareStatement(
                """
                SELECT item_name, attributes_json
                FROM lowball_visitor_offers
                ORDER BY rowid DESC
                LIMIT ?
                """.trimIndent(),
            ).use { ps ->
                ps.setInt(1, limit.coerceIn(1, 200))
                ps.executeQuery().use { rs ->
                    val rows = mutableListOf<VisitorOfferRow>()
                    while (rs.next()) {
                        rows += VisitorOfferRow(
                            itemName = rs.getString("item_name"),
                            attributesSummary = summarizeAttributes(rs.getString("attributes_json")),
                        )
                    }
                    rows
                }
            }
        }
    }

    fun databasePath(): String = dbPath.toAbsolutePath().toString()

    private fun summarizeAttributes(json: String): String {
        if (json.isBlank() || json == "{}") return "—"
        return try {
            val type = object : TypeToken<Map<String, String>>() {}.type
            val map: Map<String, String> = gson.fromJson(json, type)
            if (map.isEmpty()) return "—"
            map.entries.take(8).joinToString(" · ") { "${it.key}: ${it.value}" }
        } catch (_: Exception) {
            json.take(120)
        }
    }

    private fun connection(): Connection = DriverManager.getConnection(jdbcUrl)
}

data class VisitorOfferRow(
    val itemName: String,
    val attributesSummary: String,
)

data class StoredMarketComp(
    val source: String,
    val price: Double,
    val sellerName: String?,
    val matchPercent: Int,
)
