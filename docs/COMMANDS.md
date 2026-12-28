# Immersive Enchantment: Commands & Permissions

Immersive Enchantment registers one client-side rehearsal command available to every player (`/ritualpractice`), an operator diagnostic and session-management command tree (`/immersiveenchanting`), and a server permission node for instant ritual bypass.

---

## Player Command (Client-Only)

### `/ritualpractice [tier]`

Launches a local, zero-cost practice ritual using the exact same `PatternGenerator`, `ScoreEngine`, and `OutcomeRules` as real enchanting sessions. Nothing is transmitted over the network, no item is mutated, no XP or fuel is consumed, and nearby players see nothing.

- **Side:** Client (`RegisterClientCommandsEvent`)
- **Permission:** All players (`0`)

| Syntax | Arguments | Default | Behavior |
| --- | --- | --- | --- |
| `/ritualpractice` | — | Tier `2` (**Adept**) | Rehearses on a nearby enchanting table (within `4.5` blocks) or opens the standalone **Ritual Practice** screen |
| `/ritualpractice <tier>` | `tier`: integer `0 – 5` | — | Launches practice at the requested tier (`0` = Initiate, `1` = Apprentice, `2` = Adept, `3` = Expert, `4` = Master, `5` = Arcane) |

**World-Table Rehearsal vs. Standalone Practice Screen:**
- If `tablePresentation` is `AUTO` or `CINEMATIC` and you are targeting or standing within **`4.5` blocks** of an unobstructed enchanting table (`minecraft:enchanting_table` on Forge `1.20.1`; any `EnchantingTableBlock` subclass including `easymagic:enchanting_table` on NeoForge `1.21.1`), `/ritualpractice` runs a labeled **Table Rehearsal** (*"Practice · No cost · No binding"*) directly on that block using your held enchantable item/book (or a practice diamond sword).
- Otherwise, it opens the standalone `RitualPracticeScreen` using your configured `RADIAL` or `CLASSIC_LANES` screen layout.
- Practice runs resolve against the mid-point score of the selected tier (`(lowScore + highScore) / 2`) using `PatternSetDef.DEFAULT` and cap `timingAssist` at `1.25×` so practice mirrors default server windows.
- Press `Esc` during count-in (or twice within `3` seconds mid-song) to exit, or press any key after `600 ms` on the practice result panel to immediately generate a fresh chart at the same tier.

---

## Operator Commands (`/immersiveenchanting`)

> [!IMPORTANT]
> **Command Name Preserved:** Even though the mod display name is **Immersive Enchantment** in `1.3.0`, the server command root remains **`/immersiveenchanting`** to preserve compatibility with existing server scripts and admin tools.

All `/immersiveenchanting` subcommands require **permission level `2`** (server operators), because diagnostic outputs disclose the hidden secondary enchantments inside rolled table offers.

### Command Summary

| Command | Permission | Purpose |
| --- | --- | --- |
| `/immersiveenchanting debug offer [0-2]` | Level `2` | Inspect active adapter, true costs, full planned enchantment roll, complexity breakdown, pattern parameters, and theme of your currently open enchanting table |
| `/immersiveenchanting debug enchantment <enchantment> [level]` | Level `2` | Inspect matching datapack profiles in precedence order, resolved values, per-level arcane values, and sample solo complexity for any registered enchantment |
| `/immersiveenchanting debug pattern <tier> [seed]` | Level `2` | Generate and validate a deterministic pattern at tier `0–5`, reporting rune/hold/chord counts, BPM, timing windows, perfect autoplay score, and the first 24 events |
| `/immersiveenchanting session inspect <player>` | Level `2` | Inspect a player's active ritual session UUID, adapter, state, elapsed time, input count, tier, seed, and planned roll |
| `/immersiveenchanting session abort <player>` | Level `2` | Force-end a player's active ritual immediately with **zero XP or fuel cost** (`AbortReason.ADMIN`) |

---

### `debug offer [index]`

Run as a player while holding an open supported enchanting table container (Vanilla, Easy Magic, Apotheosis / Apothic Enchanting, or a custom registered adapter).

