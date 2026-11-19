# Drift — build, install, and reload

Shortest paths for getting a new Drift JAR into Minecraft, and an honest account of what Fabric can (and cannot) hot-reload.

---

## 1) Download a CI-built JAR (no local build)

Every push and pull request runs **Build mod JAR** (`.github/workflows/build-mod.yml`).

1. Open the PR → **Checks** → **Build mod JAR** (or **Actions** → latest run on the branch).
2. Open the completed workflow run.
3. At the bottom of the summary, under **Artifacts**, download **`drift-mod-jar`**.
4. Unzip it — inside is `drift-<version>.jar` (Fabric remapped / production JAR).
5. Put that file in your instance `mods/` folder. **Delete older `drift-*.jar` files** first.
6. Fully quit and relaunch Minecraft.

Artifact retention: 30 days. Same artifact is produced on `main` pushes and on `workflow_dispatch`.

---

## 2) One-command local build + drop-in

```bash
# First time only if you lack Java 21:
./scripts/setup-jdk.sh

# Build remapped JAR and copy into your mods folder:
DRIFT_MODS_DIR="/path/to/your/instance/mods" ./scripts/install-mod.sh
# or:
./scripts/install-mod.sh "/path/to/your/instance/mods"
```

Then **fully quit** the game and launch again. Fabric does not reload mod JARs mid-session.

Equivalent manual steps:

```bash
./gradlew b          # or ./b
# copy build/libs/drift-*.jar (not *-sources.jar) into mods/
```

Dev client (project-local game + Microsoft login), no mods-folder copy:

```bash
./gradlew r          # or ./r / ./scripts/run-client.sh
```

---

## 3) Hot reload — what is real vs not

### Not available (do not expect this)

| Wish | Reality |
|------|---------|
| Drop a new JAR into `mods/` and keep playing | Fabric loads mods at launch only. Restart required. |
| Gradle `runClient` auto-applies Kotlin edits | No. Rebuild + restart, or IDE debug hotswap (below). |
| Full “HMR” like a web app | Not a Fabric thing. Class loaders + Mixins make it fragile. |
| Classic DCEVM on modern JDKs | DCEVM is effectively obsolete for Java 11+. Prefer **JetBrains Runtime** + enhanced redefinition. |

**Bottom line for production / Modrinth installs:** every meaningful code change = **rebuild JAR → replace in `mods/` → full client restart**.

### Partial (dev only)

These help while iterating **inside** `./gradlew r` / IDE **Minecraft Client**, not when playing from a launcher with a dropped JAR.

| Change type | Can apply without full restart? | How |
|-------------|----------------------------------|-----|
| Method **body** only (no signature / field / class shape change) | Sometimes | Run client in **IDE debug**, then Build / recompile (IntelliJ “Build project”). Standard JVM hotswap. |
| Add/remove methods, fields, classes | Sometimes | Same debug session **and** JetBrains Runtime with `-XX:+AllowEnhancedClassRedefinition` (already added to Loom’s client run config). Still fails for many Mixin / Kotlin edge cases. |
| Mixin method bodies | Sometimes | Debug + Mixin `-javaagent` pointing at the Sponge Mixin JAR from Gradle caches. See [Fabric mixin hotswaps](https://wiki.fabricmc.net/tutorial:mixin_hotswaps). |
| Assets under `assets/` (textures, lang, etc.) | Often | Rebuild resources, then in-game **F3+T** (resource pack reload). |
| Datapack-like `data/` | Often | Rebuild, then `/reload` (singleplayer / integrated). |
| `config/drift/config.json` | Only if you quit or the mod re-reads it | Drift writes/reads config through its own UI; hand-editing mid-session is unreliable — prefer `/drift config` or restart. |

Drift is mostly **Kotlin gameplay + GUI + Mixins**. Expect to **restart the client** for UI restyles, feature logic, commands, and Mixins. Treat hotswap as a bonus for tiny method tweaks during IDE debug sessions — not as the default workflow.

### Practical loops (pick one)

1. **Tester / no IDE** — download **`drift-mod-jar`** from Actions, drop into `mods/`, restart. Or `./scripts/install-mod.sh`.
2. **Local coding** — `./gradlew r` (or IDE run config). After bigger edits: stop client → run again. For tiny method-body edits: IDE **debug** + rebuild.
3. **Do not** chase DCEVM installers for Java 21; use JetBrains Runtime only if you want enhanced hotswap.

---

## 4) Related commands

| Command | Purpose |
|---------|---------|
| `./gradlew b` / `./b` | Build remapped JAR → `build/libs/drift-<ver>.jar` |
| `./gradlew r` / `./r` | Dev client with DevLogin |
| `./scripts/install-mod.sh` | Build + install into `mods/` |
| `./scripts/setup-jdk.sh` | Portable Temurin 21 under `.jdk/` |

See also [README.md](README.md) for in-game usage and dependencies (Fabric API, Fabric Language Kotlin).
