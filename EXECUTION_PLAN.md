# Drift — Execution plan

How we get from today's code (v0.2.1) to the full flow in [YOUR_FLOW.md](YOUR_FLOW.md), running safely in LIVE mode and shippable to paying users.

Written Dec 2026 after a full read of the repo. File paths are under `src/main/kotlin/dev/drift/` unless stated.

---

## Ground rules for every phase

1. **TEST mode first.** Every change ships with `tradeMode = TEST`. A phase only flips to LIVE after its exit criteria pass on Hypixel.
2. **One phase at a time.** Each phase is one branch and one PR. Don't start the next until the last is merged and tested in-game.
3. **Unit-test the logic, play-test the game parts.** Pricing, matching, parsing and state machines get JUnit tests (there are already 5 test files). Anything that needs Hypixel gets a written test script (below) that you run in-game.
4. **Log everything.** Each run writes to the session log DB so a failed in-game test can be diagnosed afterwards without guessing.
5. **Test account.** Use an account and purse you can afford to lose. Hypixel treats macros as bannable.

---

## Phase 0 — Foundation (≈1–2 days)

Goal: a clean base so every later change is easy to build, test and review.

| # | Task | Where |
|---|------|-------|
| 0.1 | Add GitHub Actions CI: `./gradlew build test` on every PR, and `npm run lint && npm run build` for `website/` | `.github/workflows/` |
| 0.2 | Fix README: version 0.1.4 → read from `mod.properties`; remove "settings UI not available" if `/drift config` stays a stub, or hide the command | `README.md`, `command/DriftCommand.kt` |
| 0.3 | Add a **chat replay test harness**: feed saved chat lines into `IslandChatMonitor.onGameMessage` and assert which events fire (visit, leave, trade request, trade complete, SERVER_FULL, player speech) | `src/test/.../automation/` |
| 0.4 | Add `/drift lowball dump` to export the last session log + recent chat to a file, so in-game failures can be turned into replay tests | `command/LowballSessionLogCommands.kt` |

**Exit:** CI is green on main; replay harness covers every chat pattern the monitor parses.

---

## Phase 1 — Make the existing flow safe (≈1 week)

Goal: A–C of the flow (hub → island → intake → price → negotiate → buy) can run in LIVE mode without any way to lose coins to a scam or a bug.

### 1A. Trade safety (highest priority)

What the code does today (`automation/IslandTradeCompletion.kt`): sends `/trade`, verifies items with `TradeItemMatcher`, enters coins, waits `acceptDelayAfterCoinsMs`, clicks accept. Fingerprints already use the item `uid` when present.

Gaps and fixes:

