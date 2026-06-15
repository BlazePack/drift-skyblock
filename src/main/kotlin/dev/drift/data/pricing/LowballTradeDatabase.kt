package dev.drift.data.pricing

import dev.drift.core.ModConstants
import net.fabricmc.loader.api.FabricLoader
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/** Logs island trade items: item name + attributes JSON only. */
object LowballTradeDatabase {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-lowball-db")
    private val dbPath: Path = FabricLoader.getInstance().configDir
        .resolve(ModConstants.MOD_ID)
        .resolve("trade-automation.db")
    private val jdbcUrl = "jdbc:sqlite:${dbPath.toAbsolutePath()}"

    @Volatile
    private var initialized = false

    fun init() {
        if (initialized) return
        TradeAutomationDatabase.init()
        dbPath.parent.toFile().mkdirs()
        connection().use { conn ->
            conn.createStatement().use { st ->
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS lowball_trade_items (
                        item_name TEXT NOT NULL,
                        attributes_json TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }
        initialized = true
        log.info("Lowball trade items table ready")
    }

    fun logTradeItem(details: TradeItemAttributes.ItemDetails) {
        init()
        try {
            connection().use { conn ->
                conn.prepareStatement(
                    """
                    INSERT INTO lowball_trade_items(item_name, attributes_json)
                    VALUES (?, ?)
                    """.trimIndent(),
                ).use { ps ->
                    ps.setString(1, details.displayName)
                    ps.setString(2, details.attributesJson())
                    ps.executeUpdate()
                }
            }
            log.info(
                "Saved trade → {} ({} attrs) | db={}",
                details.displayName,
                details.rows.size,
                dbPath.toAbsolutePath(),
            )
        } catch (e: Exception) {
            log.error("Failed to save trade item", e)
        }
    }

    fun databasePath(): String = dbPath.toAbsolutePath().toString()

    private fun connection(): Connection = DriverManager.getConnection(jdbcUrl)
}
