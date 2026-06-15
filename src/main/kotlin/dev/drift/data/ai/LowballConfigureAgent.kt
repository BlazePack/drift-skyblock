package dev.drift.data.ai

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.drift.config.ConfigManager
import dev.drift.config.IslandLowballSettings
import dev.drift.util.HttpFetch
import org.slf4j.LoggerFactory

/**
 * Parses `/drift lowball configure <text>` into config + exclude + negotiator updates.
 * Works with AI when apiKey is set; always tries local heuristics as fallback.
 */
object LowballConfigureAgent {
    private val log = LoggerFactory.getLogger("drift-configure")

    data class Result(
        val feedbackLines: List<String>,
        val saved: Boolean,
    )

    fun apply(instruction: String): Result {
        val trimmed = instruction.trim()
        if (trimmed.isEmpty()) {
            return Result(listOf("§eEmpty instruction"), false)
        }
        val heuristic = applyHeuristic(trimmed)
        if (heuristic.saved) return heuristic
        val ai = tryAiParse(trimmed)
        if (ai != null) return ai
        return heuristic
    }

    private fun tryAiParse(instruction: String): Result? {
        val cfg = ConfigManager.config.aiPricing
        if (!cfg.enabled || cfg.apiKey.isBlank()) return null
        val url = cfg.apiBaseUrl.trimEnd('/') + "/chat/completions"
        val messages = JsonArray()
        messages.add(JsonObject().apply {
            addProperty("role", "system")
            addProperty(
                "content",
                "You configure a Hypixel SkyBlock island lowball / negotiator mod. Return JSON only.\n" +
                    "Map user intent to fields:\n" +
                    "- add_exclude_terms / remove_exclude_terms (item name fragments)\n" +
                    "- lowball_percent, max_negotiate_percent (ints)\n" +
                    "- no_price_decline_line (public decline when no price)\n" +
                    "- opening_mode: OFFER or PRICE_LINE\n" +
                    "- opening_word (first line when OFFER, e.g. \"offer\")\n" +
                    "- opening_price_template (use {price} and {item}, e.g. ill do {price} for the {item})\n" +
                    "- offer_first_refusal (when visitor says you offer first, default \"no you\")\n" +
                    "- ask_counter_template (when they reject, ask for counter)\n" +
                    "- post_close_delay_sec (seconds after trade closes before first chat)\n" +
                    "- chat_ping_sec (seconds before ping if no reply)\n" +
                    "- negotiate_timeout_sec (max negotiation length)\n" +
                    "- idle_kick_sec (wait after asking counter with no reply)\n" +
                    "- negotiator_public_chat (true=public island chat, false=/msg visitor)\n" +
                    "- negotiator_reply_cooldown_ms\n" +
                    "- queue_hold_message (msg to queued visitors)\n" +
                    "- trade_nudge_template (ask visitor to send trade)\n" +
                    "- auto_accept_trade\n" +
                    "- bundle_discount_per_item (percent off per extra item in bundle)\n" +
                    "- negotiator_note (freeform tone/behavior appended to negotiator prompt)\n" +
                    "feedback = 1-4 short lines for the player starting with §a/§e/§7.",
            )
        })
        messages.add(JsonObject().apply {
            addProperty("role", "user")
            addProperty("content", instruction)
        })
        val root = JsonObject().apply {
            addProperty("model", cfg.negotiatorModel)
            add("messages", messages)
            addProperty("temperature", 0.2)
            add("response_format", configureResponseFormat())
        }
        val body = HttpFetch.post(
            url,
            root.toString(),
            mapOf("Authorization" to "Bearer ${cfg.apiKey}"),
            timeoutSeconds = 45,
        ) ?: return Result(
            listOf(
                "§eConfigure AI request failed §7(API error — check latest.log for HTTP details)",
                "§7Use commands instead: §f/drift lowball opening offer §7or §fnegotiator settings",
            ),
            false,
        )
        return try {
            val content = JsonParser.parseString(body).asJsonObject
                .getAsJsonArray("choices")?.get(0)?.asJsonObject
                ?.getAsJsonObject("message")?.get("content")?.asString ?: return null
            applyJson(JsonParser.parseString(content).asJsonObject)
        } catch (e: Exception) {
            log.warn("Configure AI parse failed", e)
            null
        }
    }

