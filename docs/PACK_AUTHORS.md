# Immersive Enchantment: Pack Authors & Datapacks

Immersive Enchantment is data-driven through server **Datapacks** (`enchantment_profiles` and `pattern_sets`), loader **Item Tags** (custom enchanting fuels), and client **Resource Packs** (table textures, sounds, and translations).

> [!IMPORTANT]
> **Namespace Preserved (`immersive_enchanting`):** All datapack folders, built-in motif IDs, built-in theme IDs, and asset paths use the **`immersive_enchanting`** namespace on **both Forge `1.20.1` and NeoForge `1.21.1`** so existing `1.0.x – 1.2.0` packs keep working without renaming directories.

---

## Datapack & Resource-Pack Paths

| Resource | Path | Side & Reload |
| --- | --- | --- |
| **Enchantment Profiles** | `data/<namespace>/immersive_enchanting/enchantment_profiles/<name>.json` | Server (`/reload`) |
| **Pattern Sets** | `data/<namespace>/immersive_enchanting/pattern_sets/<name>.json` | Server (`/reload`) |
| **Enchanting Fuels (`1.20.1` Forge)** | `data/forge/tags/items/enchanting_fuels.json` *(plural `items`)* | Server (`/reload`, `pack_format: 15`) |
| **Enchanting Fuels (`1.21.1` NeoForge)** | `data/c/tags/item/enchanting_fuels.json` *(singular `item`)* | Server (`/reload`, `pack_format: 48`) |
| **Table & Grimoire Textures** | `assets/immersive_enchanting/textures/table/<grimoire_pages\|rune_atlas\|table_overlay>.png` | Client (`F3+T`) |
| **Sound Overrides** | `assets/immersive_enchanting/sounds.json` & `sounds/<ritual\|rune\|table>/*.ogg` | Client (`F3+T`) |
| **Translations** | `assets/immersive_enchanting/lang/<locale>.json` | Client (`F3+T`) |

**Reload Safety:** Every JSON file is validated on load and `/reload`. Malformed files log their exact resource ID and reason at `ERROR` and are skipped individually; out-of-range values clamp with a `WARN` message; and if a reload fails outright, the previous valid index remains active. Active rituals capture an immutable plan and pattern at start, so running `/reload` mid-ritual never corrupts an in-progress session.

---

## 1. Enchantment Profiles (`enchantment_profiles`)

Location: `data/<namespace>/immersive_enchanting/enchantment_profiles/<name>.json`

Profiles customize complexity, partial-downgrade arcane value, pattern set selection, motif weights, hold/chord biases, ritual opt-out, primary protection, and color themes. Every block other than `selector` is optional; a profile overrides **only** the fields it explicitly specifies.

### Complete Example

```json
{
  "priority": 100,
  "selector": {
    "enchantments": [
      "examplemod:storm_binding"
    ]
  },
  "difficulty": {
    "multiplier": 1.2,
    "offset": 5.0,
    "min_tier": 3,
    "max_tier": 5,
    "arcane_value_multiplier": 1.15
  },
  "pattern": {
    "pattern_set": "immersive_enchanting:default",
    "motif_weight_overrides": {
      "immersive_enchanting:echo": 1.4,
      "immersive_enchanting:hold_anchor": 1.2
    },
    "chord_bias": 0.15,
    "hold_bias": 0.1
  },
  "behavior": {
    "enabled": true,
    "protect_as_primary": false
  },
  "presentation": {
    "theme": "immersive_enchanting:storm"
  }
}
```

### Field Reference

- **`priority`** *(integer `-100000 .. 100000`, default `0`)*: Ordering within the same precedence layer (higher wins).
- **`selector`** *(required object)*: All specified criteria must match (**AND** across fields, **OR** within arrays). An empty selector matches nothing and logs a warning; set `"all": true` to match all enchantments.
  - `enchantments`: Array of enchantment IDs (`["minecraft:sharpness", "minecraft:smite"]`).
  - `namespaces`: Array of mod namespaces (`["minecraft", "apothic_enchanting"]`).
  - `rarities`: Array of `"common"`, `"uncommon"`, `"rare"`, `"very_rare"`.
    - *NeoForge `1.21.1` dynamic enchantment weights:* `weight >= 10` → `"common"`, `5..9` → `"uncommon"`, `2..4` → `"rare"`, `<= 1` → `"very_rare"`.
  - `curse`: Boolean (`true` / `false`; checks `Enchantment#isCurse()` on `1.20.1` and `#minecraft:curse` on `1.21.1`).
  - `treasure`: Boolean (`true` / `false`; checks `Enchantment#isTreasureOnly()` on `1.20.1` and `#minecraft:treasure` on `1.21.1`).
  - `all`: Boolean (`true`).
