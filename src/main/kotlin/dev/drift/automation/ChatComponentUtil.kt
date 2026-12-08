package dev.drift.automation

import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style

object ChatComponentUtil {
    fun plainText(message: Component): String {
        val sb = StringBuilder()
        message.visit({ style, text ->
            sb.append(text)
            java.util.Optional.empty<Component>()
        }, Style.EMPTY)
        return sb.toString()
    }
}
