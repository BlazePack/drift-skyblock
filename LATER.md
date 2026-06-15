# Later — things to verify / build

Checklist of behavior and features to confirm or implement when you come back to this. Add new rows as you think of them.

Related specs: [YOUR_FLOW.md](YOUR_FLOW.md) (full island lowball flow), [README.md](README.md) (install & commands).

---

## Trade & item logging

- [ ] **If a visitor uses `/show`**, Agent 1 must **ask them to send a trade** (chat or `/trade`) — do **not** treat `/show` as the source of truth for item data. Only log attributes from the **trade GUI** (see YOUR_FLOW.md: “Only trust trade GUI NBT”).
- [ ] After item(s) are saved during trade, auto-close trade (~2s) — **implemented** in `/drift lowball start` island flow; confirm it feels right in-game.

---

## Pricing & agents (Agent 1 / Agent 2)

- [ ] Wire **trade overlay** “First offer / Max offer / Sell at” to Agent 2 pricing (currently often `—` on the panel beside trade).
- [ ] **Step 6–7**: Agent 2 prices from trade NBT + Cofl/vector comps; Agent 1 receives first offer, max offer, AH list price.
- [ ] **Step 8–9**: Negotiation in chat; on agree, `/trade` same player and **verify trade item matches** what was logged.
- [ ] Record **official buy price** per completed purchase (`island_purchases` table exists; full flow TBD).

---

## AH & comps

- [ ] When an item **sells on AH**, record sale price and feed it into future comps / embeddings.
- [ ] **Lowest active BIN vs anchor (7-day sold comps)** — anchor pricing should also consider the **current lowest BIN** for that item tag, not only the Nth-cheapest similar sold comp.
  - **Example A (anchor OK):** Crimson helmet — anchor ~30M from sold comps, lowest BIN ~35M → 30M is reasonable vs recent sales; market is a bit higher right now.
  - **Example B (must cap down):** Lowest BIN **30M**, 7-day / similar-sold anchor **35M** → bot should **base offers on ~30M** (live floor), not 35M, so we don’t overpay when the AH is already cheaper.
  - **Rule of thumb:** `effective_anchor = min(anchor_from_sold_comps, lowest_active_bin)` (or similar), with clear UI/chat when BIN pulled the price down.

---

## Hub / island loop

- [ ] Hub advert: purse rounded **up** to nearest **100M** in message (`{purse}` templates).
- [ ] Guest target → `/is` when enough visitors; guest HUD = **count only** (no IGN list) — **implemented**; confirm counts match reality on island vs hub.
- [ ] **Hub 1 `SERVER_FULL` workaround** — Hypixel sometimes rejects the hub warp after clicking Hub 1:
  - Chat: `Couldn't warp you! Try again later. (SERVER_FULL)` (seen right after `Request join for Hub #1`).
  - Today the start loop can treat a failed hub join as “done” or sit in a bad state; it does **not** auto-retry.
  - **Workaround to build:** parse `SERVER_FULL` (and similar) in `IslandChatMonitor`; stay on hub-selector step; retry Hub 1 click after a short delay (e.g. 3–10s, with backoff + max attempts); optional re-open Hub Selector NPC if menu closed; surface status like `Hub full — retrying…`; only continue to hub wander + adverts after `Sending to server mega…` succeeds.

---

## Database (TablePlus)

- [ ] **`lowball_visitor_offers`**: only `item_name` + `attributes_json` (offers shown to you).
- [ ] **`island_purchases`**: buys you complete (separate from offers).
- [ ] Old DB file was wiped on schema v3; delete `trade-automation.db` + `db-schema-version` if you need a clean slate again.

---

## Island chat agent (`/drift lowball start`)

- [x] **Negotiator + full-auto buy** — public chat after post-close delay; bundle totals; queue player B while A negotiates; split `island_purchases` by anchor weight.
- [ ] **AH list after buy** — not in this build; purchases log only. Use orchestrator `LIST_ON_AH` path later or wire `AhListingAutomation` after `IslandTradeCompletion`.

---

## Notes

| Topic | Decision |
|--------|----------|
| `/show` | Inspection only — always redirect to trade for logging |
| Held-item pricing HUD | Off during full island lowball mode (per YOUR_FLOW.md) |
| Bazaar items | Out of scope for this mode (AH gear only) |
| AH after island buy | Later — see island chat agent section above |
| Hub `SERVER_FULL` | Retry Hub 1 join; don’t advance lowball loop until warp succeeds |
