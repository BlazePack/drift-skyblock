package dev.drift.automation

import net.minecraft.network.chat.ClickEvent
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

    fun stripColors(text: String): String =
        text.replace(Regex("§."), "")

    fun findRunCommand(message: Component): String? {
        var command: String? = null
        message.visit({ style, _ ->
            val event = style.clickEvent
            if (event is ClickEvent.RunCommand) {
                command = event.command
            }
            java.util.Optional.empty<Component>()
        }, Style.EMPTY)
        return command
    }
}
