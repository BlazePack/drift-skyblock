# Drift — Plan

The single plan for Drift: what it does, where the code stands, and how we finish it. File paths are under `src/main/kotlin/dev/drift/` unless stated.

Status: ✅ built · 🟡 built, not confirmed on Hypixel · ❌ not built

---

## 1. Goal

A fully automated island lowballer: advertise in hub, bring visitors to the island, price their items from the trade GUI, negotiate in chat, buy safely, list on the AH, and track profit. It must never lose coins to a scam or a bug, and must recover on its own when Hypixel does something unexpected.

**Agents**
- **Agent 1 (runner):** hub, warps, trades, chat, visitor queue, paying, accepting, logging, AH listing.
- **Agent 2 (pricer):** plain math, no LLM. From trade GUI data + Cofl sold/active comps + similarity search, returns anchor, ideal lowball, first offer, max offer, list price.
- The **negotiator** is the only LLM. It can only say prices Agent 2 allowed.

**Rules**
- Only trust trade GUI data. `/show` is inspection only; ask for a trade.
- AH gear only, no bazaar items.
- Never pay above max offer. Never accept unless item and coin amount are both verified.
- TEST mode by default. Each phase goes TEST → confirmed on Hypixel → LIVE.
- No API keys in the JAR. Paid users go through a server you own (mod → Drift API → LLM).
- Use a test account you can afford to lose. Hypixel treats macros as bannable.

---

## 2. The flow

**A. Hub and visitors**
1. 🟡 `/hub` → Hub Selector → Hub 1 → patrol and advertise with purse rounded **up** to 100M (`Lowballing with 1.2 Billion, Visit Me!!`).
2. 🟡 `/is` once N visitors (default 2) join. Re-advertise if nobody comes. SERVER_FULL retries every 30s.

**B. Intake and pricing (one visitor at a time, others queued)**
3. 🟡 Accept the first trade; others get the hold message.
4. 🟡 Log each item (SkyBlock ID, attributes, item UUID), close the trade.
5. 🟡 Agent 2 prices it. Anchor is already capped by lowest BIN and sold median.

**C. Negotiate and buy**
6. 🟡 Negotiate between first and max offer, with bundles and a timeout.
7. 🟡 `/trade` the same player, verify the item matches.
8. 🟡 Enter coins, accept (LIVE only).
9. 🟡 Log the buy. Next visitor, or back to step 1 when the queue is empty.

**D. Sell**
10. ❌ List on AH as BIN at Agent 2's list price.
11. ❌ Track sales from chat, record profit, feed sales back into comps.

---

## 3. Build phases

### Phase 0 — Foundation (1–2 days)
- GitHub Actions CI: `./gradlew build test`, plus `npm run lint && npm run build` for `website/`.
- **Chat replay harness:** feed saved chat lines into `IslandChatMonitor.onGameMessage` and assert the events (visit, leave, trade request, trade complete, SERVER_FULL, speech).
- `/drift lowball dump` to export the session log and recent chat, so in-game failures become replay tests.
- Fix README version (0.1.4 → `mod.properties`) and the `/drift config` stub.

**Done when:** CI green on main and every chat pattern is covered by a replay test.

### Phase 1 — Make it safe (1 week)

**Trade safety** (`automation/IslandTradeCompletion.kt`, `TradeItemMatcher.kt`, `TradeItemIntake.kt`)
- **Read back coins before accept.** LIVE never checks today; TEST only checks ≥ 85% with no upper bound. Require an exact match (±0.5%) in both modes, in `ENTER_COINS` and again right before `ACCEPT`.
- **Re-verify items every tick** in `WAIT_ACCEPT` and `ACCEPT`. Any change → close and go back to `VERIFY`.
- If intake had an item UUID, require the same UUID at buy time.
- Final guard in `ACCEPT`: `pay ≤ max offer` and `pay ≤ budget left`.
- Skip soulbound items at intake; never match on display name.
- Only log a purchase after the "trade completed" chat line **and** the item is in inventory.

**Hub reliability** (`automation/LowballStartLoop.kt`)
- SERVER_FULL: backoff (30s → 60s → 120s), max attempts, fall back to Hub 2.
- Retry the Hub Selector walk/menu up to 3 times instead of stopping.

