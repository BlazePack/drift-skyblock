# Drift — Plan (reset)

**Active spec:** [`YOUR_FLOW.md`](YOUR_FLOW.md) — your 14-step island lowball flow only.

Previous island automation, dual-LLM stack, and background held-item/bazaar paths are **not** the current direction. They are disabled in code until we implement again from `YOUR_FLOW.md` step by step. Config UI now follows Athen’s Catppuccin layout (not the old Lovable shell).

---

## What the mod runs today (after reset)

| Piece | Purpose |
|-------|---------|
| Fabric + Kotlin shell | Mod loads on 1.21.9 |
| Feature registry | Welcome, HUD, path preview |
| Athen-style config UI | `/drift config` — categories, modules, settings |
| `/drift` | Help, config, path demo |
| Trade inventory hooks | `TradeSessionFeature` + `dev.drift.inventory` |

**Not running:** island loop, auto hub warp, auto chat, AI pricing, Cofl pricing HUD, held-item panel.

---

## How to rebuild (recommended order)

1. **Step 1–2** — Hub warp, purse from scoreboard, advert template, visitor count from chat, return `/is`.
2. **Step 3–5** — Trade accept, log item + attributes from trade GUI only.
3. **Step 6–7** — Agent 2: Cofl comps + embeddings → four numbers (no island loop yet; test one trade).
4. **Step 8** — Agent 1 negotiate + queue messages for other visitors.
5. **Step 9–10** — Re-trade, fingerprint match, pay coins, accept.
6. **Step 11–12** — Log purchase, list on AH.
7. **Step 13–14** — Visitor queue + hub cycle.

Test each step on Hypixel before stacking the next.

---

## Reference

