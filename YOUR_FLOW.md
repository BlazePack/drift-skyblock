# Your island lowball flow (source of truth)

This is the **only** product spec for Drift’s trading automation.  
No held-item panel, no bazaar pricing, no extra background systems unless they directly support these steps.

---

## Agents

| Agent | Role |
|-------|------|
| **Agent 1** | Hub, warps, trades, chat, queue (“hold on”), pay coins, accept, log buys, list on AH, repeat |
| **Agent 2** | Price the item from **trade GUI NBT** using vector embeddings + **SkyCofl (Cofl) API** → fair value, first offer, max offer, list price |

---

## Rules

- **Only trust trade GUI NBT** — not `/show` alone.
- **No** held-item pricing HUD while this mode runs.
- **No** bazaar-item buying (AH gear only).
- User-customizable hub advert; purse in message rounded **up** to nearest **100M** (e.g. 1,122,164,763 → **1.2 Billion**).

---

## The 14 steps

**Step 1** — Agent 1 teleports to hub, sends a user-customized chat message with purse rounded up to nearest 100M.  
Example: `Lowballing with 1.2 Billion, Visit Me!!`

**Step 2** — When a user-set number of players (e.g. 2) have joined your private island, Agent 1 warps back to your island.

**Step 3** — Accepts the first trade sent to it.

**Step 4** — Logs the item placed in the trade.

**Step 5** — Gets the next player’s item **through trading** (not `/show`), so everything is logged from the trade menu.

**Step 6** — After the item and attributes are logged, Agent 2 uses vector embeddings + SkyCofl API to compute all pricing numbers.

**Step 7** — Agent 2 returns those numbers to Agent 1.

**Step 8** — Agent 1 negotiates with that player for the price, and tells other visitors to wait until the current deal is done.

**Step 9** — When the player agrees, Agent 1 sends `/trade` to the **same** player, verifies the item in the trade matches the logged item.

**Step 10** — Enters the agreed coin amount, verifies the item again, accepts the trade.

**Step 11** — Agent 1 logs how much the item was bought for.

**Step 12** — Agent 1 lists the item on AH for the price Agent 2 recommended.

**Step 13** — Repeat steps 3–12 for each other player who joined the island.

**Step 14** — When everyone is done, return to hub and repeat from step 1.

---

## Later (you asked to remember)

- Record official **buy price** from each trade.
- When the item **sells on AH**, record sale price and use it for future comps.

---

## Implementation status

**Reset:** Previous island/AI/Cofl/Lovable GUI work is **disabled** in the mod until rebuilt cleanly from this file only.
