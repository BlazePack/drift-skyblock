# Drift — How to Use

Drift is a **fully automated Hypixel SkyBlock lowballing macro** for **Minecraft 1.21.9** (Fabric): hub adverts → island intake → market pricing → LLM negotiation → verified trade → AH listing.

**Full product description:** **[PRODUCT.md](PRODUCT.md)**

This guide covers installing the mod, using it in-game, and (if you want to extend it) working on the code.

For the engineering roadmap, see **[PLAN.md](PLAN.md)**.

---

## Get a built JAR without building locally

Pull requests and pushes run **Build mod JAR** on GitHub Actions. Open the workflow run → **Artifacts** → download **`drift-mod-jar`** → unzip → drop `drift-*.jar` into your `mods` folder (remove older Drift JARs first), then fully restart Minecraft.

Details, one-command local install, and Fabric hot-reload limits: **[DEV_WORKFLOW.md](DEV_WORKFLOW.md)**.

---

## Installation

### What you need

| Requirement | Notes |
|-------------|--------|
| Minecraft **1.21.9** | Must match exactly (Hypixel SkyBlock) |
| **Fabric Loader** 0.17.0+ | Required by Fabric API for 1.21.9 — upgrade in Modrinth if you were on 0.16.x |
| **Fabric API** | Use a build for 1.21.9 (e.g. `0.134.1+1.21.9`) |
| **Fabric Language Kotlin** | Required because Drift is written in Kotlin |
| **Drift JAR** | `drift-0.1.4.jar` from `build/libs/` after building |

### Steps

1. Install Fabric for Minecraft **1.21.9** if you have not already.
2. Open your Minecraft **mods** folder:
   - **Modrinth App:** instance → right-click → *Open folder* → `mods`
   - **macOS (default):** `~/Library/Application Support/minecraft/mods`
3. Put these files in `mods`:
   - `drift-0.1.4.jar`
   - Fabric API
   - Fabric Language Kotlin
4. Launch the game. If Drift loaded correctly, you will see a small **Drift** label in the top-left corner (HUD Overlay feature).

### If the game says “Incompatible mods”

Your Drift JAR must match your Minecraft and Loader versions. Drift **0.1.4** targets **1.21.9** and **Loader 0.17.0+**. Remove any older Drift JARs from your mods folder.

---

## Quick start in-game

1. Join **Hypixel SkyBlock**.
2. You should get a chat message: *“Drift is active…”* (Welcome Message feature).
3. Press **O** or run **`/drift config`** to open settings.
4. Run **`/drift`** to check that Hypixel and SkyBlock detection are working.

---

## Features

Each feature can be turned on or off without breaking the rest of the mod.

| Feature | ID | Default | What it does |
|---------|-----|---------|--------------|
| Welcome Message | `welcome_message` | On | One-time chat message when you enter SkyBlock |
| HUD Overlay | `hud_overlay` | On | Shows “Drift v…” in the top-left corner |
| Path Preview | `pathfind_preview` | Off | Clears the active path when disabled (pathfinding is still early) |

More features will be added over time. Use **`/drift features`** to see the current list in-game.

---

## Commands

All commands are client-side (they work in singleplayer and on servers).

| Command | Description |
|---------|-------------|
| `/drift` | Shows mod version and whether you are on Hypixel / SkyBlock |
| `/drift config` | Opens the settings screen |
| `/drift features` | Lists every feature and whether it is on or off |
| `/drift toggle <feature_id>` | Toggles a feature (e.g. `/drift toggle hud_overlay`) |
| `/drift path demo` | Draws a short demo path from your current position (for testing) |
| `/drift path clear` | Removes the drawn path |

**Examples:**

```
/drift
/drift toggle welcome_message
/drift path demo
/drift path clear
```

---

## Settings screen

Open the config GUI with **O** or **`/drift config`**.

The menu includes:
- **Blue themed panel** with category sidebar (All, General, UI, Gameplay)
- **Search bar** to filter features by name
- **Toggle switches** for each feature and SkyBlock-only mode
- Scroll when more features are added later

Press **Done** or **Esc** to close.

Settings are saved automatically to:

```text
config/drift/config.json
```

You can edit that file while the game is closed if you prefer; defaults are restored for any feature not listed in the file.

---

## Pathfinding (early preview)

Pathfinding is still a work in progress. Today you can:

1. Run **`/drift path demo`** while standing in the world.
2. A HUD message shows how many waypoints are active (world lines coming in a later update).
3. Run **`/drift path clear`** to remove it.

