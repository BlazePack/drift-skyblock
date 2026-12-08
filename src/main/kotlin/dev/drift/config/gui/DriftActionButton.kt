package dev.drift.config.gui

import net.minecraft.client.gui.components.Button
import net.minecraft.network.chat.Component

/** 72x20 action button. 26.x made Button abstract, so build the vanilla plain button. */
@Suppress("FunctionName")
fun DriftActionButton(
    x: Int,
    y: Int,
    label: String,
    onPress: () -> Unit,
): Button = Button.builder(Component.literal(label)) { onPress() }
    .bounds(x, y, 72, 20)
    .build()