- **`difficulty`**:
  - `multiplier` (`0.0 – 10.0`) & `offset` (`-100.0 – 100.0`): Scale and shift the `0–100` complexity score. Across multi-enchantment offers, multipliers and offsets combine as **arcane-value-weighted averages**.
  - `min_tier` (`0 – 5`) & `max_tier` (`0 – 5`): Clamp the resulting tier. Across multi-enchantment offers, `min_tier` takes the **highest** requested minimum and `max_tier` takes the **highest** allowed maximum (`max(maxTier, minTier)`).
  - `arcane_value_multiplier` (`0.05 – 20.0`): Scales how much budget this enchantment represents during `Frayed` / `Weak` partial downgrade calculations.
- **`pattern`**:
  - `pattern_set`: Resource ID of the `pattern_sets` definition to use when this enchantment is the **primary binding** (fallback: `immersive_enchanting:default`).
  - `motif_weight_overrides`: Map of `"<motif_id>": <factor>` (`0.0 – 100.0`), taken from the primary binding. Multiplies weights of motifs already in the set, or adds motifs not in the set with that weight (`0.0` disables a motif).
  - `chord_bias` (`-1.0 – 1.0`) & `hold_bias` (`-1.0 – 1.0`): Averaged across the bundle (weighted by arcane value). Scales hold/chord motif weights by `1.0 + 2.0 × bias` (`-0.5` or lower removes them; `+1.0` triples their weight).
- **`behavior`**:
  - `enabled` (`true` / `false`): When `false`, any offer containing this enchantment bypasses the ritual and enchants directly (unless gated by a mod via `RitualPlanEvent.deny`, which always takes priority).
  - `protect_as_primary` (`true` / `false`): Protects this enchantment even when rolled as a hidden secondary—it is lowered only after all unprotected secondaries have been lowered and removed, and is **never removed** on a `Frayed` or `Weak` binding.
- **`presentation`**:
  - `theme`: Visual color theme applied when this enchantment is the primary binding. Unknown IDs fall back safely to `immersive_enchanting:arcane`.

### Built-In Themes (`Palette.java`)

| Theme ID | Primary Hex | Secondary Hex | Glyph Hex |
| --- | --- | --- | --- |
| `immersive_enchanting:arcane` *(default)* | `#BD862B` | `#97ADAE` | `#E5C887` |
| `immersive_enchanting:ember` | `#FF8A3D` | `#FFD166` | `#FFB38A` |
| `immersive_enchanting:frost` | `#8FD3FF` | `#E6F7FF` | `#BFE8FF` |
| `immersive_enchanting:tide` | `#3FC1C9` | `#2E86DE` | `#9BE3E8` |
| `immersive_enchanting:verdant` | `#7BD389` | `#C5F277` | `#B6E8BE` |
| `immersive_enchanting:storm` | `#B0C4FF` | `#FFF27A` | `#D8E0FF` |
| `immersive_enchanting:void` | `#B35CFF` | `#FF4FA3` | `#D9A6FF` |

### Profile Precedence Order

Matching profiles fold from least to most specific:

1. **Generic fallback** (`multiplier: 1.0`, `offset: 0.0`, `tiers: 0–5`, `pattern_set: immersive_enchanting:default`, `theme: immersive_enchanting:arcane`)
2. **Bundled profiles** (any file inside the `immersive_enchanting` namespace)
3. **Broad datapack profiles** (`rarities`, `curse`, `treasure`, `all`)
4. **Namespace datapack profiles** (`namespaces`)
5. **Exact datapack profiles** (`enchantments`)
6. **Server configuration multipliers & caps** (`globalDifficultyMultiplier`, `tempoMultiplier`, `eventCountMultiplier`, `timingWindowMultiplier`)

Within the same layer, higher `priority` wins; ties break by lexically greater profile ID (`a:z` overrides `a:a`, logged at debug level). Run `/immersiveenchanting debug enchantment <id>` in-game to verify your exact fold chain.

### Bundled Profiles Inventory (Forge `1.20.1` vs. NeoForge `1.21.1`)

