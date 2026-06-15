package dev.drift.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.arguments.LongArgumentType
import dev.drift.data.pricing.IslandSessionLogDatabase
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

object LowballSessionLogCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(
            ClientCommandManager.literal("sessions")
                .then(
                    ClientCommandManager.literal("show")
                        .then(
                            ClientCommandManager.argument("id", LongArgumentType.longArg(1))
                                .executes { ctx ->
                                    val id = LongArgumentType.getLong(ctx, "id")
                                    val events = IslandSessionLogDatabase.eventsForSession(id, 40)
                                    ctx.source.sendFeedback(
                                        Component.literal("§7Session #$id — §f${events.size} events (last 40)"),
                                    )
                                    for (e in events) {
                                        ctx.source.sendFeedback(
                                            Component.literal(
                                                "§8${e.kind} §7${e.playerName ?: ""} §f${
                                                    e.payload.entries.take(3).joinToString { "${it.key}=${it.value}" }
                                                }",
                                            ),
                                        )
                                    }
                                    1
                                },
                        ),
                )
                .executes { ctx ->
                    val rows = IslandSessionLogDatabase.recentSessions(8)
                    if (rows.isEmpty()) {
                        ctx.source.sendFeedback(
                            Component.literal("§7No island session logs yet (warp /is with lowball running)."),
                        )
                    } else {
                        ctx.source.sendFeedback(
                            Component.literal("§7Island logs: §f${IslandSessionLogDatabase.databasePath()}"),
                        )
                        for (s in rows) {
                            ctx.source.sendFeedback(
                                Component.literal(
                                    "§f#${s.id} §7${s.eventCount} events · ${s.guestCount} guests · ${s.notes ?: "open"}",
                                ),
                            )
                        }
                        ctx.source.sendFeedback(
                            Component.literal("§8/drift lowball sessions show <id>"),
                        )
                    }
                    1
                },
        )
    }
}
