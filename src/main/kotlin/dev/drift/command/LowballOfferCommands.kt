package dev.drift.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.arguments.DoubleArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import dev.drift.config.ConfigManager
import dev.drift.util.CoinFormat
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

object LowballOfferCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(
            ClientCommandManager.literal("offer")
                .then(
                    ClientCommandManager.literal("first")
                        .then(minMaxPercent("min", ::setFirstMin))
                        .then(minMaxPercent("max", ::setFirstMax)),
                )
                .then(
                    ClientCommandManager.literal("max")
                        .then(minMaxPercent("min", ::setMaxMin))
                        .then(minMaxPercent("max", ::setMaxMax)),
                )
                .then(
                    ClientCommandManager.literal("price")
                        .then(priceBound("low", ::setPriceLow))
                        .then(priceBound("high", ::setPriceHigh)),
                )
                .then(
                    ClientCommandManager.literal("selltime")
                        .then(sellHours("fast", ::setSellFast))
                        .then(sellHours("slow", ::setSellSlow)),
                )
                .executes { ctx ->
                    sendSummary(ctx.source)
                    1
                },
        )
    }

    private fun minMaxPercent(
        label: String,
        setter: (Int) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommandManager.literal(label)
            .then(
                ClientCommandManager.argument("percent", IntegerArgumentType.integer(40, 99))
                    .executes { ctx ->
                        val pct = IntegerArgumentType.getInteger(ctx, "percent")
                        setter(pct)
                        ConfigManager.save()
                        ctx.source.sendFeedback(Component.literal("§aOffer §7$label percent → §f$pct%"))
                        1
                    },
            )

    private fun priceBound(
        label: String,
        setter: (Long) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommandManager.literal(label)
            .then(
                ClientCommandManager.argument("amount", StringArgumentType.word())
                    .executes { ctx ->
                        val raw = StringArgumentType.getString(ctx, "amount")
                        val coins = CoinFormat.parse(raw)
                            ?: return@executes fail(ctx.source, "Invalid amount: $raw (use 2m, 50m, etc.)")
                        setter(coins.toLong().coerceAtLeast(1L))
                        ConfigManager.save()
                        ctx.source.sendFeedback(
                            Component.literal("§aPrice anchor $label → §f${CoinFormat.formatPlain(coins)}"),
                        )
                        1
                    },
            )

    private fun sellHours(
        label: String,
        setter: (Double) -> Unit,
    ): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommandManager.literal(label)
            .then(
                ClientCommandManager.argument("hours", DoubleArgumentType.doubleArg(0.5, 720.0))
                    .executes { ctx ->
                        val hours = DoubleArgumentType.getDouble(ctx, "hours")
                        setter(hours)
                        ConfigManager.save()
                        ctx.source.sendFeedback(
                            Component.literal("§aSell time $label → §f${hours}h on AH"),
                        )
                        1
                    },
            )

    private fun setFirstMin(v: Int) {
        ConfigManager.config.lowball.firstOfferPercentMin = v
    }

    private fun setFirstMax(v: Int) {
        ConfigManager.config.lowball.firstOfferPercentMax = v
    }

    private fun setMaxMin(v: Int) {
        ConfigManager.config.lowball.maxOfferPercentMin = v
    }

    private fun setMaxMax(v: Int) {
        ConfigManager.config.lowball.maxOfferPercentMax = v
    }

    private fun setPriceLow(v: Long) {
        ConfigManager.config.lowball.priceAnchorLowCoins = v
    }

    private fun setPriceHigh(v: Long) {
        ConfigManager.config.lowball.priceAnchorHighCoins = v
    }

    private fun setSellFast(v: Double) {
        ConfigManager.config.lowball.sellTimeFastHours = v
    }

    private fun setSellSlow(v: Double) {
        ConfigManager.config.lowball.sellTimeSlowHours = v
    }

    private fun fail(source: FabricClientCommandSource, msg: String): Int {
        source.sendFeedback(Component.literal("§c$msg"))
        return 0
    }

    fun sendSummary(source: FabricClientCommandSource) {
        val lb = ConfigManager.config.lowball
        source.sendFeedback(Component.literal("§9Dynamic offer settings"))
        source.sendFeedback(
            Component.literal(
                "§7First offer: §f${lb.firstOfferPercentMin}–${lb.firstOfferPercentMax}% §8" +
                    "§7/drift lowball offer first min|max <40-99>",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Max offer: §f${lb.maxOfferPercentMin}–${lb.maxOfferPercentMax}% §8" +
                    "§7/drift lowball offer max min|max <40-99>",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Price anchors: §f${CoinFormat.formatPlain(lb.priceAnchorLowCoins.toDouble())} " +
                    "§7– §f${CoinFormat.formatPlain(lb.priceAnchorHighCoins.toDouble())} §8" +
                    "§7/drift lowball offer price low|high <amount>",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Sell time: §ffast ≤${lb.sellTimeFastHours}h §7slow ≥${lb.sellTimeSlowHours}h §8" +
                    "§7/drift lowball offer selltime fast|slow <hours>",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§8Cheaper + slower sell → higher % · Expensive + fast sell → lower %",
            ),
        )
    }
}