    private fun applyJson(json: JsonObject): Result {
        val feedback = mutableListOf<String>()
        json.getAsJsonArray("feedback")?.forEach { el ->
            feedback += el.asString
        }
        var changed = false
        val lb = ConfigManager.config.lowball
        val island = ConfigManager.config.islandLowball

        json.getAsJsonArray("add_exclude_terms")?.forEach { el ->
            val term = el.asString.trim().lowercase()
            if (term.isNotEmpty() && term !in lb.excludedItemTerms.map { it.lowercase() }) {
                lb.excludedItemTerms.add(term)
                changed = true
                feedback += "§aAdded exclude: §f$term"
            }
        }
        json.getAsJsonArray("remove_exclude_terms")?.forEach { el ->
            val term = el.asString.trim().lowercase()
            if (lb.excludedItemTerms.removeIf { it.equals(term, ignoreCase = true) }) {
                changed = true
                feedback += "§aRemoved exclude: §f$term"
            }
        }
        json.get("lowball_percent")?.let { el ->
            if (!el.isJsonNull) {
                lb.lowballPercent = el.asInt.coerceIn(50, 95)
                changed = true
                feedback += "§aFirst offer %: §f${lb.lowballPercent}"
            }
        }
        json.get("max_negotiate_percent")?.let { el ->
            if (!el.isJsonNull) {
                lb.maxNegotiatePercent = el.asInt.coerceIn(60, 99)
                changed = true
                feedback += "§aMax negotiate %: §f${lb.maxNegotiatePercent}"
            }
        }
        json.get("no_price_decline_line")?.let { el ->
            if (!el.isJsonNull) {
                lb.noPriceDeclineLine = el.asString.take(80)
                changed = true
                feedback += "§aDecline line: §f${lb.noPriceDeclineLine}"
            }
        }

        changed = applyIslandField(json, "opening_mode", feedback) { v ->
            island.negotiatorOpeningMode = when (v.uppercase()) {
                "PRICE", "PRICE_LINE", "PRICE LINE" -> "PRICE_LINE"
                else -> "OFFER"
            }
            "§aOpening mode: §f${island.negotiatorOpeningMode}"
        } || changed

        changed = applyIslandString(json, "opening_word", 40, feedback) {
            island.negotiatorOpeningWord = it
            island.negotiatorOpeningMode = "OFFER"
            "§aOpening word: §f$it"
        } || changed

        changed = applyIslandString(json, "opening_price_template", 120, feedback) {
            island.negotiatorOpeningPriceTemplate = it
            island.negotiatorOpeningMode = "PRICE_LINE"
            "§aPrice template: §f$it"
        } || changed

        changed = applyIslandString(json, "offer_first_refusal", 60, feedback) {
            island.negotiatorOfferFirstRefusal = it
            "§aOffer-first refusal: §f$it"
        } || changed

        changed = applyIslandString(json, "ask_counter_template", 80, feedback) {
            island.negotiatorAskCounterTemplate = it
            "§aAsk-counter line: §f$it"
        } || changed

        changed = applyIslandInt(json, "post_close_delay_sec", 0, 120, feedback) {
            island.postCloseChatDelayMs = it * 1000L
            "§aPost-close delay: §f${it}s"
        } || changed

        changed = applyIslandInt(json, "chat_ping_sec", 3, 300, feedback) {
            island.chatPingDelayMs = it * 1000L
            "§aChat ping: §f${it}s"
        } || changed

        changed = applyIslandInt(json, "negotiate_timeout_sec", 30, 600, feedback) {
            island.negotiateTimeoutSeconds = it
            "§aNegotiate timeout: §f${it}s"
        } || changed

        changed = applyIslandInt(json, "idle_kick_sec", 10, 600, feedback) {
            island.negotiatorIdleKickMs = it * 1000L
            "§aIdle kick: §f${it}s"
        } || changed

        json.get("negotiator_public_chat")?.let { el ->
            if (!el.isJsonNull) {
                island.negotiatorUsePublicChat = el.asBoolean
                changed = true
                feedback += "§aNegotiator chat: §f${if (el.asBoolean) "public" else "/msg"}"
            }
        }
        changed = applyIslandInt(json, "negotiator_reply_cooldown_ms", 0, 30_000, feedback) {
            island.negotiatorReplyCooldownMs = it.toLong()
            "§aReply cooldown: §f${it}ms"
        } || changed

        changed = applyIslandString(json, "queue_hold_message", 120, feedback) {
            island.queueHoldMessage = it
            "§aQueue hold: §f$it"
        } || changed

        changed = applyIslandString(json, "trade_nudge_template", 80, feedback) {
            island.tradeRequestNudgeTemplate = it
            "§aTrade nudge: §f$it"
        } || changed

        json.get("auto_accept_trade")?.let { el ->
            if (!el.isJsonNull) {
                island.autoAcceptTrade = el.asBoolean
                changed = true
                feedback += "§aAuto-accept: §f${el.asBoolean}"
            }
        }
        changed = applyIslandInt(json, "bundle_discount_per_item", 0, 20, feedback) {
            island.bundleDiscountPerExtraItem = it
            "§aBundle discount: §f${it}%/extra item"
        } || changed

        json.get("negotiator_note")?.let { el ->
            if (!el.isJsonNull) {
                val note = el.asString.trim()
                if (note.isNotEmpty()) {
                    appendNegotiatorNote(note)
                    changed = true
                    feedback += "§aNegotiator tone note added"
                }
            }
        }
        if (feedback.isEmpty()) feedback += "§eNo changes applied"
        return Result(feedback, changed)
    }