- **Shared on both platforms:**
  - `curses.json`: All curses → `offset: +4.0`, theme `immersive_enchanting:void`.
  - `themes/fire.json` (`ember`), `themes/fortune.json` (`verdant`), `themes/frost.json` (`frost`), `themes/storm.json` (`storm`), `themes/water.json` (`tide`).
- **Platform-specific Apotheosis / Apothic Enchanting profiles (`apotheosis/`):**
  - **Forge `1.20.1` (`apotheosis:*`, 7 files):** `major.json` (`apotheosis:life_mending`, `apotheosis:knowledge` → `min_tier: 3`, `arcane_value_multiplier: 1.25`, `protect_as_primary: true`), `ember.json` (`berserkers_fury`), `frost.json` (`icy_thorns`), `storm.json` (`crescendo`), `tide.json` (`spearfishing`), `verdant.json` (`life_mending`, `natures_blessing`, `growth_serum`, `earths_boon`, `scavenger`), and `void.json` (`obliteration`, `splitting`).
  - **NeoForge `1.21.1` (`apothic_enchanting:*`, 5 files):** `major.json` (`apothic_enchanting:life_mending`, `apothic_enchanting:knowledge_of_the_ages`), `ember.json` (`berserkers_fury`), `frost.json` (`icy_thorns`), `storm.json` (`crescendo_of_bolts`), and `verdant.json` (`life_mending`, `natures_blessing`, `growth_serum`, `boon_of_the_earth`, `scavenger`). *(Upstream Apothic Enchanting `1.6.x` removed `spearfishing`, `obliteration`, and `splitting`.)*

---

## 2. Pattern Sets (`pattern_sets`)

Location: `data/<namespace>/immersive_enchanting/pattern_sets/<name>.json`

Pattern sets define rune counts, BPM, millisecond timing windows, allowed event types, count-in length, and motif pools. Because the server resolves concrete `RitualParams` and sends them in `RitualStartedS2C`, clients **never** need server datapacks installed locally to generate identical charts.

### Form A: Flat Pattern Set

Interpolates `event_count` and `bpm` smoothly across the entire `0..100` complexity score (defaulting to `3` anchors on Tiers `0–1` and `4` anchors on Tiers `2–5` when `anchors` is omitted):

```json
{
  "count_in_beats": 3,
  "event_count": { "min": 20, "max": 44 },
  "bpm": { "min": 95.0, "max": 145.0 },
  "timing_windows_ms": { "perfect": 70, "good": 115, "graze": 165 },
  "allowed_event_types": ["tap", "hold", "chord"],
  "motifs": [
    { "id": "immersive_enchanting:alternating_pair", "weight": 1.0 },
    { "id": "immersive_enchanting:palindrome", "weight": 0.8 },
    { "id": "immersive_enchanting:simple_hold", "weight": 1.0, "min_tier": 2 }
  ],
  "limits": {
    "max_chord_size": 2,
    "max_simultaneous_holds": 1,
    "max_duration_seconds": 25.0
  }
}
```

### Form B: 6-Tier Pattern Set

Specify `"tiers": [ ... ]` with **exact length `6`** (Tiers `0` through `5`). Each tier interpolates across its own complexity slice and may optionally supply a per-tier `"motifs"` array overriding the top-level list. Any omitted tier field inherits from `immersive_enchanting:default` at that same tier.

### Parameter Bounds

| Field | Valid Bounds | Notes |
| --- | --- | --- |
| `count_in_beats` | `2 – 4` (default `3`) | Top-level field |
| `anchors` | `3` or `4` | Omit in flat sets to use `3` on Tiers `0–1` and `4` on Tiers `2–5` |
| `event_count.min` / `max` | `1 – 128` (`min <= max`) | Further capped by server `limits.maxPatternEvents` |
| `bpm.min` / `max` | `40.0 – 240.0` (`min <= max`) | Scaled by server `difficulty.tempoMultiplier` |
| `timing_windows_ms` | `perfect`: `15–250`, `good`: `20–350`, `graze`: `25–450` | Must strictly ascend: `perfect < good < graze` |
| `allowed_event_types` | `"tap"`, `"hold"`, `"chord"` | Taps are always enabled; holds/chords gate motifs containing them |
| `limits.max_duration_seconds` | `5.0 – 60.0` (default `25.0`) | `max_chord_size` is fixed to `2` and `max_simultaneous_holds` to `1` in generator v`1` |

### All 15 Built-In Motifs (`MotifLibrary.java`)

Every motif ID uses the `immersive_enchanting:` prefix. A motif entry in `pattern_sets` may specify `"min_tier": 0..5` to override the motif's default minimum tier.

