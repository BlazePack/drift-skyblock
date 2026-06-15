package dev.drift.config.gui

import net.minecraft.client.gui.components.Button
import net.minecraft.network.chat.Component

class DriftActionButton(
    x: Int,
    y: Int,
    label: String,
    onPress: () -> Unit,
) : Button(
    x,
    y,
    72,
    20,
    Component.literal(label),
    { onPress() },
    Button.DEFAULT_NARRATION,
)