    private fun applyHeuristic(instruction: String): Result {
        val t = instruction.lowercase()
        val feedback = mutableListOf<String>()
        var changed = false
        val lb = ConfigManager.config.lowball
        val island = ConfigManager.config.islandLowball

        if (t.contains("minion")) {
            for (term in listOf("minion", "minions", "slime minion")) {
                if (term !in lb.excludedItemTerms.map { it.lowercase() }) {
                    lb.excludedItemTerms.add(term)
                    changed = true
                }
            }
            feedback += "§aExclude list now blocks minions"
        }
        if (t.contains("dye")) {
            for (term in listOf("dye", "dyes", "armor dye")) {
                if (term !in lb.excludedItemTerms.map { it.lowercase() }) {
                    lb.excludedItemTerms.add(term)
                    changed = true
                }
            }
            feedback += "§aExclude list now blocks dyes"
        }
        Regex("""(\d+)\s*%?\s*(?:harder|lower|more aggressive)""").find(t)?.let { m ->
            lb.lowballPercent = (lb.lowballPercent - (m.groupValues[1].toIntOrNull() ?: 0)).coerceIn(50, 95)
            changed = true
            feedback += "§aLowball harder: first offer §f${lb.lowballPercent}%"
        }
        Regex("""(\d+)\s*%?\s*(?:easier|higher|less aggressive)""").find(t)?.let { m ->
            lb.lowballPercent = (lb.lowballPercent + (m.groupValues[1].toIntOrNull() ?: 0)).coerceIn(50, 95)
            changed = true
            feedback += "§aLowball easier: first offer §f${lb.lowballPercent}%"
        }
        if (t.contains("reject") && (t.contains("nty") || t.contains("no thank"))) {
            lb.noPriceDeclineLine = "nty"
            changed = true
            feedback += "§aDecline line: §fnty"
        }

        changed = applyOpeningHeuristics(instruction, t, island, feedback) || changed
        changed = applyTimingHeuristics(t, island, feedback) || changed
        changed = applyChatModeHeuristics(t, island, feedback) || changed
        changed = applyTemplateHeuristics(instruction, t, island, feedback) || changed

        if (t.contains("auto accept") || t.contains("auto-accept")) {
            island.autoAcceptTrade = !t.contains("off") && !t.contains("false") && !t.contains("disable")
            changed = true
            feedback += "§aAuto-accept: §f${island.autoAcceptTrade}"
        }

        if (!changed) {
            val hasKey = ConfigManager.config.aiPricing.apiKey.isNotBlank()
            if (hasKey) {
                feedback += "§eNo local rule matched §7— AI configure may have failed (see latest.log)"
            } else {
                feedback += "§eNo rule matched — add §faiPricing.apiKey§e in config for natural language"
            }
            feedback += "§7Commands: §f/drift lowball opening offer §7| §fopening refuse no you"
            feedback += "§8Or configure: §fwait 3 seconds after trade then say offer"
        } else if (!t.contains("minion") && !t.contains("dye") && !t.contains("harder") && !t.contains("easier")) {
            appendNegotiatorNote(instruction.take(200))
        }
        return Result(feedback, changed)
    }

