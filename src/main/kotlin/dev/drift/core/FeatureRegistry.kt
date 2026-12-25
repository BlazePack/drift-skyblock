package dev.drift.core

import dev.drift.config.ModConfigFile
import dev.drift.config.ConfigManager
import dev.drift.core.feature.GameplayFeature
import dev.drift.core.feature.HudRenderContext
import dev.drift.core.feature.ModFeature
import dev.drift.core.feature.UiFeature
import dev.drift.hypixel.SkyBlockDetector
import org.slf4j.LoggerFactory

/**
 * Central registry for all features. Add or remove features in [dev.drift.DriftModuleImpl.start] only.
 */
object FeatureRegistry {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-features")
    private val features = linkedMapOf<String, ModFeature>()
    private val enabled = linkedSetOf<String>()

    fun register(vararg featureList: ModFeature) {
        for (feature in featureList) {
            require(feature.id !in features) { "Duplicate feature id: ${feature.id}" }
            features[feature.id] = feature
            val default = ModConfigFile().features.getOrDefault(feature.id, true)
            ConfigManager.ensureFeatureRegistered(feature.id, default)
        }
    }

    fun initEnabledFeatures() {
        for (feature in features.values) {
            refreshFeature(feature)
        }
    }

    fun isFeatureEnabled(featureId: String): Boolean = featureId in enabled

    fun allFeatures(): List<ModFeature> = features.values.toList()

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

    fun renderHud(context: HudRenderContext) {
        for (feature in features.values) {
            if (feature is UiFeature && feature.id in enabled) feature.onHudRender(context)
        }
    }

    fun tick() {
        SkyBlockDetector.update()
        if (!SkyBlockDetector.shouldRunFeatures()) return
        for (feature in features.values) {
            if (feature is GameplayFeature && feature.id in enabled) feature.onClientTick()
        }
    }
}
