package dev.drift.command

import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import dev.drift.automation.IslandTradeSessionManager
import dev.drift.automation.LowballTradeTiming
import dev.drift.automation.NegotiatorApiCheck
import dev.drift.config.ConfigManager
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

/** Negotiator opening lines, chat behavior, and runtime status commands. */
object LowballNegotiatorCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(openingCommands())
        parent.then(negotiatorCommands())
    }

    private fun openingCommands(): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommandManager.literal("opening")
            .then(
                ClientCommandManager.literal("offer").executes { ctx ->
                    island().negotiatorOpeningMode = "OFFER"
                    ConfigManager.save()
                    ctx.source.sendFeedback(
                        Component.literal("§aOpening: §foffer §7— first line is §f\"${island().negotiatorOpeningWord}\""),
                    )
                    1
                },
            )
            .then(
                ClientCommandManager.literal("price").executes { ctx ->
                    island().negotiatorOpeningMode = "PRICE_LINE"
                    ConfigManager.save()
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§aOpening: §fprice line §7— §f${island().negotiatorOpeningPriceTemplate}",
                        ),
                    )
                    1
                },
            )
            .then(
                ClientCommandManager.literal("word")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().negotiatorOpeningWord =
                                    StringArgumentType.getString(ctx, "text").trim().ifBlank { "offer" }
                                island().negotiatorOpeningMode = "OFFER"
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aOpening word: §f${island().negotiatorOpeningWord}"),
                                )
                                1
                            },
                    ),
            )
            .then(
                ClientCommandManager.literal("template")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().negotiatorOpeningPriceTemplate =
                                    StringArgumentType.getString(ctx, "text").trim()
                                        .ifBlank { "ill do {price} for the {item}" }
                                island().negotiatorOpeningMode = "PRICE_LINE"
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aPrice template: §f${island().negotiatorOpeningPriceTemplate}"),
                                )
                                1
                            },
                    ),
            )
            .then(
                ClientCommandManager.literal("refuse")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().negotiatorOfferFirstRefusal =
                                    StringArgumentType.getString(ctx, "text").trim().ifBlank { "no you" }
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aOffer-first refusal: §f${island().negotiatorOfferFirstRefusal}"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Offer-first refusal: §f${island().negotiatorOfferFirstRefusal} " +
                                    "§7— §f/drift lowball opening refuse <text>",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("counter")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().negotiatorAskCounterTemplate =
                                    StringArgumentType.getString(ctx, "text").trim()
                                        .ifBlank { "what's your counter" }
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aAsk-counter line: §f${island().negotiatorAskCounterTemplate}"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Ask-counter line: §f${island().negotiatorAskCounterTemplate} " +
                                    "§7— §f/drift lowball opening counter <text>",
                            ),
                        )
                        1
                    },
            )
            .executes { ctx ->
                val cfg = island()
                ctx.source.sendFeedback(
                    Component.literal(
                        "§7Opening §f${cfg.negotiatorOpeningMode} §7| word §f${cfg.negotiatorOpeningWord} " +
                            "| refuse §f${cfg.negotiatorOfferFirstRefusal} | counter §f${cfg.negotiatorAskCounterTemplate}",
                    ),
                )
                ctx.source.sendFeedback(
                    Component.literal("§7Template: §f${cfg.negotiatorOpeningPriceTemplate}"),
                )
                ctx.source.sendFeedback(
                    Component.literal(
                        "§7§fopening offer§7 | §fprice§7 | §fword§7 | §ftemplate§7 | §frefuse§7 | §fcounter",
                    ),
                )
                1
            }

    private fun negotiatorCommands(): LiteralArgumentBuilder<FabricClientCommandSource> =
        ClientCommandManager.literal("negotiator")
            .then(
                ClientCommandManager.literal("settings").executes { ctx ->
                    sendSettingsSummary(ctx.source)
                    1
                },
            )
            .then(
                ClientCommandManager.literal("public")
                    .then(
                        ClientCommandManager.argument("enabled", BoolArgumentType.bool())
                            .executes { ctx ->
                                island().negotiatorUsePublicChat = BoolArgumentType.getBool(ctx, "enabled")
                                ConfigManager.save()
                                val mode = if (island().negotiatorUsePublicChat) "public chat" else "/msg visitor"
                                ctx.source.sendFeedback(Component.literal("§aNegotiator replies: §f$mode"))
                                1
                            },
                    )
                    .executes { ctx ->
                        val on = island().negotiatorUsePublicChat
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Public chat: §f${if (on) "on" else "off"} §7— §f/drift lowball negotiator public true|false",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("timeout")
                    .then(
                        ClientCommandManager.argument("sec", IntegerArgumentType.integer(30, 600))
                            .executes { ctx ->
                                island().negotiateTimeoutSeconds = IntegerArgumentType.getInteger(ctx, "sec")
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aNegotiate timeout: §f${island().negotiateTimeoutSeconds}s"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Negotiate timeout: §f${island().negotiateTimeoutSeconds}s " +
                                    "§7— §f/drift lowball negotiator timeout <sec>",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("idle")
                    .then(
                        ClientCommandManager.argument("sec", IntegerArgumentType.integer(10, 600))
                            .executes { ctx ->
                                island().negotiatorIdleKickMs =
                                    IntegerArgumentType.getInteger(ctx, "sec") * 1000L
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal(
                                        "§aNo-counter idle kick: §f${island().negotiatorIdleKickMs / 1000L}s",
                                    ),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Idle kick (no counter): §f${island().negotiatorIdleKickMs / 1000L}s " +
                                    "§7— §f/drift lowball negotiator idle <sec>",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("cooldown")
                    .then(
                        ClientCommandManager.argument("ms", IntegerArgumentType.integer(0, 30_000))
                            .executes { ctx ->
                                island().negotiatorReplyCooldownMs =
                                    IntegerArgumentType.getInteger(ctx, "ms").toLong()
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aReply cooldown: §f${island().negotiatorReplyCooldownMs}ms"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Reply cooldown: §f${island().negotiatorReplyCooldownMs}ms " +
                                    "§7— §f/drift lowball negotiator cooldown <ms>",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("queue")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().queueHoldMessage =
                                    StringArgumentType.getString(ctx, "text").trim()
                                        .ifBlank { "one sec, finishing with someone else — you're next" }
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aQueue hold message: §f${island().queueHoldMessage}"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Queue hold: §f${island().queueHoldMessage} §7— §f/drift lowball negotiator queue <text>",
                            ),
                        )
                        1
                    },
            )
            .then(
                ClientCommandManager.literal("nudge")
                    .then(
                        ClientCommandManager.argument("text", StringArgumentType.greedyString())
                            .executes { ctx ->
                                island().tradeRequestNudgeTemplate =
                                    StringArgumentType.getString(ctx, "text").trim().ifBlank { "trade me" }
                                ConfigManager.save()
                                ctx.source.sendFeedback(
                                    Component.literal("§aTrade nudge: §f${island().tradeRequestNudgeTemplate}"),
                                )
                                1
                            },
                    )
                    .executes { ctx ->
                        ctx.source.sendFeedback(
                            Component.literal(
                                "§7Trade nudge: §f${island().tradeRequestNudgeTemplate} " +
                                    "§7— §f/drift lowball negotiator nudge <text>",
                            ),
                        )
                        1
                    },
            )
            .executes { ctx ->
                val api = NegotiatorApiCheck.statusLine()
                val activeS = IslandTradeSessionManager.activeSession
                val active = activeS?.playerName ?: "—"
                val phase = activeS?.phase?.name ?: "—"
                val queued = IslandTradeSessionManager.queuedCount()
                ctx.source.sendFeedback(
                    Component.literal(
                        "§9Negotiator §7| $api §7| active §f$active §7(§f$phase§7) | queued §f$queued",
                    ),
                )
                activeS?.let {
                    ctx.source.sendFeedback(
                        Component.literal("§8• §7${IslandTradeSessionManager.sessionSummary(it)}"),
                    )
                }
                IslandTradeSessionManager.queuedSessions().forEach { q ->
                    ctx.source.sendFeedback(
                        Component.literal("§8• §7${IslandTradeSessionManager.sessionSummary(q)}"),
                    )
                }
                ctx.source.sendFeedback(
                    Component.literal("§7All settings: §f/drift lowball negotiator settings"),
                )
                ctx.source.sendFeedback(
                    Component.literal(
                        "§7Configure in plain English: §f/drift lowball configure <instruction>",
                    ),
                )
                1
            }

    private fun sendSettingsSummary(source: FabricClientCommandSource) {
        val cfg = island()
        source.sendFeedback(Component.literal("§9Negotiator settings"))
        source.sendFeedback(
            Component.literal(
                "§7Opening: §f${cfg.negotiatorOpeningMode} §7word §f${cfg.negotiatorOpeningWord} " +
                    "§7refuse §f${cfg.negotiatorOfferFirstRefusal} §7counter §f${cfg.negotiatorAskCounterTemplate}",
            ),
        )
        source.sendFeedback(Component.literal("§7Price template: §f${cfg.negotiatorOpeningPriceTemplate}"))
        source.sendFeedback(
            Component.literal(
                "§7Timing: post-close §f${cfg.postCloseChatDelayMs / 1000L}s §7hold §f${cfg.pricingHoldDelayMs / 1000L}s" +
                    "§7/§f${cfg.pricingHoldRepeatMs / 1000L}s §7ping §f${cfg.chatPingDelayMs / 1000L}s " +
                    "§7timeout §f${cfg.negotiateTimeoutSeconds}s §7idle §f${cfg.negotiatorIdleKickMs / 1000L}s",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Trade open: §f${LowballTradeTiming.formatTimeTable()} §7| bundle §f${cfg.bundleDiscountPerExtraItem}%/item",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Chat: §f${if (cfg.negotiatorUsePublicChat) "public" else "/msg"} §7cooldown §f${cfg.negotiatorReplyCooldownMs}ms",
            ),
        )
        source.sendFeedback(Component.literal("§7Queue hold: §f${cfg.queueHoldMessage}"))
        source.sendFeedback(
            Component.literal(
                "§7Pricing hold: §f${cfg.pricingHoldMessages.joinToString(" §8| §f")}",
            ),
        )
        source.sendFeedback(Component.literal("§7Trade nudge: §f${cfg.tradeRequestNudgeTemplate}"))
        source.sendFeedback(
            Component.literal(
                "§7Trade mode: §f${cfg.tradeMode.uppercase()} §7| auto-accept §f${cfg.autoAcceptTrade} " +
                    "§7| accept delay §f${cfg.acceptDelayAfterCoinsMs / 1000L}s",
            ),
        )
        source.sendFeedback(
            Component.literal(
                "§7Change via §f/drift lowball opening§7, §fchat§7, §ftime§7, §fbundle§7, §faccept §7or §fconfigure <English>",
            ),
        )
    }

    private fun island() = ConfigManager.config.islandLowball
}
