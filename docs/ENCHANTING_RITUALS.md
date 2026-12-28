# Immersive Enchantment: Enchanting Rituals

Every ritual in Immersive Enchantment begins with the **exact enchantment bundle** the table rolled for your chosen offer. Your timing during the rune-weaving ritual determines your `0–100` binding score, which selects an **Outcome Band**—preserving the full roll, keeping a partial arcane budget, or failing to bind.

---

## Anatomy of a Ritual

### 1. Overhead Lock & Count-In
In Living Grimoire mode, the camera finishes moving to its overhead pose and locks completely still **before** the client sends `StartRitualC2S` to the server. Once started:

- **Count-in (`3` beats by default; `2–4` in custom pattern sets):** Three rhythmic ticks pulse on the table and contacts so you feel the exact tempo before the first rune arrives.
- **Free count-in cancel:** Pressing `Esc` during the count-in (up to `countInMs + 500 ms` server round-trip allowance) cancels the ritual immediately at **zero XP or fuel cost** and without advancing your enchanting seed.

### 2. Runes: Taps, Holds & Chords
Runes travel along **3 lanes** (Tiers `0–1`: Left `A` ▲, Up `W` ●, Right `D` ✦) or **4 lanes** (Tiers `2–5`: Left `A` ▲, Down `S` ◆, Up `W` ●, Right `D` ✦) toward hollow target outlines along the brass timing line:

![Circular Radial ritual mode binding Looting II with four shaped rune anchors and 100 percent accuracy](/screenshots/docs/immersive-enchantment/radial-rune-channel-ritual.webp "In classic Radial screen mode, runes travel outward from the central sigil to four shaped anchors on the binding ring.")

- **Tap (`TAP`, all tiers):** Press the matching lane key as the filled rune meets its hollow target outline.
- **Hold (`HOLD`, Tier 2 *Adept* and above):** Press when the head rune arrives, keep the key held while its ribbon feeds into the target, and release at the end cap.
  - The start press is judged with normal tap windows.
  - Releasing within the `Graze` window before the tail ends—or at any time after the tail reaches the target—completes the hold with the **worse** of your start and release judgements (releasing at or after `endMs` counts as a `Perfect` release, so holding slightly past the end never penalizes you).
  - Releasing too early breaks the hold (`brokenHolds++`, resets combo to `0`), scoring **`Graze`** if you sustained at least `50%` of the hold's duration or **`Miss`** if less than `50%`. A dropped hold counts as a single event, never a cascade of misses.
- **Chord (`CHORD`, Tier 3 *Expert* and above):** Two runes joined by a horizontal link bar arrive together on two distinct lanes.
  - Each lane is matched against the timing window independently, and the chord takes the **worse** of the two judgements.
  - If both keys are pressed within `Graze` of the beat, but more than `chordToleranceMs = max(goodMs, 60 ms)` apart from each other, the chord is capped at **`Graze`**.
  - Pressing only one of the two lanes scores **`Graze`** (`CHORD_PARTIAL`); pressing neither scores **`Miss`**.
- **Stray Presses & Key-Repeat Protection:**
  - Pressing a lane when no unjudged event on that lane lies within `±grazeMs` counts as a **stray** (`strays++`): it resets your current combo and slightly lowers stability.
  - Holding a key down ignores OS key-repeat events (`down[lane]` guard), so holding a key never accidentally triggers strays or double-binds two notes.

---

## Timing Judgements & Final Score Formula

Both client (for instant visual/audio feedback) and server (authoritatively from your input timestamps) run the exact same deterministic `ScoreEngine`.

### Timing Judgements

| Judgement | Accuracy Credit | Combo Effect | Visual Cue |
| --- | --- | --- | --- |
| **Perfect** | `1.00` (`100%`) | `+1` combo | Brightest lane wash + 4 crisp cardinal ticks on contact |
| **Good** | `0.78` (`78%`) | `+1` combo | Clean lane glow + lit contact rim |
| **Graze** | `0.45` (`45%`) | `+1` combo (unless early hold break) | Subdued glow + broken arc mark |
| **Miss** | `0.00` (`0%`) | Resets combo to `0` | Damped crimson pulse + cross mark |

### Final Score (`0 – 100`)

For a pattern of `N` total rune events, your final score blends **Accuracy (75%)**, **Best Combo (15%)**, and **Stability (10%)**:

```text
accuracy   = (1.00 × perfect + 0.78 × good + 0.45 × graze) / N × 100
comboScore = (longestCombo / N) × 100
stability  = max(0, 100 - 160 × (miss / N) - 80 × (brokenHolds / N) - 30 × min(1, strays / N))

finalScore = clamp(0.75 × accuracy + 0.15 × comboScore + 0.10 × stability, 0, 100)
```

