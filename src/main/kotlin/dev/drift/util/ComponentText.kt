package dev.drift.util

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import java.util.Optional

fun Component.plainText(): String {
    val out = StringBuilder()
    visit(
        { _, text ->
            out.append(text)
            Optional.empty<Component>()
        },
        Style.EMPTY,
    )
    return out.toString()
}
