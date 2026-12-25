# Real negotiation chats

Real lowballing conversations, kept as reference for the negotiator's wording and as future replay tests.
No code reads them yet.

- One JSON file per deal. `buyer` is the lowballer, which is the side Drift plays.
- `text` is copied as typed, including typos and filler such as `21.5______`.
- `offerCoins` is added by hand on lines where someone states a price for the deal.
- `finalPriceCoins` comes from the trade result, not from chat. The last number typed can differ.
- Player names, ranks, profile IDs and unrelated log lines are removed before saving. Do not commit raw logs.
- Market prices claimed by either side are claims, not checked values.
