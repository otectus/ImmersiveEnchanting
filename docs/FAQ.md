# Immersive Enchantment: FAQ & Troubleshooting

## Gameplay, Outcomes & Costs

### Can playing perfectly give me higher levels or extra enchantments beyond what the table rolled?
No. The enchanting table's own roll is always the ceiling. Scoring **Perfect** (`90–100`) or **Stable** (`80–89`) binds 100% of that exact roll (with extra celebratory effects and the *Perfect Binding* advancement on `Perfect`). Imperfect play weakens the roll, and failed play binds nothing.

### Why did a secondary enchantment lose a level or disappear on a `Frayed` or `Weak` binding?
A **Frayed Binding** retains `75%` of the roll's total arcane value, and a **Weak Binding** retains `45%`. To fit within that budget, the server first lowers the highest-level secondary enchantments by 1 level at a time, then removes lowest-value secondary enchantments once they reach level 1.

### Can I lose the clue enchantment that the offer promised me?
Never on a partial binding! **Primary Protection** guarantees that the offer's hinted clue enchantment (plus any enchantment marked `protect_as_primary: true` in datapack profiles, such as Apotheosis / Apothic *Life-Mending* and *Knowledge of the Ages*) is weakened **last** and **never removed** on a `Frayed` or `Weak` binding—it always survives at least at its minimum level. Only a `Failed` (`35–49`) or `Shattered` (`0–34`) binding binds nothing.

### Why does pressing `Esc` sometimes cancel for free and sometimes cost levels and lapis?
- **Free:** Backing out during setup, while the camera is arcing overhead, or **during the 3-beat count-in** (before the first rune reaches its target, `+500 ms` server latency allowance) is **always 100% free** and keeps your offers intact.
- **Counts as Abandoned:** Once the first rune arrives, confirming `Esc` (pressing `Esc` twice within `3` seconds), closing the table, breaking the table, disconnecting, or letting the session expire settles the ritual as an abandoned failure. By default (`failureCostMode = FULL`, `advanceSeedOnFailure = true`), failures spend the offer's normal XP and fuel and refresh your offers so hard rolls cannot be fished or retried for free. Server owners can change `failureCostMode` to `LAPIS_ONLY` or `NONE` in [Configuration](CONFIGURATION.md#costs).

### Why did my Apotheosis / Apothic Enchanting Infusion do nothing when I got a `Frayed` binding?
Infusion recipes transform an item into a new output rather than applying a list of enchantments, so they cannot be applied partially. Infusions require a **Stable** or **Perfect** binding (`80+` by default); anything lower leaves the input item untransformed and applies the server's failure cost policy.

### An offer says `Locked: ...` and the Seal won't start it.
Another mod on your server or modpack gated that offer for your character via `RitualPlanEvent.deny(Component)` (for example, a skill-tree or progression mod). Mod locks prevent starting or bypassing the offer and never charge you anything when clicked.

---

## Living Grimoire, Camera & Controls

### How do I switch between the 3D Living Grimoire and the classic 2D enchanting screen?
- **For the current table open:** Press **`V`** (or click **Screen** / **Living Grimoire** in the top corner) before starting a ritual.
- **Permanently:** Set `tablePresentation = "SCREEN"` in `config/immersive_enchanting-client.toml` (and choose `ritualLayout = "RADIAL"` or `"CLASSIC_LANES"`).

### Why did the table say *"Could not frame an unobstructed table view; using classic screen"* or switch to linear lanes mid-ritual?
- **Before starting:** Solid blocks right above or in front of the table blocked every candidate working/overhead camera angle, so `TableCamera` fell back safely to classic Screen mode instead of clipping your camera inside a wall. Clear at least 1–2 blocks of air above the table (and along your approach side) for the 3D view.
- **Mid-ritual (*"Switched to linear screen lanes to protect your active ritual"*):** A third-party camera mod overrode the frozen overhead camera while you were playing. Immersive Enchantment detected the camera drift and handed your live ritual off to `CLASSIC_LANES` screen mode without dropping a single beat, hold, or combo point.

### Why do I see a warning about an unbound or duplicate ritual key?
Open **Options > Controls > Immersive Enchantment** and verify that **Bind Rune: Left**, **Down**, **Up**, and **Right** are each assigned to a distinct key or mouse button (defaults: `A`, `S`, `W`, `D`). Because ritual keys use an isolated conflict context, binding them to `A S W D` will **never** conflict with your normal movement controls.