- Because **Best Combo** is only `15%` of the score, a single early miss in the middle of an otherwise clean run never ruins your binding.
- The on-screen integer score uses `floor(finalScore)` (`ScoreResult#displayScore`), so a displayed `80` always means you genuinely reached `80.0+`.

---

## Complexity Calculation & The Six Difficulty Tiers

Before you commit to an offer, the table shows a 6-step complexity mark (`◆◆◆◆◇◇`) and tier name (*Initiate* through *Arcane*) whenever `previewRitualDifficulty = true` on the server and `showOfferComplexity = true` on the client. This reveals difficulty only, never the names of hidden secondary enchantments.

### How Complexity (`0 – 100`) Is Computed

The server evaluates the actual planned enchantment bundle (`DifficultyCalculator`):

1. **Power Factor (`0.0 – 2.0`, up to `38` pts):** `power = clamp(displayedRequirement / referenceMaxCost, 0, 2)` (`30` for vanilla tables; `50` by default for Apotheosis / Apothic Enchanting). Contributes `28 × min(power, 1) + 10 × max(power - 1, 0)`.
2. **Level Factor (up to `22` pts):** Each enchantment's rolled level normalized across `[minLevel, maxLevel]` (single-level enchantments use `clamp((level - 1) / 4, 0.15, 1.0)`), combined monotonically via `strongest(xs) = clamp(max + 0.25 × (sum - max), 0, 1)` so an extra low-level secondary enchantment never makes an offer *easier*.
3. **Rarity Factor (up to `20` pts):** Combined via `strongest(xs)` using rarity weights:
   - `Common = 0.00` (1.21.1 weight `>= 10`)
   - `Uncommon = 0.30` (1.21.1 weight `5 – 9`)
   - `Rare = 0.65` (1.21.1 weight `2 – 4`)
   - `Very Rare = 1.00` (1.21.1 weight `<= 1`)
4. **Multi-Enchantment Factor (up to `15` pts):** `15 × clamp((count - 1) / 3, 0, 1)`.
5. **Special Factor (up to `5` pts):** `5 × clamp((anyTreasure ? 0.6 : 0) + (anyCurse ? 0.4 : 0), 0, 1)`.
6. **Offer Slot Bonus (up to `3` pts):** `+1.5 × offerIndex` (`0.0`, `1.5`, or `3.0` for slots I, II, III).

