# Drift — Product overview

## Lowballing macro

This whole thing is **fully automated**: goes to hub, advertises, doesn’t move too much (so it looks like a real lowballer), goes back to the island when **1 or 2 players enter** (configurable), and everything else runs without you babysitting it.

---

## Item intake & pricing

Reads the item and its **attributes** (enchants, stars, recomb, HPB, gems, pet level, etc.) and logs it in a **SQL database**.

All attributes are converted into **vector embeddings**. The model searches through the **last week of sold listings** and **currently listed BINs**, then determines an accurate **anchor price** — what the item should sell for depending on how fast you want to flip it.

*Example: sell in 1 day → 1M, 2 days → 1.2M, 3 days → 1.3M, etc.*

From that anchor it calculates:

- **Ideal lowball** for the item  
- **First offer** to open with  
- **Max offer** — the most you should spend on that item for lowball  

---

## Negotiator

The item the other player is offering, plus the four prices (anchor, ideal lowball, first offer, max offer), are sent to an **agent / LLM** that understands the goal of the mod.

The LLM negotiates in the **language and style you configure**, and tries to buy the item for the **best price possible** within your limits.

---

## Selling

After purchase, the item and **what you paid** are logged in a **separate table** in the SQL database. The item is then **listed on the auction house** at the **anchor price** found during pricing.

---

## Protections from scamming

Every lowball scam I’ve seen or heard of is covered. If you think one slipped through, ask — we’ll add it.