### How do I practice without risking XP or lapis?
Run **`/ritualpractice`** (default tier `2`, *Adept*) or **`/ritualpractice <0-5>`**. Standing within `4.5` blocks of an enchanting table rehearses directly on the 3D table; running it elsewhere opens the standalone practice screen.

### My resource pack changes the 3D model of the enchanting table and the rim overlay clips with it.
Set `showDecorativeShell = false` in `config/immersive_enchanting-client.toml`. That disables the table rim, cradle recess, and socket metalwork overlay while keeping the floating grimoire, item glow, and rune tracks. To hide the translucent placement sleeve as well, set `showFirstPersonHand = false`.

---

## Books, Anvils & Grindstones

### Where did the `1.2.0` Anvil and Grindstone *Rune Stitching* mini-game go?
Version `1.3.0` (*The Living Grimoire*) retired anvil and grindstone interception so post-enchanting gear assembly, book combining, repairs, renaming, grindstone disenchanting, and Apotheosis tomes all execute immediately with their native vanilla/modded behavior. See [Books, Anvils & Grindstones](ANVIL_AND_GRINDSTONE.md).

### Can I fix a `Frayed` or `Weak` item on an Anvil or reset it on a Grindstone?
Yes! Items enchanted through Immersive Enchantment carry ordinary Minecraft enchantment data with zero lock tags or permanent penalties. Combine books or duplicate items on an **Anvil** to upgrade dropped levels, or strip the item clean on a **Grindstone** for normal XP recovery and re-enchant it at the Living Grimoire.

---

## Multiplayer, Compatibility & Upgrading

### Friends get rejected at login or see *"This client's ritual version does not match the server's."*
Immersive Enchantment is required on **both client and server** with matching network protocol (`3`) and pattern generator (`1`) versions. Ensure both client and server run the exact `1.3.0` build for your Minecraft loader.

### Can nearby players see what enchantments I rolled or watch me miss notes?
No. Nearby observers within `48` blocks see a sanitized view of your item (with custom names, lore, and NBT/`CUSTOM_DATA` stripped), blank grimoire pages, calm ambient magic, and only whether something bound at the very end—never your clues, lanes, strikes, judgements, or score.

### How do I upgrade from `immersive-enchanting-1.1.x` or `1.2.0` to `immersive-enchantment-1.3.0`?
Back up your world and `config/` folder, remove the old `immersive-enchanting-*.jar`, and drop in `immersive-enchantment-1.3.0.jar` on both server and clients. Do **not** keep both JARs in `mods/` at once—they share the `immersive_enchanting` mod ID, so keeping both causes a duplicate-mod loader error. Your existing `immersive_enchanting-client.toml`, `immersive_enchanting-server.toml`, keybinds, advancements, and `data/<ns>/immersive_enchanting/` datapacks carry over automatically.

### Which mod provides Apotheosis enchanting tables on NeoForge `1.21.1`?
On Minecraft `1.21.1`, Apotheosis split its enchanting module into standalone **Apothic Enchanting** (`apothic_enchanting` `1.6.x`, requiring Placebo `9.9.x`, Apothic Attributes `2.11.x`, and Patchouli `1.21.1-93`). Immersive Enchantment `1.3.0` supports **Apotheosis `7.x`** on Forge `1.20.1` and **Apothic Enchanting `1.6.x`** on NeoForge `1.21.1` with full Living Grimoire parity.

---

## Reporting a Bug

When opening an issue on [GitHub](https://github.com/otectus/ImmersiveEnchanting/issues), please include:

1. **Platform & Versions:** Minecraft (`1.20.1` or `1.21.1`), Forge or NeoForge version, and Immersive Enchantment JAR version (`1.3.0`).
2. **Environment:** Singleplayer vs. dedicated multiplayer server, and **Living Grimoire** (`AUTO` / `CINEMATIC`) vs. **Screen** (`RADIAL` / `CLASSIC_LANES`) mode.
3. **Companion Mods:** Especially Easy Magic, Apotheosis / Apothic Enchanting, shader loaders (Iris / Oculus), or third-party camera/GUI mods.
4. **Diagnostic Output:** Relevant output from `/immersiveenchanting debug offer`, `/immersiveenchanting debug enchantment <id>`, or `/immersiveenchanting session inspect <player>`.
5. **Logs:** `logs/latest.log` (set `verboseLogging = true` under `[debug]` in `immersive_enchanting-server.toml` when reproducing adapter or session issues).
