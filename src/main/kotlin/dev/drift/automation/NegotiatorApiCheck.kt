package dev.drift.automation

import dev.drift.config.ConfigManager

/** One-line status of the negotiator backend (playbook only vs playbook + LLM), for `/drift` status output. */
object NegotiatorApiCheck {
    fun statusLine(): String {
        val cfg = ConfigManager.config.aiPricing
        return when {
            !cfg.enabled -> "§7playbook (AI off)"
            cfg.apiKey.isBlank() -> "§eplaybook only §7(AI on, no key)"
            else -> "§aAI + playbook §7(${cfg.negotiatorModel})"
        }
    }
}