- **`index`** *(optional, integer `0–2`)*: Inspects only offer slot `0`, `1`, or `2`. Omit to inspect all three offer slots.
- **Reported details per offer:**
  - Owning adapter ID (`immersive_enchanting:vanilla`, `immersive_enchanting:easymagic`, `immersive_enchanting:apotheosis`, etc.).
  - Displayed level requirement, actual XP levels, XP points, fuel count, and `referenceMaxCost` (`30.00` vanilla; `50.00` Apotheosis / Apothic Enchanting).
  - Every planned enchantment in the bundle: registry ID, rolled level, rarity (`common`, `uncommon`, `rare`, `very_rare`), computed arcane value, `(primary binding)` marker on the clue enchantment, and contributing datapack profile IDs (or `generic profile`).
  - Full `DifficultyCalculator` breakdown: `powerFactor`, `levelFactor`, `rarityFactor`, `multiFactor`, `specialFactor`, `base` score, combined `multiplier`, and `offset`.
  - Final `0–100` complexity score, `DifficultyTier`, resolved `pattern_set` ID, target rune count, BPM, `Perfect/Good/Graze` windows (ms), and active `theme` ID.

### `debug enchantment <enchantment> [level]`

Inspects how Immersive Enchantment classifies and scores any enchantment in `Registries.ENCHANTMENT` (including dynamic datapack enchantments on NeoForge `1.21.1`).

- **`enchantment`**: Enchantment resource ID (for example, `minecraft:sharpness`, `apotheosis:life_mending` on `1.20.1`, or `apothic_enchanting:knowledge_of_the_ages` on `1.21.1`).
- **`level`** *(optional, integer `1–255`)*: Sample level to evaluate. Defaults to the widest `maxLevel` reported across all registered adapters (reflecting Apotheosis / Apothic Enchanting raised caps automatically).
- **Reported details:**
  - Rarity (`common`–`very_rare`, derived via `EnchantmentSupport.Rarity.fromWeight` on `1.21.1`), `minLevel–maxLevel` range, `curse` flag, and `treasure` flag.
  - Every matching `EnchantmentProfile` in exact fold order (`bundled`, `broad`, `namespace`, `exact`) with its `priority`.
  - Final `ResolvedProfile`: `multiplier`, `offset`, `minTier–maxTier`, `arcaneValueMultiplier`, `patternSet`, `holdBias`, `chordBias`, `enabled` (rituals on/off), `protectAsPrimary`, and `theme`.
  - Complete arcane value table for levels `minLevel..max(level, minLevel)`.
  - Sample complexity score and tier if rolled alone at `level` on a level-30 third offer (`offerIndex = 2`).

### `debug pattern <tier> [seed]`

Tests deterministic pattern generation from `immersive_enchanting:default` without opening an enchanting table.

- **`tier`**: Integer `0–5`.
- **`seed`** *(optional, 64-bit `long`, default `0`)*: Deterministic generator seed.
- **Reported details:**
  - Tier index and localized name, seed, generated rune count, total duration in seconds, BPM, anchor count (`3` or `4`), hold count, chord count, `Perfect/Good/Graze` windows in ms, and the `ScoreEngine` verification score achieved by `Autoplay.perfect(pattern)` (`100.00`).
  - Compact notation for up to the first `24` events: `T<lane>@<ms>` for taps, `H<lane>(<durationMs>)@<ms>` for holds, and `C<laneA>+<laneB>@<ms>` for chords (`1`-indexed lanes).

### `session inspect <player>` & `session abort <player>`

- **`/immersiveenchanting session inspect <player>`:** Prints `<player>`'s live `RitualSession` state if active: session UUID, adapter ID, lifecycle state (`countdown`, `playing`, `resolving`), `elapsedMs` of `endMs`, received input count, tier, complexity score, pattern seed, and comma-separated planned enchantments (with `*` marking the primary binding).
- **`/immersiveenchanting session abort <player>`:** Immediately aborts `<player>`'s active session via `RitualSessionManager.adminAbort` (`AbortReason.ADMIN`). Admin aborts are **always free**—zero XP or fuel is charged and the player's enchanting seed does not advance.

---

## Server Permission Nodes

Immersive Enchantment registers one boolean permission node on both Forge `1.20.1` (`net.minecraftforge.server.permission`) and NeoForge `1.21.1` (`net.neoforged.neoforge.server.permission`):

| Permission Node | Type | Default Resolver | Effect |
| --- | --- | --- | --- |
| `immersive_enchanting.bypass_ritual` | `Boolean` | `false` (nobody—even server ops—unless explicitly granted by a permission mod such as LuckPerms or FTB Ranks) | When `bypass.allowServerBypassPermission = true` in `immersive_enchanting-server.toml`, players granted this node skip rituals and enchant immediately (unless an offer was explicitly denied via `RitualPlanEvent.deny`) |