| Motif ID | Default Min Tier | Min Lanes | Mechanics | Default Weight | Pattern Shape |
| --- | --- | --- | --- | --- | --- |
| `immersive_enchanting:scatter` | `0` | `3` | Tap | `0.6` | 4 taps on random lanes without immediate same-lane repeats (universal fallback) |
| `immersive_enchanting:alternating_pair` | `0` | `3` | Tap | `1.0` | `A B A B` (lengthened to 6 notes from Tier `3+`) |
| `immersive_enchanting:ascending_cascade` | `0` | `3` | Tap | `1.0` | Ordered sweep left-to-right across 3 or 4 neighboring lanes |
| `immersive_enchanting:descending_cascade` | `1` | `3` | Tap | `1.0` | Ordered sweep right-to-left across 3 or 4 neighboring lanes |
| `immersive_enchanting:pulse` | `1` | `3` | Tap | `0.7` | One lane struck 3 times a full beat apart, answered on another lane |
| `immersive_enchanting:echo` | `1` | `3` | Tap | `1.0` | Short phrase repeated after a 1-unit rest (`A B · A B`, or 3-note phrase from Tier `3+`) |
| `immersive_enchanting:palindrome` | `1` | `3` | Tap | `0.8` | Symmetric `A B C B A` arch |
| `immersive_enchanting:mirrored_cascade` | `2` | `3` | Tap | `0.9` | Sweep up and back down without repeating the turning lane (`I II III IV III II`) |
| `immersive_enchanting:left_right_split` | `2` | `4` | Tap | `0.8` | Both left lanes, a breath, then both right lanes (or mirrored) |
| `immersive_enchanting:center_cross` | `2` | `4` | Tap | `0.8` | Inner pair then outer pair (`II III I IV`), or outer then inner |
| `immersive_enchanting:simple_hold` | `2` | `3` | **Hold** + Tap | `1.0` | One sustained hold followed by an answering tap on another lane |
| `immersive_enchanting:hold_anchor` | `3` | `3` | **Hold** + Taps | `1.0` | Sustained hold on one lane while 3 taps dance across free lanes |
| `immersive_enchanting:chord_pulse` | `3` | `3` | **Chord** + Tap | `0.9` | Two-lane chord, single tap on a third lane, then the same chord again |
| `immersive_enchanting:syncopated_echo` | `3` | `3` | Tap | `0.8` | Off-beat half-step pairs (`A A · B B`) |
| `immersive_enchanting:chord_cascade` | `4` | `3` | **Chords** + Taps | `0.8` | Two-lane chord, two single taps, then a closing chord on those two tapped lanes |

---

## 3. Custom Enchanting Fuel Tags

The Living Grimoire shoulder sockets accept any item allowed by the underlying `EnchantmentMenu` fuel slot, which checks the loader's standard enchanting-fuel item tag:

- **Forge `1.20.1` (`#forge:enchanting_fuels`, plural `tags/items`):**
  `data/forge/tags/items/enchanting_fuels.json`
- **NeoForge `1.21.1` (`#c:enchanting_fuels`, singular `tags/item`):**
  `data/c/tags/item/enchanting_fuels.json`

```json
{
  "replace": false,
  "values": [
    "minecraft:amethyst_shard"
  ]
}
```

---

## 4. Resource Pack Customization

- **Table & Grimoire Textures (`assets/immersive_enchanting/textures/table/`):**
  - `grimoire_pages.png`: Open parchment spread, bookmark ribbons, and wax relief seal.
  - `rune_atlas.png`: High-resolution table glyph and ornament atlas.
  - `table_overlay.png`: Cradle recess, rim trim, and right-shoulder fuel sockets (players using custom 3D enchanting table block models can also disable this overlay via `showDecorativeShell = false`).
- **Classic Screen Panels:** Screen-mode overlays sample Minecraft's own container textures (`VanillaGui`), so GUI resource packs restyle them automatically.
- **Audio (`assets/immersive_enchanting/sounds.json`):** `20` sound events across `ritual.*` (`begin`, `count_tick`, `success`, `perfect`, `frayed`, `failure`), `rune.*` (`perfect`, `good`, `graze`, `miss`, `stray`, `hold_pulse`, `hold_release`), and `table.*` (`place_item`, `place_book`, `seat_fuel`, `take`, `page`, `bookmark`, `seal`), each paired with a `immersive_enchanting.subtitle.*` translation key.