Datapack profile multipliers/offsets (weighted by each enchantment's arcane value), `RitualPlanEvent` modifiers, and `globalDifficultyMultiplier` scale this base score, and profile `min_tier` / `max_tier` bounds clamp the result into one of six tiers:

| Tier | Name | Complexity Score | Lanes (Keys) | Runes (Default) | Tempo (BPM) | Windows: Perfect / Good / Graze (ms) | Mechanics |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `0` | **Initiate** | `0.00 – 19.99` | `3` (`A W D`) | `12 – 16` | `80 – 90` | `±95 / ±145 / ±200` | Taps only |
| `1` | **Apprentice** | `20.00 – 34.99` | `3` (`A W D`) | `16 – 22` | `90 – 100` | `±85 / ±135 / ±185` | Taps only |
| `2` | **Adept** | `35.00 – 49.99` | `4` (`A S W D`) | `22 – 30` | `100 – 115` | `±75 / ±120 / ±170` | Taps + **Holds** |
| `3` | **Expert** | `50.00 – 64.99` | `4` (`A S W D`) | `28 – 38` | `115 – 130` | `±70 / ±110 / ±155` | Taps + Holds + **Chords** |
| `4` | **Master** | `65.00 – 79.99` | `4` (`A S W D`) | `36 – 48` | `130 – 145` | `±60 / ±100 / ±145` | Dense Taps, Holds & Chords |
| `5` | **Arcane** | `80.00 – 100.00` | `4` (`A S W D`) | `44 – 60` | `145 – 160` | `±55 / ±90 / ±130` | Peak speed Taps, Holds & Chords |

> [!TIP]
> Rune counts and BPM interpolate smoothly across your exact score within each tier, and timing windows are further scaled by the server's `timingWindowMultiplier` and your `timingAssist` setting (up to `maxClientTimingAssist`, `1.25×` by default).

---

## Outcome Bands & Partial Downgrade Rules

![Frayed Binding result receipt showing Score 72, Power III and Unbreaking III weakened to II, and Flame kept](/screenshots/docs/immersive-enchantment/frayed-binding-imperfection-tooltip.webp "A Frayed Binding receipt spells out every kept, weakened, and lost enchantment alongside your score and spent resources.")

| Score (Default) | Outcome Band | Arcane Value Retained | What Binds to Your Item |
| --- | --- | --- | --- |
| `90 – 100` | **Perfect Binding** | `100%` | Full rolled enchantment bundle + celebratory audio/visual flourish & *Perfect Binding* advancement |
| `80 – 89` | **Stable Binding** | `100%` | Full rolled enchantment bundle |
| `65 – 79` | **Frayed Binding** | `75%` (`frayedRetention`) | Weakened bundle: secondary levels drop or extra enchantments slip away |
| `50 – 64` | **Weak Binding** | `45%` (`weakRetention`) | Heavily weakened bundle; primary clue enchantment still survives |
| `35 – 49` | **Failed Binding** | `0%` | Nothing binds; item remains unenchanted and unharmed |
| `0 – 34` | **Shattered Binding** | `0%` | Nothing binds; item remains unenchanted and unharmed |

### How Arcane Value & Downgrades Work

When a ritual finishes in **Frayed** or **Weak**, `ArcaneValue` computes each rolled enchantment's worth at every level from `minLevel` up to its rolled level:

```text
rawValue(level) = rarityScale × (0.6 × clamp(minCost(level), 1, 150) + 10 × (level - minLevel + 1)) × arcaneValueMultiplier
```

*(where `rarityScale` is `1.0`, `1.35`, `1.75`, or `2.25` from Common to Very Rare, forced strictly increasing per level so dropping one level always refunds budget).*

`DowngradeResolver` then trims the bundle step-by-step until the remaining value fits inside `retention × totalPlanValue` in this exact priority order:

1. **Lower highest-level secondary enchantments** by `1` level at a time (ties break by higher current value, then alphabetically by enchantment ID).
2. Once all secondary enchantments reach their minimum level, **remove lowest-value secondary enchantments** one by one (ties break alphabetically by ID).
3. **Lower protected secondary enchantments** (`protect_as_primary: true` in datapack profiles, such as Apotheosis / Apothic *Life-Mending* and *Knowledge of the Ages*) by `1` level at a time.
4. **Lower the Primary Binding** (the enchantment shown as the offer's public clue) by `1` level at a time down to its minimum level.

> [!IMPORTANT]
> **Primary Protection Guarantee:** On any **Frayed** or **Weak** binding, the offer's **Primary Binding** (and any `protect_as_primary` entry) is **never removed**—it always survives at least at its minimum level (`minLevel`, normally `I`).

### Special Cases: Curses & Infusions

- **Curses:** Bundled `curses.json` adds `+4.0` complexity offset and tints curse-clued rituals with the purple `immersive_enchanting:void` theme. During partial downgrades, curses obey the exact same rules as normal enchantments: a hidden secondary curse can be lowered or stripped away, whereas a curse that was itself the primary clue survives at minimum level.
- **Apotheosis / Apothic Enchanting Infusions:** Table infusion recipes transform the target item into a new item rather than applying a list of enchantments, so they cannot be applied partially. Infusions require a **Stable** or **Perfect** binding (`80+` by default); scoring below `fullRewardScore` leaves the item untransformed, plays the failure cue rather than victory effects, and applies the server's failure cost policy.

---

## Costs, Abandonment & Expiry

- **Requirement vs. Debit:** Just like vanilla Minecraft, an offer displaying *Requires level 30* requires you to be at least level 30, while actually spending **1, 2, or 3 experience levels and 1, 2, or 3 fuel** for offers I, II, and III (or exact **experience points + fuel** on Apotheosis / Apothic Enchanting tables).
- **Failure & Abandonment Policy (`[costs]`):**
  - By default (`failureCostMode = FULL`, `advanceSeedOnFailure = true`), a **Failed**, **Shattered**, or **Abandoned** ritual consumes the same XP and fuel as a successful one and advances your enchanting seed so difficult offers cannot be retried or rerolled for free.
  - Server owners can set `failureCostMode` to `LAPIS_ONLY` (spends fuel only, keeps XP) or `NONE` (free failures), and toggle `advanceSeedOnFailure = false` in [Configuration](CONFIGURATION.md#costs).
- **What Counts as Abandoning:**
  - Leaving **during setup or during the count-in** (before the first rune is due, `+500 ms` latency allowance) is **always free**.
  - Once the first rune arrives, confirming `Esc` (two fresh `Esc` presses within `3` seconds), closing the container, having the table broken, disconnecting, or letting the session expire (`patternEnd + grazeWindow + sessionGraceSeconds + 2s`, where `sessionGraceSeconds` defaults to `5s`) settles the ritual as an abandoned failure.
  - If the enchanting table screen closed before the result arrived, the complete receipt—outcome band, fate of each enchantment, and resources spent—is printed directly to your chat box.
