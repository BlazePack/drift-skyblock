package dev.drift.command

import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.arguments.StringArgumentType
import dev.drift.config.ConfigManager
import dev.drift.data.ai.LowballConfigureAgent
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.minecraft.network.chat.Component

object LowballConfigureCommands {
    fun attach(parent: LiteralArgumentBuilder<FabricClientCommandSource>) {
        parent.then(
            ClientCommandManager.literal("configure")
                .then(
                    ClientCommandManager.argument("instruction", StringArgumentType.greedyString())
                        .executes { ctx ->
                            val text = StringArgumentType.getString(ctx, "instruction").trim()
                            if (text.isEmpty()) {
                                ctx.source.sendFeedback(
                                    Component.literal(
                                        "§eUsage: §f/drift lowball configure <plain English change>",
                                    ),
                                )
                                return@executes 1
                            }
                            ctx.source.sendFeedback(Component.literal("§7Applying configuration…"))
                            val result = LowballConfigureAgent.apply(text)
                            for (line in result.feedbackLines) {
                                ctx.source.sendFeedback(Component.literal(line))
                            }
                            if (result.saved) ConfigManager.save()
                            1
                        },
                )
                .executes { ctx ->
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§7Natural-language config: §f/drift lowball configure <what to change>",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§8Example: §f/drift lowball configure wait 3 seconds after trade then say offer",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§8Example: §f/drift lowball configure say no you when they ask me to offer first",
                        ),
                    )
                    ctx.source.sendFeedback(
                        Component.literal(
                            "§8Example: §f/drift lowball configure reject minions and use public chat for negotiator",
                        ),
                    )
                    1
                },
        )
    }
}