| # | Gap | Fix |
|---|-----|-----|
| 1.1 | In LIVE mode the coin amount is **never read back** before accept (only TEST checks it, and only that it's ≥ 85% of the price, with no upper bound) | New `verifyCoins(pay)`: `TradeGuiAutomation.currentYourCoinOffer()` must equal `pay` within rounding (e.g. ±0.5%). Run it in both TEST and LIVE, in `ENTER_COINS` and again right before `ACCEPT` |
| 1.2 | Items are **not re-verified** during `WAIT_ACCEPT` / `ACCEPT`; the visitor could swap during the delay | Re-run `TradeItemMatcher.verify` every tick in `WAIT_ACCEPT` and `ACCEPT`. Any change → un-accept/close, back to `VERIFY` |
| 1.3 | Items without a `uid` fall back to attribute matching | If intake had a `uid`, require the same `uid` at buy time. If intake had none, keep attribute matching but log it as "weak match" |
| 1.4 | Hard spend guard lives only in the negotiator | Add a final check in `ACCEPT`: `pay ≤ bundle.totalMaxOffer` and `pay ≤ budget remaining` (1D), otherwise abort |
| 1.5 | Untradeable items, renamed items | At intake (`TradeItemIntake.kt`): skip items with soulbound/coop-soulbound lore; always match on SkyBlock internal ID, never display name |
| 1.6 | Accept click result isn't confirmed | After clicking, wait for the "Trade completed" chat line (`parseTradeCompleted`) **and** for the item to appear in inventory before logging the purchase |

Tests: unit tests for `TradeItemMatcher` (uid match, uid mismatch, same attributes different uid, extra item added, item removed) and for coin verification (exact, under, over, wrong unit like 1.2m vs 1.2b).

### 1B. Hub and warp reliability

| # | Task | Where |
|---|------|-------|
| 1.7 | SERVER_FULL already retries every 30s forever. Add backoff (30s → 60s → 120s), a max attempt count, and fall back to Hub 2 | `automation/LowballStartLoop.kt` (`onHubServerFull`) |
| 1.8 | "Hub menu did not open" and "could not click Hub" go straight to `DONE`. Retry the NPC walk + menu up to 3 times first | `LowballStartLoop.kt` `WAIT_HUB_MENU`, `CLICK_HUB` |
| 1.9 | Re-advertise if nobody visits within `visitorWaitTimeoutSeconds` (check this actually loops, not stops) | `LowballStartLoop.kt` |

### 1C. Recovery and control

| # | Task | Where |
|---|------|-------|
| 1.10 | **Watchdog**: one place that knows each phase's max duration. If exceeded: close any open screen, cancel trade, reset session, go back to hub step 1 | new `automation/LowballWatchdog.kt`, ticked from `DriftMod` |
| 1.11 | **Disconnect / limbo / lobby**: detect via `SkyBlockLocationDetector` (not in SkyBlock or in limbo) → pause, `/skyblock` after delay, resume from hub step. Stop after 3 failures | `LowballStartLoop.kt`, `hypixel/SkyBlockLocationDetector.kt` |
| 1.12 | **Full inventory**: before accepting a trade, count free slots; if not enough, tell the visitor and stop buying | `LowballIslandTradeHandler.kt` |
| 1.13 | **Kill switch**: a keybind (default `K`) that calls the same path as `/drift lowball stop` and also closes any open trade | `DriftMod.kt`, `command/DriftCommand.kt` |
| 1.14 | **Chat rate limit**: one global outbound chat queue with a minimum gap (e.g. 1.5s) and a per-minute cap; adverts and negotiator share it. `ClientActions` already tracks "cannot say the same message twice" | `automation/ClientActions.kt` |

### 1D. Budget limits

| # | Task | Where |
|---|------|-------|
| 1.15 | New settings: `dailySpendCap`, `purseReserve`, `maxConsecutiveFailures` | `config/IslandLowballSettings.kt`, `/drift lowball configure` |
| 1.16 | Track spend per day from `island_purchases`; refuse new negotiations when `spent + maxOffer > cap` or `purse − maxOffer < reserve` | `data/pricing/TradeAutomationDatabase.kt`, `LowballIslandTradeHandler.kt` |

### Phase 1 in-game test script

Run with a friend's alt as the visitor.

1. TEST mode, `/drift lowball start` → reaches hub, adverts, returns at 1 visitor.
2. Visitor trades a cheap item → logged, priced, negotiation, re-trade, coins entered and read back, cancelled.
3. Visitor swaps to a different item during re-trade → caught, no coins entered.
4. Visitor swaps after coins are entered → caught before accept.
5. Visitor places the same item type with different stars → caught.
6. Visitor leaves mid-negotiation → session resets, next visitor served.
7. Disconnect (`/lobby`) mid-run → recovers or stops cleanly.
8. Press the kill key mid-trade → everything stops, trade closed.
9. Switch to LIVE + auto-accept, buy one cheap item (≤ 100k) → purchase logged with correct price.

**Exit:** all 9 pass twice in a row; 1-hour unattended TEST run with no stuck state.

---

## Phase 2 — Pricing accuracy (≈1 week)

Goal: Agent 2's numbers are trustworthy enough that the max offer never loses money on resale.

Today `data/pricing/AnchorPriceService.kt` already: pulls Cofl sold + active comps, filters by attributes, removes outliers, caps by sold median and by lowest BIN (unless comps are attribute-filtered).

| # | Task | Where |
|---|------|-------|
| 2.1 | **Confidence score** on every price: number of comps, spread, age, attribute match %. Return it with the numbers | `AnchorPriceService.Result`, `MarketEvidence.kt` |
| 2.2 | **No-price path**: below a confidence threshold, the negotiator declines politely ("not buying that one rn") instead of offering | `LowballIslandTradeHandler.kt`, `NegotiationPlaybook.kt` |
| 2.3 | **Speed-based list price** (PRODUCT.md: 1 day / 2 days / 3 days): use comp time-to-sell to pick a list price for the chosen target days | `AnchorPriceService.kt`, new setting `targetSellDays` |
| 2.4 | **Profit floor**: max offer must leave at least X% (setting) after AH tax and listing fee at the list price | `OfferValueBounds.kt`, `DynamicOfferCalculator.kt` |
| 2.5 | **Backtest command**: `/drift lowball backtest` prices the last N logged visitor items and compares with what they later sold for (from Cofl), printing error % | new command + offline JUnit run against saved fixtures |
| 2.6 | Cache Cofl responses (5 min) and respect rate limits; fail closed (decline) if Cofl is down | `data/api/CoflSkyApi.kt` |

**Exit:** on a backtest of ≥ 50 real items, the list price is within ±10% of actual sale for most items, and max offer is below sale price minus fees for ≥ 95%.

---

## Phase 3 — Sell side (≈1 week)

Goal: steps 11–12. Every bought item is listed, and every sale is recorded and fed back into pricing.

| # | Task | Where |
|---|------|-------|
| 3.1 | **AH listing automation**: after a confirmed purchase, `/ah` → Create Auction → BIN → place item → set price → set duration → confirm. Verify the confirm screen shows the right item and price before clicking | new `automation/AhListingAutomation.kt` (LATER.md referenced one; it doesn't exist yet) |
| 3.2 | **Listing queue**: list between visitors (never during a negotiation). Hold items when AH slots are full | `LowballStartLoop.kt` / new `AhListingQueue` |
| 3.3 | **Sale tracking**: parse `[Auction] <player> bought <item> for <coins> coins` and claim with `/ah` → Manage Auctions → claim | `IslandChatMonitor.kt` + `AhListingAutomation.kt` |
| 3.4 | New DB table `ah_sales` (item uid, list price, sale price, sold at, profit vs `island_purchases`) | `TradeAutomationDatabase.kt` (bump schema version) |
| 3.5 | **Feed sales back into comps**: own sales count as sold comps for matching items | `AnchorPriceService.kt` |
| 3.6 | **Unsold handling**: if not sold in N days, relist at a lower price (setting) | `AhListingQueue` |
| 3.7 | `/drift lowball profit` — totals for today / 7 days: spent, sold, profit, items held | new command |

**Exit:** 10 real buy → list → sell cycles with correct profit numbers in the DB.

---

## Phase 4 — Ship to users (≈1–2 weeks)

Goal: paying users can run Drift without your API key, and you control cost and access.

The website (`website/`) already has Auth.js (Discord), Stripe checkout + webhooks, license keys (`/api/license/validate`, `reset-device`), and a dashboard. The mod doesn't call any of it yet.

| # | Task | Where |
|---|------|-------|
| 4.1 | **Negotiator proxy**: `POST /api/negotiate` on the website. Checks license, rate limits per user, enforces a daily token/spend cap, calls the LLM with a server-side key | `website/src/app/api/negotiate/route.ts` |
| 4.2 | Mod calls the proxy instead of `/chat/completions` directly. Keep "bring your own key" as a dev-only setting | `data/ai/NegotiatorAiClient.kt` |
| 4.3 | **License check in the mod** on start and every few hours; disable the lowball loop if invalid | new `license/LicenseClient.kt`, `config/ModConfig.kt` |
| 4.4 | Download route only serves the JAR to active subscribers | `website/src/app/api/download/route.ts` |
| 4.5 | Settings UI that works (replace the `/drift config` stub) for adverts, budget, mode | `config/gui/` |
| 4.6 | Update README, PRODUCT.md (remove claims not yet true, e.g. "every scam is covered" until Phase 1 is done), FAQ on the site | docs |
| 4.7 | Release process: tag → CI builds JAR → upload to website storage | `.github/workflows/release.yml` |

**Exit:** a fresh user can sign up, pay, download, enter a license, and complete a TEST run with no local API key.

---

## Timeline (rough)

| Week | Phase |
|------|-------|
| 1 | Phase 0 + start Phase 1 (trade safety first) |
| 2 | Finish Phase 1, in-game test script, first LIVE buys |
| 3 | Phase 2 pricing |
| 4 | Phase 3 sell side |
| 5–6 | Phase 4 shipping |

Depends heavily on how often you can test in-game; every phase ends with a Hypixel session.

---

## Risks

| Risk | Mitigation |
|------|-----------|
| Account ban for macroing | Test account; human-like timing already exists (typing delays, wander); don't run 24/7 |
| Hypixel changes a chat line or menu | Replay harness (0.3) catches it fast; patterns in one place |
| Bad pricing loses coins | Confidence score, no-price path, profit floor, low daily cap at first |
| LLM says something it shouldn't (wrong price, offensive) | Negotiator can only state numbers Agent 2 allowed; filter outbound lines; length cap |
| API cost from users | Proxy with per-user caps before any public release |

---

## Decisions needed from you

1. One visitor fully at a time (current code) vs. collect all items first? Plan assumes one at a time.
2. Default daily spend cap and purse reserve.
3. Default target sell time for list price (1, 2 or 3 days).
4. LLM provider for the proxy.