    private fun applyOpeningHeuristics(
        raw: String,
        t: String,
        island: IslandLowballSettings,
        feedback: MutableList<String>,
    ): Boolean {
        var changed = false
        if (t.contains("price line") || t.contains("price first") ||
            (t.contains("ill do") && t.contains("for"))
        ) {
            island.negotiatorOpeningMode = "PRICE_LINE"
            changed = true
            feedback += "§aOpening: §fprice line"
        } else if (t.contains("say offer") || t.contains("open with offer") ||
            t.contains("first message offer") || t.contains("opening offer")
        ) {
            island.negotiatorOpeningMode = "OFFER"
            changed = true
            feedback += "§aOpening: §foffer word"
        }
        Regex("""(?:opening|first)\s+(?:word|line|message)\s+["']?([^"'\n]+)["']?""").find(raw)?.let { m ->
            island.negotiatorOpeningWord = m.groupValues[1].trim().take(40).ifBlank { "offer" }
            island.negotiatorOpeningMode = "OFFER"
            changed = true
            feedback += "§aOpening word: §f${island.negotiatorOpeningWord}"
        }
        return changed
    }

    private fun applyTimingHeuristics(
        t: String,
        island: IslandLowballSettings,
        feedback: MutableList<String>,
    ): Boolean {
        var changed = false
        Regex("""(\d+)\s*(?:s|sec|seconds?).{0,20}(?:after|when).{0,30}(?:trade|close)""").find(t)?.let { m ->
            val sec = m.groupValues[1].toIntOrNull()?.coerceIn(0, 120) ?: return@let
            island.postCloseChatDelayMs = sec * 1000L
            changed = true
            feedback += "§aPost-close delay: §f${sec}s"
        }
        Regex("""(?:wait|delay|after)\s+(\d+)\s*(?:s|sec|seconds?)""").find(t)?.let { m ->
            if (!t.contains("ping") && !t.contains("counter") && !t.contains("idle")) {
                val sec = m.groupValues[1].toIntOrNull()?.coerceIn(0, 120) ?: return@let
                island.postCloseChatDelayMs = sec * 1000L
                changed = true
                feedback += "§aPost-close delay: §f${sec}s"
            }
        }
        Regex("""ping.{0,20}(\d+)\s*(?:s|sec|seconds?)""").find(t)?.let { m ->
            val sec = m.groupValues[1].toIntOrNull()?.coerceIn(3, 300) ?: return@let
            island.chatPingDelayMs = sec * 1000L
            changed = true
            feedback += "§aChat ping: §f${sec}s"
        }
        Regex("""(?:timeout|give up|move on).{0,20}(\d+)\s*(?:s|sec|seconds?|min)""").find(t)?.let { m ->
            var sec = m.groupValues[1].toIntOrNull() ?: return@let
            if (t.contains("min")) sec *= 60
            sec = sec.coerceIn(30, 600)
            island.negotiateTimeoutSeconds = sec
            changed = true
            feedback += "§aNegotiate timeout: §f${sec}s"
        }
        Regex("""(?:idle|counter|no reply).{0,30}(\d+)\s*(?:s|sec|seconds?|min)""").find(t)?.let { m ->
            var sec = m.groupValues[1].toIntOrNull() ?: return@let
            if (t.contains("min")) sec *= 60
            sec = sec.coerceIn(10, 600)
            island.negotiatorIdleKickMs = sec * 1000L
            changed = true
            feedback += "§aIdle kick: §f${sec}s"
        }
        return changed
    }

    private fun applyChatModeHeuristics(
        t: String,
        island: IslandLowballSettings,
        feedback: MutableList<String>,
    ): Boolean {
        var changed = false
        if (t.contains("whisper") || t.contains("/msg") ||
            t.contains("private msg") || t.contains("private message") ||
            (t.contains("use msg") && !t.contains("public"))
        ) {
            island.negotiatorUsePublicChat = false
            changed = true
            feedback += "§aNegotiator: §f/msg visitor"
        }
        if (t.contains("public chat") || t.contains("island chat") ||
            (t.contains("use public") && !t.contains("don't"))
        ) {
            island.negotiatorUsePublicChat = true
            changed = true
            feedback += "§aNegotiator: §fpublic chat"
        }
        return changed
    }