Real island navigation (areas, NPCs, fairy souls, etc.) will be added later. The path system is built separately from UI and other features so it can grow without breaking them.

---

## Testing in any world

By default, Drift works **everywhere** — singleplayer, creative flat worlds, LAN, etc. You can test HUD, commands, and path demo without joining Hypixel.

When you're ready to play on Hypixel only, turn **SkyBlock only** **ON** in `/drift config` (top button). Features will then only run while you're on Hypixel SkyBlock.

Run **`/drift`** to see your current mode (`All worlds` vs `SkyBlock only`).

---

## SkyBlock detection

Drift checks:

- **Hypixel** — server address contains `hypixel.net` or `hypixel.io`
- **SkyBlock** — Hypixel scoreboard sidebar title contains “skyblock”

Run **`/drift`** to see both values. If SkyBlock shows `false` on SkyBlock, detection may need improvement in a future update; other features may still run.

---

## Troubleshooting

| Problem | What to try |
|---------|-------------|
| Game crashes on launch with “Incompatible mods” | Use Minecraft **1.21.9**, Loader **0.17.0+**, and **Drift 0.1.4**. Fabric API 0.134+ for 1.21.9 needs Loader 0.17+, not 0.16. Delete older Drift JARs. |
| Drift does not appear in mod list | Confirm the JAR is in `mods/` and Fabric Loader is installed. |
| No HUD label | Enable **HUD Overlay** in `/drift config` or run `/drift toggle hud_overlay`. |
| Commands do nothing | Client commands need a world loaded; open a singleplayer world or join a server first. |
| Keybind **O** does nothing | Check *Options → Controls* for “Open Drift Config” under Miscellaneous. |
| Build fails with “JVM 8” | Run `./scripts/setup-jdk.sh` once, then `./gradlew build` (see below). |

---

## For developers — building from source

**Requires Java 21.**

```bash
chmod +x scripts/setup-jdk.sh   # first time only, if you lack Java 21
./scripts/setup-jdk.sh
./gradlew b
# same as: ./gradlew build
```

Output JAR: **`build/libs/drift-0.2.1.jar`** (version from `mod.properties`)

Install into a launcher mods folder in one step:

```bash
DRIFT_MODS_DIR="/path/to/mods" ./scripts/install-mod.sh
```

See **[DEV_WORKFLOW.md](DEV_WORKFLOW.md)** for CI downloads and why most changes still need a client restart.

### Run the game from the project (with login for Hypixel)

`./gradlew b` only compiles — it does **not** open Minecraft.

To launch a dev client **with Drift and Microsoft login**:

```bash
./gradlew r
# same as: ./gradlew runClient
# or: ./scripts/run-client.sh
```

**First time only:**

1. Watch the **terminal** (not the game window) for a message like: *“open https://www.microsoft.com/link and enter the code …”*
2. Sign in with the Microsoft account that owns Minecraft.
3. The game window opens already logged in. Later runs reuse the session from `~/.devlogin/` until it expires.

Then in multiplayer: **Add Server** → `mc.hypixel.net` → join SkyBlock like normal.

**Note:** DevLogin is dev-only (`modLocalRuntime`) — it is **not** included in the release JAR you copy to Modrinth.

### Rename the mod

Edit **`mod.properties`** only (`id`, `name`, `description`, `version`). If you change `id`, rename `src/main/resources/assets/<id>/` to match.

### Add a new feature

1. Create a class in `src/main/kotlin/dev/drift/features/` extending **`UiFeature`** (draws on screen) or **`GameplayFeature`** (logic/ticks).
2. Add a default toggle in **`ModConfig.kt`**.
3. Register it in **`DriftMod.registerFeatures()`**.

Core systems (`FeatureRegistry`, config, commands) stay unchanged.

### Project layout

```text
src/main/kotlin/dev/drift/
  config/          JSON config + settings GUI
  core/            FeatureRegistry, mod identity
  features/        Individual features
  hypixel/         SkyBlock detection
  pathfinding/     Graph, path search, navigation service
  render/          Path lines and shared drawing helpers
reference/skyhanni/  SkyHanni source (read-only reference, not shipped)
```

SkyHanni is included only as a **reference** for ideas and patterns — it is never compiled into Drift. See [`reference/README.md`](reference/README.md).

---

## Version

Current version: **0.2.0** — Minecraft **1.21.9**, Fabric Loader **0.17.0+**
