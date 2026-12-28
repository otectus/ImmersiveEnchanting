# Immersive Enchantment: Configuration

Immersive Enchantment uses two TOML configuration files (`ForgeConfigSpec` on Forge `1.20.1`; `ModConfigSpec` on NeoForge `1.21.1`) with **identical filenames, sections, keys, defaults, and bounds** across both platforms.

> [!NOTE]
> **Filenames Preserved in `1.3.0`:** Both files retain the `immersive_enchanting-*.toml` prefix so existing worlds, modpacks, and player preferences upgrade from `1.0.x – 1.2.0` without losing settings.

| Config Type | File Path | Scope & Sync Behavior |
| --- | --- | --- |
| **Server** | `<world>/serverconfig/immersive_enchanting-server.toml` | Per-world authoritative gameplay rules. Reloads automatically when edited on disk (`ModConfigEvent`) and syncs automatically to connecting clients on join |
| **Default Server (Modpacks)** | `<instance>/defaultconfigs/immersive_enchanting-server.toml` | Copied automatically into every newly created world's `serverconfig/` folder |
| **Client** | `config/immersive_enchanting-client.toml` | Local presentation, camera, layout, audio, and accessibility preferences. Never alters server outcomes except `timingAssist` (which the server clamps to `maxClientTimingAssist`) |

---

## Server Configuration (`immersive_enchanting-server.toml`)

### `[general]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `enabled` | `true` | Boolean | Master switch. When `false`, all enchanting tables behave exactly like vanilla or their owning mod. |
| `ritualsForItems` | `true` | Boolean | Require an enchanting ritual when enchanting weapons, tools, armor, and other equipment. |
| `ritualsForBooks` | `true` | Boolean | Require an enchanting ritual when enchanting plain books (`minecraft:book`). |
| `previewRitualDifficulty` | `true` | Boolean | Send each offer's complexity tier (`0–5`) to the client for bookmark pips, screen gauges, and offer tooltips. Reveals difficulty only, never hidden enchantments. |

### `[difficulty]`

Event count, tempo, and timing windows scale independently so servers can make rituals shorter, slower, or more forgiving without changing complexity tiers.

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `globalDifficultyMultiplier` | `1.0` | Double (`0.0 – 5.0`) | Multiplies every offer's `0–100` complexity score before tier assignment (`0.0` places offers in *Initiate* unless a datapack profile clamps `min_tier` higher). |
| `tempoMultiplier` | `1.0` | Double (`0.5 – 2.0`) | Multiplies ritual BPM (clamped to `40 – 240` BPM after scaling). |
| `eventCountMultiplier` | `1.0` | Double (`0.25 – 3.0`) | Multiplies the target number of runes per ritual (still bounded by `maxPatternEvents` and `maxRitualDurationSeconds`). |
| `timingWindowMultiplier` | `1.0` | Double (`0.5 – 2.0`) | Multiplies `Perfect`, `Good`, and `Graze` windows in milliseconds. Values above `1.0` are more forgiving. |
| `maxClientTimingAssist` | `1.25` | Double (`1.0 – 1.5`) | Maximum timing-window multiplier a player may receive from their client `timingAssist` accessibility setting. Set to `1.0` to enforce identical windows for all players. |
| `vanillaReferenceMaxCost` | `30` | Integer (`1 – 1000`) | Displayed level requirement treated as full power (`powerFactor = 1.0`, e.g., level `30` with `15` bookshelves) on vanilla and Easy Magic tables. |

### `[outcome]`