    private fun applyTemplateHeuristics(
        raw: String,
        t: String,
        island: IslandLowballSettings,
        feedback: MutableList<String>,
    ): Boolean {
        var changed = false
        if (t.contains("no you") || (t.contains("offer first") && t.contains("say"))) {
            island.negotiatorOfferFirstRefusal = "no you"
            changed = true
            feedback += "§aOffer-first refusal: §fno you"
        }
        Regex("""(?:refuse|say)\s+["']?([^"'\n]{1,60})["']?\s+when.{0,30}offer first""").find(raw)?.let { m ->
            island.negotiatorOfferFirstRefusal = m.groupValues[1].trim().take(60)
            changed = true
            feedback += "§aOffer-first refusal: §f${island.negotiatorOfferFirstRefusal}"
        }
        if (t.contains("what's your counter") || t.contains("whats your counter")) {
            island.negotiatorAskCounterTemplate = "what's your counter"
            changed = true
            feedback += "§aAsk-counter: §fwhat's your counter"
        }
        Regex("""ask.{0,20}counter.{0,10}["']?([^"'\n]+)["']?""").find(raw)?.let { m ->
            island.negotiatorAskCounterTemplate = m.groupValues[1].trim().take(80)
            changed = true
            feedback += "§aAsk-counter: §f${island.negotiatorAskCounterTemplate}"
        }
        if (t.contains("trade me") && (t.contains("nudge") || t.contains("ask"))) {
            island.tradeRequestNudgeTemplate = "trade me"
            changed = true
            feedback += "§aTrade nudge: §ftrade me"
        }
        return changed
    }

    private fun applyIslandField(
        json: JsonObject,
        key: String,
        feedback: MutableList<String>,
        apply: (String) -> String,
    ): Boolean {
        val el = json.get(key) ?: return false
        if (el.isJsonNull) return false
        feedback += apply(el.asString.trim())
        return true
    }

    private fun applyIslandString(
        json: JsonObject,
        key: String,
        maxLen: Int,
        feedback: MutableList<String>,
        apply: (String) -> String,
    ): Boolean {
        val el = json.get(key) ?: return false
        if (el.isJsonNull) return false
        val v = el.asString.trim().take(maxLen)
        if (v.isEmpty()) return false
        feedback += apply(v)
        return true
    }

    private fun applyIslandInt(
        json: JsonObject,
        key: String,
        min: Int,
        max: Int,
        feedback: MutableList<String>,
        format: (Int) -> String,
    ): Boolean {
        val el = json.get(key) ?: return false
        if (el.isJsonNull) return false
        val v = el.asInt.coerceIn(min, max)
        feedback += format(v)
        return true
    }

    private fun configureResponseFormat(): JsonObject = JsonObject().apply {
        addProperty("type", "json_schema")
        add("json_schema", JsonObject().apply {
            addProperty("name", "configure")
            addProperty("strict", true)
            add("schema", configureJsonSchema())
        })
    }

    private fun configureJsonSchema(): JsonObject {
        fun nullableString() = JsonObject().apply {
            add("type", JsonArray().apply {
                add("string")
                add("null")
            })
        }
        fun nullableInt() = JsonObject().apply {
            add("type", JsonArray().apply {
                add("integer")
                add("null")
            })
        }
        fun nullableBool() = JsonObject().apply {
            add("type", JsonArray().apply {
                add("boolean")
                add("null")
            })
        }
        val stringArray = JsonObject().apply {
            addProperty("type", "array")
            add("items", JsonObject().apply { addProperty("type", "string") })
        }
        val props = JsonObject().apply {
            add("feedback", stringArray)
            add("add_exclude_terms", stringArray)
            add("remove_exclude_terms", stringArray)
            add("lowball_percent", nullableInt())
            add("max_negotiate_percent", nullableInt())
            add("no_price_decline_line", nullableString())
            add("opening_mode", nullableString())
            add("opening_word", nullableString())
            add("opening_price_template", nullableString())
            add("offer_first_refusal", nullableString())
            add("ask_counter_template", nullableString())
            add("post_close_delay_sec", nullableInt())
            add("chat_ping_sec", nullableInt())
            add("negotiate_timeout_sec", nullableInt())
            add("idle_kick_sec", nullableInt())
            add("negotiator_public_chat", nullableBool())
            add("negotiator_reply_cooldown_ms", nullableInt())
            add("queue_hold_message", nullableString())
            add("trade_nudge_template", nullableString())
            add("auto_accept_trade", nullableBool())
            add("bundle_discount_per_item", nullableInt())
            add("negotiator_note", nullableString())
        }
        val required = JsonArray().apply {
            for (key in props.keySet()) add(key)
        }
        return JsonObject().apply {
            addProperty("type", "object")
            add("properties", props)
            add("required", required)
            addProperty("additionalProperties", false)
        }
    }

    private fun appendNegotiatorNote(note: String) {
        val ai = ConfigManager.config.aiPricing
        val marker = "=== owner configure note ==="
        val base = ai.negotiatorPrompt.trim()
        ai.negotiatorPrompt = if (base.contains(marker)) {
            "$base\n- ${note.take(300)}"
        } else {
            "$base\n\n$marker\n- ${note.take(300)}"
        }.take(6000)
    }
}
