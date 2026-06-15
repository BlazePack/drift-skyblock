package dev.drift.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.arguments.StringArgumentType
import dev.drift.config.ConfigManager
import dev.drift.data.pricing.LowballExcludeList
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

object LowballExcludeCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(
            ClientCommandManager.literal("exclude")
                .then(
                    ClientCommandManager.literal("reset").executes { ctx ->
                        LowballExcludeList.resetToDefaults()
                        ConfigManager.save()
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§aExclude list reset to defaults (${LowballExcludeList.terms().size} terms)",
                            ),
                        )
                        1
                    },
                )
                .then(
                    ClientCommandManager.literal("set")
                        .then(
                            ClientCommandManager.argument("items", StringArgumentType.greedyString())
                                .executes { ctx ->
                                    val raw = StringArgumentType.getString(ctx, "items")
                                    val terms = LowballExcludeList.parseTermsInput(raw)
                            if (terms.isEmpty()) {
                                ctx.source.sendFeedback(
                                    Component.literal("§eUsage: §f/drift lowball exclude set minion, dye, slime minion"),
                                )
                                return@executes 1
                            }
                            LowballExcludeList.setTerms(terms)
                            ConfigManager.save()
                            ctx.source.sendFeedback(
                                Component.literal(
                                    "§aExclude list (${terms.size}): §f${terms.joinToString(", ")}",
                                ),
                            )
                            1
                                },
                        ),
                )
                .executes { ctx ->
                    val terms = LowballExcludeList.terms()
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§7Excluded (${terms.size}): §f${terms.joinToString(", ")}",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§7Set: §f/drift lowball exclude set <term, term…>§7 · §freset§7 for minions/dyes defaults",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§8No price or excluded item → public chat: §f${LowballExcludeList.declineLine()}",
                        ),
                    )
                    1
                },
        )
    }
}
