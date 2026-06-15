package dev.drift.core

import dev.drift.config.ModConfigFile
import dev.drift.config.ConfigManager
import dev.drift.core.feature.GameplayFeature
import dev.drift.core.feature.ModFeature
import dev.drift.core.feature.UiFeature
import dev.drift.hypixel.SkyBlockDetector
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

/**
 * Central registry for all features. Add or remove features in [DriftMod.registerFeatures] only.
 */
object FeatureRegistry {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-features")
    private val features = linkedMapOf<String, ModFeature>()
    private val enabled = linkedSetOf<String>()
    private var hudHookRegistered = false
    private var tickHookRegistered = false

    fun register(vararg featureList: ModFeature) {
        for (feature in featureList) {
            require(feature.id !in features) { "Duplicate feature id: ${feature.id}" }
            features[feature.id] = feature
            val default = ModConfigFile().features.getOrDefault(feature.id, true)
            ConfigManager.ensureFeatureRegistered(feature.id, default)
        }
    }

    fun initEnabledFeatures() {
        registerGlobalHooks()
        for (feature in features.values) {
            refreshFeature(feature)
        }
    }

    fun setEnabled(featureId: String, enabled: Boolean) {
        val feature = features[featureId] ?: return
        ConfigManager.config.features[featureId] = enabled
        ConfigManager.save()
        refreshFeature(feature)
    }

    fun isFeatureEnabled(featureId: String): Boolean = featureId in enabled

    fun allFeatures(): List<ModFeature> = features.values.toList()

    fun shutdown() {
        for (id in enabled.toList()) {
            features[id]?.onDisable()
        }
        enabled.clear()
    }

    private fun refreshFeature(feature: ModFeature) {
        val wantEnabled = feature.isEnabled()
        val isEnabled = feature.id in enabled

        when {
            wantEnabled && !isEnabled -> {
                feature.onEnable()
                enabled.add(feature.id)
                log.info("Enabled feature: ${feature.id}")
            }
            !wantEnabled && isEnabled -> {
                feature.onDisable()
                enabled.remove(feature.id)
                log.info("Disabled feature: ${feature.id}")
            }
        }
    }

    private fun registerGlobalHooks() {
        if (!hudHookRegistered) {
            hudHookRegistered = true
            HudRenderCallback.EVENT.register { drawContext, tickCounter ->
                if (!SkyBlockDetector.shouldRunFeatures()) return@register
                val window = Minecraft.getInstance().window
                val context = dev.drift.core.feature.HudRenderContext(
                    drawContext,
                    tickCounter.getGameTimeDeltaPartialTick(false),
                    window.guiScaledWidth,
                    window.guiScaledHeight,
                )
                for (feature in features.values) {
                    if (feature is UiFeature && feature.id in enabled) {
                        feature.onHudRender(context)
                    }
                }
            }
        }

        if (!tickHookRegistered) {
            tickHookRegistered = true
            ClientTickEvents.END_CLIENT_TICK.register {
                SkyBlockDetector.update()
                if (!SkyBlockDetector.shouldRunFeatures()) return@register
                for (feature in features.values) {
                    if (feature is GameplayFeature && feature.id in enabled) {
                        feature.onClientTick()
                    }
                }
            }
        }
    }
}
