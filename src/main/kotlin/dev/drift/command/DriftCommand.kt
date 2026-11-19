package dev.drift.command

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import dev.drift.config.ConfigManager
import dev.drift.config.gui.ConfigScreen
import dev.drift.automation.LowballAdvertMessages
import dev.drift.automation.LowballStartLoop
import dev.drift.automation.LowballTradeTiming
import dev.drift.core.FeatureRegistry
import dev.drift.core.ModConstants
import dev.drift.hypixel.SkyBlockDetector
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

object DriftCommand {
    fun register() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            registerCommands(dispatcher)
        }
    }

    private fun registerCommands(dispatcher: CommandDispatcher<FabricClientCommandSource>) {
        dispatcher.register(
            ClientCommandManager.literal(ModConstants.MOD_ID)
                .executes {
                    sendCommandHelp(it.source)
                    1
                }
                .then(
                    ClientCommandManager.literal("help").executes {
                        sendCommandHelp(it.source)
                        1
                    },
                )
                .then(
                    ClientCommandManager.literal("features").executes {
                        sendFeatureList(it.source)
                        1
                    },
                )
                .then(
                    ClientCommandManager.literal("config").executes {
                        val client = Minecraft.getInstance()
                        client.execute {
                            client.setScreen(ConfigScreen(client.screen))
                        }
                        it.source.sendFeedback(
                            Component.literal("§bOpened the config! §7(use §f/drift help§7 for commands)"),
                        )
                        1
                    },
                )
                .then(lowballCommands())
        )
    }

    private fun lowballCommands(): LiteralArgumentBuilder<FabricClientCommandSource> {
        val root = ClientCommandManager.literal("lowball")
                .then(
                    ClientCommandManager.literal("start").executes { ctx ->
                                LowballStartLoop.start()
                                ctx.source.sendFeedback(
                                    Component.literal(
                                        "§aLowball started §7— §f/hub §7→ Hub Selector → §fHub 1",
                                    ),
                                )
                                1
                            },
                        )
                        .then(
                            ClientCommandManager.literal("stop").executes { ctx ->
                                LowballStartLoop.stop()
                                ctx.source.sendFeedback(Component.literal("§eLowball stopped."))
                                1
                            },
                        )
                        .then(
                            ClientCommandManager.literal("msg")
                                .then(
                                    ClientCommandManager.argument("text", StringArgumentType.greedyString())
                                        .executes { ctx ->
                                            val raw = StringArgumentType.getString(ctx, "text")
                                            LowballAdvertMessages.setRawMessage(raw)
                                            val count = LowballAdvertMessages.templateCount()
                                            ctx.source.sendFeedback(
                                                Component.literal(
                                                    "§aSaved lowball message §7($count part(s), use §f{purse}§7)",
                                                ),
                                            )
                                            1
                                        },
                                )
                                .executes {
                                    it.source.sendFeedback(
                                        Component.literal("§eUsage: §f/drift lowball msg <text>§7 — separate with §f;"),
                                    )
                                    1
                                },
                        )
                        .then(
                            ClientCommandManager.literal("guests")
                                .then(
                                    ClientCommandManager.argument(
                                        "count",
                                        IntegerArgumentType.integer(1, 3),
                                    ).executes { ctx ->
                                        val count = IntegerArgumentType.getInteger(ctx, "count")
                                        ConfigManager.config.islandLowball.targetVisitorCount = count
                                        ConfigManager.save()
                                        val cmd = ConfigManager.config.islandLowball.islandWarpCommand
                                        ctx.source.sendFeedback(
                                            Component.literal(
                                                "§aGuest target: §f$count§7 — runs §f$cmd§7 when reached",
                                            ),
                                        )
                                        1
                                    },
                                )
                                .executes { ctx ->
                                    val count = ConfigManager.config.islandLowball.targetVisitorCount
                                    val cmd = ConfigManager.config.islandLowball.islandWarpCommand
                                    ctx.source.sendFeedback(
                                        Component.literal(
                                            "§7Guest target: §f$count§7 (warp: §f$cmd§7) — §f/drift lowball guests <1-10>",
                                        ),
                                    )
                                    1
                                },
                        )
                        .then(
                            ClientCommandManager.literal("anchorprice")
                                .then(
                                    ClientCommandManager.argument(
                                        "rank",
                                        IntegerArgumentType.integer(1, 10),
                                    ).executes { ctx ->
                                        val rank = IntegerArgumentType.getInteger(ctx, "rank")
                                        ConfigManager.config.lowball.anchorPriceRank = rank
                                        ConfigManager.save()
                                        val ord = when (rank) {
                                            1 -> "1st"
                                            2 -> "2nd"
                                            3 -> "3rd"
                                            else -> "${rank}th"
                                        }
                                        ctx.source.sendFeedback(
                                            Component.literal(
                                                "§aAnchor = §f$ord§a lowest price among 10 similar sold comps",
                                            ),
                                        )
                                        1
                                    },
                                )
                                .executes { ctx ->
                                    val rank = ConfigManager.config.lowball.anchorPriceRank
                                    val ord = when (rank) {
                                        1 -> "1st"
                                        2 -> "2nd"
                                        3 -> "3rd"
                                        else -> "${rank}th"
                                    }
                                    ctx.source.sendFeedback(
                                        Component.literal(
                                            "§7Anchor price rank: §f$ord§7 lowest of 10 similar — §f/drift lowball anchorprice <1-10>",
                                        ),
                                    )
                                    1
                                },
                        )
                        .then(
                            ClientCommandManager.literal("status").executes { ctx ->
                                val running = LowballStartLoop.isRunning()
                                ctx.source.sendFeedback(
                                    Component.literal(
                                        "§9Lowball §7| §${if (running) "a" else "c"}${if (running) "running" else "stopped"} " +
                                            "§7| §f${LowballStartLoop.phase.label} §7| §8${LowballStartLoop.statusMessage}",
                                    ),
                                )
                                1
                            },
                        )
                        .executes {
                            it.source.sendFeedback(
                                Component.literal(
                                    "§eLowball: §fstart§7, §fstop§7, §fstatus§7, §fmsg§7, §fguests§7, §fanchorprice",
                                ),
                            )
                            1
                        }
        LowballOfferCommands.attach(root)
        LowballBoundsCommands.attach(root)
        LowballExcludeCommands.attach(root)
        LowballConfigureCommands.attach(root)
        LowballNegotiatorCommands.attach(root)
        LowballSessionLogCommands.attach(root)
        return root
    }

    private fun sendCommandHelp(source: FabricClientCommandSource) {
        source.sendFeedback(Component.literal("§9${ModConstants.MOD_NAME} §7v${ModConstants.VERSION}"))
        val world = when {
            SkyBlockDetector.inSkyBlock -> "§aSkyBlock"
            SkyBlockDetector.inSingleplayer -> "§7Singleplayer"
            SkyBlockDetector.onHypixel -> "§eHypixel"
            else -> "§7Multiplayer"
        }
        source.sendFeedback(Component.literal("§7World: $world"))
        source.sendFeedback(Component.literal("§9Commands:"))
        source.sendFeedback(Component.literal(" §7/drift §8— this help"))
        source.sendFeedback(Component.literal(" §7/drift features §8— list features"))
        source.sendFeedback(Component.literal(" §7/drift config §8— open configuration menu"))
        source.sendFeedback(Component.literal(" §7/drift lowball start §8— hub → path → adverts"))
        source.sendFeedback(Component.literal(" §7/drift lowball stop §8— cancel lowball"))
        source.sendFeedback(Component.literal(" §7/drift lowball msg <text> §8— §f{purse}§7, §f;§7 for multiple"))
        source.sendFeedback(Component.literal(" §7/drift lowball guests [n] §8— §f/is§7 after §fn§7 visitors (default 2)"))
        source.sendFeedback(Component.literal(" §7/drift lowball status §8— current step"))
        source.sendFeedback(Component.literal(" §7/drift lowball configure <English> §8— change negotiator, timing, excludes"))
        source.sendFeedback(Component.literal(" §7/drift lowball negotiator settings §8— all negotiator config"))
        source.sendFeedback(Component.literal(" §7/drift lowball opening §8— offer | price | word | template | refuse | counter"))
        source.sendFeedback(Component.literal(" §7/drift lowball negotiator §8— status | public | timeout | idle | queue | nudge"))
        source.sendFeedback(Component.literal(" §7/drift lowball chat delay/hold/ping/timeout/idle §8— island agent timing"))
        source.sendFeedback(Component.literal(" §7/drift lowball mode test/live §8— test = coins only, cancel & stop (default)"))
        source.sendFeedback(Component.literal(" §7/drift lowball accept true/false §8— auto-click accept after coins (LIVE mode)"))
        source.sendFeedback(Component.literal(" §7/drift lowball time / bundle §8— trade open timing & bundle discount"))
    }

    private fun sendFeatureList(source: FabricClientCommandSource) {
        source.sendFeedback(Component.literal("§eFeatures:"))
        val features = FeatureRegistry.allFeatures()
        if (features.isEmpty()) {
            source.sendFeedback(Component.literal(" §7(none registered)"))
            return
        }
        for (feature in features) {
            val on = FeatureRegistry.isFeatureEnabled(feature.id)
            source.sendFeedback(
                Component.literal(
                    " §7- §f${feature.displayName} §8(${feature.id}) §7→ §${if (on) "a" else "c"}${if (on) "on" else "off"}",
                ),
            )
        }
    }
}