Thresholds must strictly descend (`100 >= perfectScore >= fullRewardScore > frayedScore > weakScore > failureScore >= 0`) and retentions must satisfy `0 < weakRetention <= frayedRetention <= 1.0`. If an invalid combination is saved, the server logs an error and falls back safely to the defaults (`90 / 80 / 65 / 50 / 35`, `0.75 / 0.45`).

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `perfectScore` | `90.0` | Double (`0.0 – 100.0`) | Minimum score for **Perfect Binding** (`100%` of rolled enchantments + prestige flourish & *Perfect Binding* advancement). |
| `fullRewardScore` | `80.0` | Double (`0.0 – 100.0`) | Minimum score for **Stable Binding** (`100%` of rolled enchantments; also required for Apotheosis / Apothic Enchanting infusions). |
| `frayedScore` | `65.0` | Double (`0.0 – 100.0`) | Minimum score for **Frayed Binding** (retains `frayedRetention` of total arcane value). |
| `weakScore` | `50.0` | Double (`0.0 – 100.0`) | Minimum score for **Weak Binding** (retains `weakRetention` of total arcane value). |
| `failureScore` | `35.0` | Double (`0.0 – 100.0`) | Minimum score for **Failed Binding**; scores below this are **Shattered Binding**. Neither binds any enchantments or harms the item. |
| `frayedRetention` | `0.75` | Double (`0.01 – 1.0`) | Fraction of the planned bundle's total arcane value kept on a **Frayed Binding**. |
| `weakRetention` | `0.45` | Double (`0.01 – 1.0`) | Fraction of the planned bundle's total arcane value kept on a **Weak Binding**. |

### `[costs]`

Successful bindings (`Perfect`, `Stable`, `Frayed`, `Weak`) always charge the offer's normal XP and fuel price. These keys control what happens when a ritual resolves as `Failed`, `Shattered`, or **Abandoned** after the count-in. *(Cancelling during setup or during the count-in is always free regardless of this setting.)*

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `failureCostMode` | `FULL` | Enum (`FULL`, `LAPIS_ONLY`, `NONE`) | `FULL`: charges normal XP levels/points and fuel. `LAPIS_ONLY`: charges fuel only, keeping XP. `NONE`: failed and abandoned rituals cost nothing. |
| `advanceSeedOnFailure` | `true` | Boolean | When `true`, failed or abandoned rituals advance the player's enchanting seed and reroll table offers, preventing free retries on high-roll offers. |