**Recovery and control**
- Watchdog (`automation/LowballWatchdog.kt`): max time per phase; on timeout close screens, cancel trade, restart from hub.
- Disconnect / limbo / lobby: rejoin SkyBlock and resume; stop after 3 failures.
- Full inventory: tell the visitor and stop buying.
- Kill key (default `K`) that stops everything and closes any trade.
- One outbound chat queue with a minimum gap and per-minute cap (`ClientActions.kt`).

**Budget** (`config/IslandLowballSettings.kt`, `TradeAutomationDatabase.kt`)
- Settings: `dailySpendCap`, `purseReserve`, `maxConsecutiveFailures`.
- Refuse a negotiation if it could break the cap or reserve.

**In-game test (with an alt as visitor):**
1. TEST run reaches hub, adverts, returns on visit.
2. Cheap item: logged, priced, negotiated, coins entered and read back, cancelled.
3. Swap to a different item on re-trade → caught.
4. Swap after coins are entered → caught before accept.
5. Same item type, different stars → caught.
6. Visitor leaves mid-negotiation → next visitor served.
7. `/lobby` mid-run → recovers or stops cleanly.
8. Kill key mid-trade → everything stops.
9. LIVE + auto-accept on an item ≤ 100k → logged at the right price.

**Done when:** all 9 pass twice, plus a 1-hour unattended TEST run with no stuck state.

### Phase 2 — Pricing accuracy (1 week)
(`data/pricing/AnchorPriceService.kt`, `OfferValueBounds.kt`, `data/api/CoflSkyApi.kt`)
- Confidence score per price (comp count, spread, age, attribute match).
- Low confidence → decline politely instead of offering.
- List price based on target sell time (1 / 2 / 3 days) using comp time-to-sell.
- Profit floor: max offer leaves at least X% after AH tax and fees.
- `/drift lowball backtest`: price past logged items and compare with what they really sold for.
- Cache Cofl for 5 min; if Cofl is down, decline.

**Done when:** on 50+ real items, list price is within ±10% of the real sale for most, and max offer is below sale minus fees for 95%+.

### Phase 3 — Sell side (1 week)
- `automation/AhListingAutomation.kt`: `/ah` → create BIN → place item → price → duration → verify confirm screen → confirm.
- Listing queue: list between visitors, never mid-negotiation; hold items if AH slots are full.
- Parse `[Auction] ... bought ...`, claim coins, new `ah_sales` table (uid, list, sale, profit).
- Own sales count as sold comps. Relist unsold items lower after N days.
- `/drift lowball profit`: spent, sold, profit, held for today and 7 days.

**Done when:** 10 real buy → list → sell cycles with correct profit in the DB.

### Phase 4 — Ship to users (1–2 weeks)
The website already has Discord login, Stripe, license keys and a dashboard; the mod uses none of it yet.
- `website/src/app/api/negotiate/route.ts`: license check, per-user rate and spend caps, server-side LLM key.
- `data/ai/NegotiatorAiClient.kt` calls the proxy; own key becomes dev-only.
- License check in the mod on start and every few hours.
- Download route only for active subscribers.
- Working settings UI (adverts, budget, mode).
- Update README, PRODUCT.md and the site FAQ so they only claim what's built.
- Release workflow: tag → CI builds JAR → upload.

**Done when:** a new user can sign up, pay, download, enter a license and finish a TEST run with no local API key.

---

## 4. Timeline

| Week | Work |
|------|------|
| 1 | Phase 0, start Phase 1 (trade safety first) |
| 2 | Finish Phase 1, first LIVE buys |
| 3 | Phase 2 |
| 4 | Phase 3 |
| 5–6 | Phase 4 |

Every phase ends with a Hypixel test session, so pace depends on how often you can test.

---

## 5. Risks

| Risk | Mitigation |
|------|-----------|
| Account ban | Test account, human-like timing, don't run 24/7 |
| Hypixel changes a chat line or menu | Replay harness catches it quickly |
| Bad pricing loses coins | Confidence score, decline path, profit floor, low cap at first |
| LLM says the wrong thing | Only Agent 2's numbers allowed; filter and length-cap outbound lines |
| API cost from users | Proxy with per-user caps before public release |

---

## 6. Open decisions

1. Finish one visitor before trading the next (current code), or collect everyone's items first?
2. Default daily spend cap and purse reserve.
3. Default target sell time for the list price (1, 2 or 3 days).
4. LLM provider for the proxy.

**Out of scope:** held-item pricing HUD, bazaar flipping, the old dual-LLM stack, the Lovable settings UI.
