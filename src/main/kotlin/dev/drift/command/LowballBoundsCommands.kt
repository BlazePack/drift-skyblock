package dev.drift.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.arguments.StringArgumentType
import dev.drift.config.ConfigManager
import dev.drift.data.pricing.OfferValueBounds
import dev.drift.util.CoinFormat
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

object LowballBoundsCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(
            ClientCommandManager.literal("bounds")
                .then(
                    ClientCommandManager.literal("set-min")
                        .then(
                            ClientCommandManager.argument("amount", StringArgumentType.word())
                                .executes { ctx -> setBound(ctx.source, StringArgumentType.getString(ctx, "amount")) {
                                    ConfigManager.config.lowball.minAcceptAnchorCoins = it
                                } },
                        ),
                )
                .then(
                    ClientCommandManager.literal("set-max")
                        .then(
                            ClientCommandManager.argument("amount", StringArgumentType.word())
                                .executes { ctx -> setBound(ctx.source, StringArgumentType.getString(ctx, "amount")) {
                                    ConfigManager.config.lowball.maxPayCoins = it
                                } },
                        ),
                )
                .then(
                    ClientCommandManager.argument("min", StringArgumentType.word())
                        .then(
                            ClientCommandManager.argument("max", StringArgumentType.word())
                                .executes { ctx ->
                                    val minRaw = StringArgumentType.getString(ctx, "min")
                                    val maxRaw = StringArgumentType.getString(ctx, "max")
                                    val min = parseAmount(minRaw)
                                        ?: return@executes fail(ctx.source, "Invalid min: $minRaw")
                                    val max = parseAmount(maxRaw)
                                        ?: return@executes fail(ctx.source, "Invalid max: $maxRaw")
                                    if (max < min) {
                                        return@executes fail(ctx.source, "Max must be ≥ min")
                                    }
                                    ConfigManager.config.lowball.minAcceptAnchorCoins = min
                                    ConfigManager.config.lowball.maxPayCoins = max
                                    ConfigManager.save()
                                    ctx.source.sendFeedback(
                                        Component.literal(
                                            "§aAccept range: anchor §f${OfferValueBounds.formatRange()} " +
                                                "§7(decline below min, cap offers at max)",
                                        ),
                                    )
                                    1
                                },
                        ),
                )
                .executes { ctx ->
                    val lb = ConfigManager.config.lowball
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§7Accept range: §f${OfferValueBounds.formatRange()} " +
                                "§7— §f/drift lowball bounds <min> <max>§7 e.g. §f10m 1b",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§7Or §f/drift lowball bounds set-min 10m§7 / §fset-max 1b§7 · §80 = off",
                        ),
                    )
                    if (lb.minAcceptAnchorCoins > 0L || lb.maxPayCoins > 0L) {
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§8Below min → auto decline in chat · Above max → offers capped at max pay",
                            ),
                        )
                    }
                    1
                },
        )
    }

    private fun setBound(source: FabricClientCommandSource, raw: String, setter: (Long) -> Unit): Int {
        val coins = parseAmount(raw) ?: return fail(source, "Invalid amount: $raw")
        setter(coins)
        ConfigManager.save()
        source.sendFeedback(Component.literal("§aAccept range: §f${OfferValueBounds.formatRange()}"))
        return 1
    }

    private fun parseAmount(raw: String): Long? {
        if (raw.equals("off", ignoreCase = true) || raw == "0") return 0L
        val v = CoinFormat.parse(raw) ?: return null
        return v.toLong().coerceAtLeast(0L)
    }

    private fun fail(source: FabricClientCommandSource, msg: String): Int {
        source.sendFeedback(Component.literal("§c$msg"))
        return 0
    }
}