### `[limits]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `maxPatternEvents` | `96` | Integer (`8 – 128`) | Hard server cap on the number of rune events generated in a single ritual. |
| `maxRitualDurationSeconds` | `25` | Integer (`5 – 60`) | Hard server cap on pattern timeline duration in seconds (combined with the pattern set's `limits.max_duration_seconds` via `min`). |
| `sessionGraceSeconds` | `5` | Integer (`1 – 60`) | Extra grace window after a pattern's last rune (`endMs + grazeMs + grace + 2s`) before an uncompleted server session expires as abandoned. |

### `[bypass]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `creativeBypass` | `false` | Boolean | When `true`, players in Creative mode enchant immediately without starting a ritual. |
| `allowServerBypassPermission` | `true` | Boolean | When `true`, players granted the `immersive_enchanting.bypass_ritual` permission node enchant immediately without a ritual. |

### `[compat]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `serverGuardVanillaEnchantButton` | `true` | Boolean | Reject raw `ServerboundContainerButtonClickPacket` offer clicks from modified or desynchronized clients whenever a ritual (or `RitualPlanEvent.deny` lock) applies. |
| `vanillaCompatibleMenus` | `[]` | List of Strings | Fully qualified class names of `EnchantmentMenu` subclasses that retain vanilla offer arrays and button IDs `0–2`, letting `VanillaEnchantingAdapter` own them automatically. |
| `apotheosisReferenceMaxCost` | `50` | Integer (`1 – 1000`) | Displayed level requirement treated as full power (`powerFactor = 1.0`) on **Apotheosis `7.x`** (Forge `1.20.1`) and **Apothic Enchanting `1.6.x`** (NeoForge `1.21.1`) tables. Offers above this continue adding power up to `2×` this value. |

### `[debug]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `verboseLogging` | `false` | Boolean | Emit `[ritual]` diagnostic logs (adapter selection, profile folding, complexity scores, and session state transitions) at `INFO` level instead of `DEBUG`. |

---

## Client Configuration (`immersive_enchanting-client.toml`)

### `[ritual]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `tablePresentation` | `AUTO` | Enum (`AUTO`, `CINEMATIC`, `SCREEN`) | `AUTO`: use the 3D Living Grimoire on supported tables and fall back quietly to Screen mode if obstructed. `CINEMATIC`: prefer the 3D table and show a notice when obstructed. `SCREEN`: always open the classic 2D enchanting GUI. |
| `cameraMode` | `SMOOTH` | Enum (`SMOOTH`, `INSTANT`, `NO_CAMERA`) | `SMOOTH`: eased camera glides (`360 ms` approach, `540 ms` overhead arc, `420 ms` readback, `260 ms` exit). `INSTANT`: immediate snap cuts. `NO_CAMERA`: keep your first-person eye view when within `4.2` blocks and unobstructed. |
| `reactionIntensity` | `1.0` | Double (`0.25 – 1.5`) | Intensity multiplier for lane-colored item-surface pulses on hits and misses. |
| `showFirstPersonHand` | `true` | Boolean | Render a brief translucent skin-matched sleeve when placing or retrieving items and fuel during setup (always cleared before count-in). |
| `showDecorativeShell` | `true` | Boolean | Render the decorative table rim, cradle recess, and socket metalwork overlay. Set to `false` if a resource pack remodels the enchanting table block. |
| `ritualLayout` | `RADIAL` | Enum (`RADIAL`, `CLASSIC_LANES`) | Layout used in classic **Screen** mode and standalone `/ritualpractice` (`RADIAL` circular binding ring vs `CLASSIC_LANES` vertical tracks). Emergency mid-song camera fallback always uses `CLASSIC_LANES`. |
| `approachTimeMultiplier` | `1.0` | Double (`0.5 – 2.0`) | Scales how long incoming runes are visible on track before reaching the target. Higher values give more reading time without changing BPM or note timing. |
| `backgroundDim` | `0.55` | Double (`0.0 – 1.0`) | Opacity of the dark backdrop behind classic **Screen** mode rituals (`0.0` = transparent, `1.0` = solid black). |
| `showNumericScore` | `true` | Boolean | Display live numeric combo, running accuracy percentage, and exact final score numbers. |
| `showTimingLabels` | `true` | Boolean | Display `Perfect`, `Good`, `Graze`, and `Miss` judgement labels with white borders beside the contacts. |
| `showOfferComplexity` | `true` | Boolean | Display the 6-step offer complexity gauge on the classic enchanting screen when `previewRitualDifficulty = true` on the server. |

### `[accessibility]`

| Key | Default | Type / Range | Description |
| --- | --- | --- | --- |
| `reducedMotion` | `false` | Boolean | Forces instant static camera poses and disables idle floating bob, pulses, sleeve animation, and shard particles. |
| `reducedFlash` | `false` | Boolean | Dampens rapid luminance peaks on item strike flashes while preserving relative grade brightness and shape marks. |
| `screenShake` | `false` | Boolean | Adds a tiny jolt to the classic Screen-mode ring on a `Miss` (off by default; **never** moves the 3D world camera). |
| `highContrastRunes` | `false` | Boolean | Renders all runes in pure white (`#FFFFFF`) with crisp dark outlines and brighter target anchors. |
| `colorblindSafeMode` | `true` | Boolean | Uses the Okabe-Ito colorblind-safe lane palette (`#75C5FF`, `#FFC443`, `#4FDDBA`, `#F49AC7`). When `false`, uses classic arcane lane colors (`#B48CFF`, `#4DD8E8`, `#FFD466`, `#FF7FAF`). |
| `ritualSoundVolume` | `1.0` | Double (`0.0 – 1.0`) | Volume multiplier for all `20` ritual and Living Grimoire table gesture sounds. |
| `metronomeCue` | `false` | Boolean | Plays a soft rhythmic tick on **every beat** of the ritual, not just during the count-in. |
| `timingAssist` | `1.0` | Double (`1.0 – 1.5`) | Requests widened `Perfect` / `Good` / `Graze` timing windows by this factor, clamped by the server's `maxClientTimingAssist` (`1.25` default). |

---

## Common Modpack Tuning Recipes

- **Relaxed / Cozy RPG Pack:** Set `timingWindowMultiplier = 1.2`, `failureCostMode = "LAPIS_ONLY"`, and `advanceSeedOnFailure = false` in `defaultconfigs/immersive_enchanting-server.toml` so players keep their levels and offers if they miss a binding.
- **High-Tier Apotheosis / Apothic Enchanting Pack (Level 80–100 Tables):** Raise `apotheosisReferenceMaxCost = 80` in `[compat]` so mid-game level-45 tables land in *Adept*/*Expert* instead of saturating *Arcane* early.
- **Competitive Uniform Windows:** Set `maxClientTimingAssist = 1.0` in `[difficulty]` so every player on the server shares identical millisecond windows.
