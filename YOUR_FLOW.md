# Drift — Plan (source of truth)

This is the **only** plan and spec for Drift's island lowball automation. It replaces PLAN.md, ISLAND_FLOW.md and LATER.md.

Status keys: ✅ built · 🟡 built, not confirmed on Hypixel · ❌ not built

---

## Goal

A fully automated island lowballer: advertise in hub, bring visitors to the island, price their items from the trade GUI, negotiate in chat, buy safely, and list on the AH. It must never lose coins to a scam or a bug, and it must recover on its own when Hypixel does something unexpected.

## Two agents

| Agent | Role |
|-------|------|
| **Agent 1 (runner)** | Hub, warps, trades, chat, visitor queue, paying, accepting, logging, AH listing |
| **Agent 2 (pricer)** | Deterministic pricing, no LLM. From trade GUI data + Cofl sold/active comps + similarity search, returns **anchor, ideal lowball, first offer, max offer, list price** |

Only the negotiator (inside Agent 1) uses an LLM. It can only say prices Agent 2 allowed; it never decides the number on its own.

## Rules

- **Only trust trade GUI data.** `/show` is inspection only; ask for a trade.
- **AH gear only.** No bazaar items.
- **Never pay above max offer**, and never accept a trade unless both the item and the coin amount are verified (see Safety).
- **TEST mode by default.** A step only moves to LIVE after it passes on Hypixel.
- **No API keys in the JAR.** Before paid users get the mod, LLM calls go through a server you own (mod → Drift API → LLM) with license checks and spend caps.

---

## The flow

### A. Hub and visitors

1. 🟡 Warp to hub, walk to Hub Selector, join Hub 1, patrol and post the advert with purse rounded **up** to 100M (`Lowballing with 1.2 Billion, Visit Me!!`).
2. 🟡 When N visitors (default 2) have joined the island, `/is` back. If nobody comes within the timeout, re-advertise.
   - 🟡 **SERVER_FULL retry**: retries every 30s today. ❌ Needs backoff, a max attempt count and a Hub 2 fallback.

### B. Intake and pricing (one visitor at a time)

3. 🟡 Accept the first trade request. Other visitors get the hold message and wait in a queue.
4. 🟡 Log every item in the trade GUI (name, SkyBlock ID, attributes, **item UUID**), then close the trade.
5. 🟡 Agent 2 prices it and returns the numbers to Agent 1.
   - 🟡 **Anchor capped by lowest BIN and by sold median** (skipped when comps are attribute-filtered).
   - ❌ **No-price path**: if comps are too thin or too spread, politely decline instead of guessing.

### C. Negotiate and buy

6. 🟡 Negotiate in chat between first offer and max offer. Handle bundles. Give up after the negotiation timeout.
7. 🟡 On agreement, `/trade` the **same** player and verify the item matches what was priced.
8. 🟡 Enter the agreed coins, verify again, accept (LIVE only).
9. 🟡 Log the buy: item, attributes, price paid, anchor, timestamp.
10. Move to the next visitor in the queue (back to step 3). When the queue is empty, go to step 1.

### D. Sell

11. ❌ **List on AH** at the list price from Agent 2, as BIN. Handle a full AH (no free slots) by holding the item and saying so.
12. ❌ **Track sales**: parse the `[Auction] ... bought ...` chat message, record the sale price and profit, and feed it back into comps.

---

## Safety (gaps to close before LIVE)

| Check | Status |
|-------|--------|
| Item swap (different item type) | ✅ fingerprint by type and attributes |
| Same item, different copy (e.g. weaker one with same name) | 🟡 uses item UUID when present; ❌ require it when intake had one |
| Wrong coin amount entered before accept | ❌ TEST mode checks only ≥ 85%; LIVE never reads it back. Must match exactly before accept |
| Other player swaps items after coins are entered | ❌ re-verify every tick until the trade completes |
| Fake names / lore (renamed items) | ❌ trust SkyBlock ID and NBT, never the display name |
| Untradeable or soulbound items | ❌ skip at intake |

## Budget limits ❌

- Max spend per item (already bounded by max offer) and **per session/day**.
- Keep a purse **reserve**; stop buying below it.
- Stop the loop after N failed or cancelled trades in a row.

## Recovery and control ❌

- **Watchdog**: if any step is stuck past its timeout, cancel what's open and return to a known state (hub or island).
- Handle **disconnect, limbo and lobby kicks**: rejoin SkyBlock and resume, or stop and log.
- Handle **full inventory**: stop buying and list or alert.
- **Chat rate limit**: keep adverts and negotiator lines under Hypixel's spam limits so the account isn't muted.
- **Kill switch**: one key / `/drift lowball stop` halts everything immediately.
- **Session log**: every step, offer and trade outcome, readable after a run.

---

## Build order

Full detail, file by file: [EXECUTION_PLAN.md](EXECUTION_PLAN.md).

Each step goes TEST → confirmed on Hypixel → LIVE before the next.

1. **Harden what's built (A–C).** Add SERVER_FULL retry, UUID matching, coin read-back, re-verify on change, budget limits, watchdog. Test a full TEST-mode run on Hypixel.
2. **Pricing accuracy.** BIN cap, no-price path, then compare Agent 2's numbers against real sales on a set of items.
3. **Sell side (D).** AH listing after a buy, then sale tracking and profit, feeding sales back into comps.
4. **Ship to others.** Hosted LLM proxy, license checks on the website, update README and the settings UI.

---

## Open questions

- Should Drift collect **all** visitors' items first and then negotiate, or finish one visitor fully before trading the next? (The code does one at a time and queues the rest.)
- Is the list price always the anchor, or a separate number based on how fast you want to sell (1 day / 2 days / 3 days)?
- What daily spend cap and purse reserve do you want as defaults?

## Out of scope

Held-item pricing HUD, bazaar flipping, the old dual-LLM stack and the Lovable settings UI.
