package dev.drift.core

import java.util.Properties

/**
 * Mod identity loaded from [mod.properties] at the jar root.
 * To rename the mod, edit [mod.properties] only (and rename `assets/<id>/` to match the new id).
 */
object ModConstants {
    private val props: Properties = Properties().apply {
        ModConstants::class.java.getResourceAsStream("/mod.properties")
            ?.use { load(it) }
            ?: error("mod.properties missing from mod jar")
    }

    val MOD_ID: String = props.getProperty("id")
    val MOD_NAME: String = props.getProperty("name")
    val DESCRIPTION: String = props.getProperty("description")
    val VERSION: String = props.getProperty("version")
}
