package dev.drift.boot

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.CommandSyntaxException
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument
import net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.player.KeyboardInput
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket
import net.minecraft.resources.Identifier
import org.slf4j.LoggerFactory
import java.nio.file.Path

/**
 * The loader: Fabric's entry point. It registers every event once and forwards it to the current
 * [DriftModule], which `/drift update` can replace while the game runs.
 *
 * This package and the mixins are the only code that cannot be swapped live, so they stay thin.
 */
object Boot : ClientModInitializer {
    const val MOD_ID = "drift"
    private const val MODULE_CLASS = "dev.drift.DriftModuleImpl"

    val logger = LoggerFactory.getLogger("drift-loader")

    /** Version of the Drift code running now (changes after a live update). */
    @Volatile
    var version: String = "?"
        private set

    @Volatile
    private var module: DriftModule? = null
    private var liveLoader: ModuleClassLoader? = null

    /** The jar Fabric loaded at startup, or null in a dev run (classes folders). */
    val installedJar: Path? by lazy {
        FabricLoader.getInstance().getModContainer(MOD_ID).orElse(null)
            ?.origin?.let { runCatching { it.paths }.getOrNull() }
            ?.firstOrNull { it.fileName.toString().endsWith(".jar") }
    }

    override fun onInitializeClient() {
        version = FabricLoader.getInstance().getModContainer(MOD_ID).map { it.metadata.version.friendlyString }.orElse("?")
        Updater.cleanUpOldDownloads()

        val first = Class.forName(MODULE_CLASS, true, Boot::class.java.classLoader)
            .getDeclaredConstructor().newInstance() as DriftModule
        first.start(version)
        module = first

        ClientTickEvents.END_CLIENT_TICK.register { _ -> forward("tick") { it.onClientTick() } }
        ClientReceiveMessageEvents.ALLOW_GAME.register { message, overlay ->
            forward("chat") { it.onGameMessage(message, overlay) }
            true
        }
        ClientPlayConnectionEvents.JOIN.register { _, _, _ -> Updater.checkOnJoin() }
        HudElementRegistry.attachElementBefore(
            VanillaHudElements.CHAT,
            Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
        ) { graphics, delta -> forward("hud") { it.renderHud(graphics, delta) } }
        registerContainerScreens()
        registerCommands()

        logger.info("Drift {} loaded", version)
    }

    private fun registerContainerScreens() {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            if (screen !is AbstractContainerScreen<*>) return@register
            ScreenEvents.afterExtract(screen).register(
                Identifier.fromNamespaceAndPath(MOD_ID, "container_overlay"),
            ) { _, graphics, _, _, _ -> forward("container overlay") { it.renderContainerScreen(screen, graphics) } }
            ScreenEvents.remove(screen).register(
                Identifier.fromNamespaceAndPath(MOD_ID, "container_removed"),
            ) { forward("container removed") { it.onContainerScreenRemoved(screen) } }
        }
    }

    // Called by the mixins.

    @JvmStatic
    fun onOpenScreen(packet: ClientboundOpenScreenPacket) = forward("open screen") { it.onOpenScreen(packet) }

    @JvmStatic
    fun onContainerSetSlot(packet: ClientboundContainerSetSlotPacket) = forward("set slot") { it.onContainerSetSlot(packet) }

    @JvmStatic
    fun onContainerClose(packet: ClientboundContainerClosePacket) = forward("container close") { it.onContainerClose(packet) }

    @JvmStatic
    fun onKeyboardInput(input: KeyboardInput) = forward("keyboard input") { it.onKeyboardInput(input) }

    private var lastError = 0L

    /** A bug in Drift must never crash the game; log it (at most every 10 s) and go on. */
    private inline fun forward(what: String, action: (DriftModule) -> Unit) {
        val m = module ?: return
        try {
            action(m)
        } catch (e: Throwable) {
            if (e is VirtualMachineError) throw e
            val now = System.currentTimeMillis()
            if (now - lastError > 10_000) {
                lastError = now
                logger.error("Drift failed in {}", what, e)
            }
        }
    }

    /**
     * Replaces the running Drift code with the one in [jar]. Must run on the client thread.
     * Returns null on success, or why it failed (the old code keeps running then).
     */
    fun swapTo(jar: Path, newVersion: String): String? {
        val old = module ?: return "Drift is not running"
        runCatching { old.busyReason() }.getOrNull()?.let { return it }

        // An open Drift screen is old code. Closing it also lets it save before the new code reads the config.
        val mc = Minecraft.getInstance()
        if (mc.gui.screen()?.javaClass?.name?.let(ModuleClassLoader::isModuleClass) == true) mc.gui.setScreen(null)

        val loader = ModuleClassLoader(jar, Boot::class.java.classLoader)
        val next = try {
            (loader.loadClass(MODULE_CLASS).getDeclaredConstructor().newInstance() as DriftModule).also { it.start(newVersion) }
        } catch (e: Throwable) {
            logger.error("Could not start Drift {} from {}", newVersion, jar, e)
            runCatching { loader.close() }
            return e.toString()
        }

        val state = runCatching { old.exportState() }.getOrElse { emptyMap() }
        runCatching { old.stop() }.onFailure { logger.warn("Old Drift code did not stop cleanly", it) }
        module = next
        version = newVersion
        runCatching { next.importState(state) }.onFailure { logger.warn("Could not carry state over", it) }

        liveLoader?.let { runCatching { it.close() } }
        liveLoader = loader
        logger.info("Drift swapped to {} from {}", newVersion, jar)
        return null
    }

    /**
     * `/drift update` lives here because it has to outlive the code it replaces. Every other
     * `/drift ...` is passed to the current module's own command tree, so a live update brings
     * its new commands with it.
     */
    private fun registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                literal(MOD_ID)
                    .executes { passOn(it, MOD_ID) }
                    .then(literal("update")
                        .executes { Updater.update(it.source); 1 }
                        .then(literal("check").executes { Updater.check(it.source, quietIfCurrent = false); 1 }))
                    .then(argument("args", StringArgumentType.greedyString())
                        .suggests { ctx, builder ->
                            // The chat box counts positions from its slash. Ask the module's own tree about
                            // "drift <rest>" and shift its suggestions back to where <rest> starts.
                            val inner = module?.commands() ?: return@suggests builder.buildFuture()
                            val prefix = "$MOD_ID "
                            val line = prefix + builder.remaining
                            val shift = builder.start - prefix.length
                            inner.getCompletionSuggestions(inner.parse(line, ctx.source), line.length).thenApply { found ->
                                val out = builder.createOffset(builder.start)
                                for (s in found.list) {
                                    val b = builder.createOffset(s.range.start + shift)
                                    b.suggest(s.text, s.tooltip)
                                    out.add(b)
                                }
                                out.build()
                            }
                        }
                        .executes { passOn(it, it.input) })
            )
        }
    }

    private fun passOn(ctx: CommandContext<FabricClientCommandSource>, input: String): Int {
        val inner = module?.commands() ?: return 0
        return try {
            inner.execute(input.removePrefix("/"), ctx.source)
        } catch (e: CommandSyntaxException) {
            ctx.source.sendError(Component.literal(e.message ?: "Bad command"))
            0
        } catch (e: Exception) {
            // Not the input: a command may carry something private.
            logger.error("A /drift command failed", e)
            ctx.source.sendError(Component.literal("That command failed: $e"))
            0
        }
    }
}
