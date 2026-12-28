# Immersive Enchantment

**Minecraft 1.20.1 (Forge · Java 17) & Minecraft 1.21.1 (NeoForge · Java 21)**

Upgrading an existing installation? Follow the [pack and world upgrade guide](docs/UPGRADE.md). Full player, server-admin, and pack-author guides live in [`docs/`](docs/README.md).

The enchanting table becomes a **living grimoire** in world space while keeping Minecraft's real table block, menu,
inventory and enchanting economy underneath. Lay an item onto the table's near cradle, seat lapis (or any
`#forge:enchanting_fuels` on Forge 1.20.1 / `#c:enchanting_fuels` on NeoForge 1.21.1) into the three shoulder sockets, choose one of the three embossed bookmarks on the open
grimoire, and press its relief seal. The camera arcs overhead and locks still before the first beat; three or four
threads of light unspool from the book to the item, and hollow targets stay visible across the item and its enchanted glint.

The table still decides *what magic was rolled*. Your ritual decides *how cleanly it binds*.

- Play well and you get exactly the enchantments the table rolled, never more.
- Play imperfectly and the same roll binds weaker: levels drop, and secondary enchantments slip away.
- Fail and nothing binds.
- A ritual never swaps in an enchantment that was not rolled.
- Nearby players see only the sanitized item, the articulated book, calm ambient magic and the coarse applied/unbound
  binding — lanes, strikes, clues, sockets, grades and scores stay private.

Any enchantment the table can roll works automatically, including enchantments from other mods, with no
integration required.

## Playing

1. **Walk up and place materials.** Targeting a supported enchanting table gives a subdued edge highlight without
   pulling your camera. Right-clicking opens the three-quarter working view (a clear held item or fuel may place
   directly in that gesture). Select items with the hotbar strip, number keys `1–9`, mouse wheel, or the optional
   materials drawer (`E` / inventory key), then act on the cradle or fuel sockets. Right-click seats or takes one fuel
   unit; Shift-click quick-transfers a stack.
2. **Read the book.** Choose a numbered row on the left. The pips show ritual difficulty. The right page separates
   the level requirement from the charge. For example, a level 30 offer with an orb x3 and lapis x3 requires level
   30 and spends three experience levels and three lapis. Hover for units. Apotheosis can charge experience points.
   Read the failure terms below the book. Use **Read** for a larger view, then select **Seal** to start.
3. **Watch the brass line.** Esc cancels freely during count-in. Press the key below the matching shape as the
   smaller filled rune enters its hollow target. Hold until the ribbon ends for long notes and press both keys for
   linked notes. Three lanes use A, W, D. Four use A, S, W, D. The labels follow your bindings.
4. **Check the feedback.** A pressed key sinks slightly. Perfect adds four ticks, Good lights the rim, Graze
   adds a broken arc and Miss adds a cross. Practice uses the same timing without spending materials or binding an item.
5. **Inspect the result.** Wait for the server receipt. Read each enchantment and the actual amount spent on the
   left and the score breakdown on the right. Scroll for longer lists. **Take Item** or Enter collects the item
   after the 600 ms guard. **Back to offers** leaves it in the cradle. If inventory is full, make room and retry.

**Keyboard-only controls:** `1–9` choose hotbar sources, inventory key toggles the materials drawer, `Tab` / `Shift+Tab`
cycle table landmarks (cradle, sockets, bookmarks, seal, extra actions), `Up`/`Down` move among bookmarks, `Enter` acts
(`Ctrl+Enter` for one fuel unit, `Shift+Enter` for stack), `M` toggles the reading magnifier, `V` switches between
Living Grimoire and classic Screen view before play, and `Esc` backs out one layer at a time.

The default binding keys are **A S W D** left-to-right (Bind Rune: Left, Down, Up, Right; 3-lane rituals use **A W D**).
Change them under *Options > Controls > Immersive Enchantment* (including mouse buttons); keycaps always show your
actual bindings.

Pressing Esc after the first rune has arrived asks for a fresh second press within 3 seconds (a held Esc does not
confirm). Abandoning counts as a failed binding, as does closing the table, disconnecting, or letting the ritual time
out. When the table closes mid-ritual, its outcome — the binding, what happened to each enchantment and what was
consumed — is written to chat.

### Complexity

Harder offers produce harder rituals: more runes, a faster tempo, tighter timing, and holds (from tier 2) and chords
(from tier 3). Complexity comes from the enchantments actually rolled: the offer's level, each enchantment's rolled
level within its range, its rarity, how many enchantments the offer holds, and whether any is a treasure or a curse.
On the vanilla enchanting screen, hovering an offer shows its ritual tier under the clue (*Ritual: Expert ◆◆◆◆◇◇*),
and a small gauge sits beside each offer. This reveals difficulty only, though a harder ritual does hint that more magic is hidden in the offer.

| Tier | Name | Runes | Tempo (BPM) | Windows Perfect / Good / Graze (ms) |
|---|---|---|---|---|
| 0 | Initiate | 12-16 | 80-90 | ±95 / ±145 / ±200 |
| 1 | Apprentice | 16-22 | 90-100 | ±85 / ±135 / ±185 |
| 2 | Adept | 22-30 | 100-115 | ±75 / ±120 / ±170 |
| 3 | Expert | 28-38 | 115-130 | ±70 / ±110 / ±155 |
| 4 | Master | 36-48 | 130-145 | ±60 / ±100 / ±145 |
| 5 | Arcane | 44-60 | 145-160 | ±55 / ±90 / ±130 |

### Outcomes

The final score is `accuracy × 0.75 + best combo × 0.15 + stability × 0.10` (each out of 100). A single early miss
does not ruin a run.

| Score | Binding | Keeps |
|---|---|---|
| 90-100 | Perfect | the full roll, with prestige effects |
| 80-89 | Stable | the full roll |
| 65-79 | Frayed | 75% of the roll's arcane value |
| 50-64 | Weak | 45% of the roll's arcane value |
| 35-49 | Failed | nothing |
| 0-34 | Shattered | nothing |

A partial binding lowers the highest-level secondary enchantments first, then removes secondaries. The **primary
binding**, the enchantment the offer showed as its clue, is weakened last and always survives a Frayed or Weak
binding at least at its minimum level.

**Costs.** Any resolved ritual costs the offer's normal price: in vanilla, one to three levels and lapis for offers
one to three, with the displayed level as a requirement only. By default a failed ritual costs the same and rerolls
your offers, so hard offers cannot be retried for free (see `failureCostMode`). Cancelling during the count-in is
always free.

### Practice

`/ritualpractice [tier]` launches a client-only practice ritual (tier 0-5, default 2) using the real patterns and
scoring. Standing near an enchanting table starts a labeled **Table Rehearsal** right on the physical table with the
same camera, tracks and item reactions (using your held item or a practice sword); away from a table or in Screen mode
it opens the standalone practice screen. Nothing is enchanted, spent, or shown to other players.

## Accessibility & Presentation

Nothing depends on sound, color, or camera motion. Every lane has its own rune shape (triangle, diamond, circle, star)
as well as a color; the item's silhouette glow works with particles minimal and shaders off; and the camera is always
completely frozen during count-in and timed play. The client config (`immersive_enchanting-client.toml`) preserves all
existing keys and adds presentation and comfort controls:

| Option | Default | Effect |
|---|---|---|
| `tablePresentation` | `AUTO` | `AUTO` (Living Grimoire on supported tables), `CINEMATIC` (prefer world table with obstruction notice), or `SCREEN` (classic screen mode) |
| `cameraMode` | `SMOOTH` | `SMOOTH` (eased glides), `INSTANT` (still snap poses), or `NO_CAMERA` (eye-level or screen fallback) |
| `reactionIntensity` | 1.0 | scales item-surface hit/miss glow intensity (0.25-1.5) |
| `reducedFlash` | false | softens peak glow changes while preserving relative grade brightness and shapes |
| `showFirstPersonHand` | true | brief translucent skin-matched placement sleeve during setup gestures (cleared before count-in) |
| `showDecorativeShell` | true | table rim overlay, cradle recess and socket metalwork (disable for custom table remodel packs) |
| `ritualLayout` | `RADIAL` | `RADIAL` or `CLASSIC_LANES` for classic screen / screen practice mode (does not disable `AUTO` world mode; mid-song fallback always uses linear lanes) |
| `approachTimeMultiplier` | 1.0 | how long runes are visible before their binding time (0.5-2.0); timing unchanged |
| `backgroundDim` | 0.55 | dimming of the enchanting screen behind the ritual (screen mode) |
| `showNumericScore` / `showTimingLabels` | true | score, combo and accuracy text; judgement words outside the item/contact area |
| `showOfferComplexity` | true | the 6-step complexity mark beside offers |
| `reducedMotion` | false | instant static poses, no floating bob, motes, sleeve motion or shards |
| `screenShake` | false | small screen-mode jolt on a miss (never moves the world camera) |
| `highContrastRunes` | false | white runes with crisp dark outlines |
| `colorblindSafeMode` | true | Okabe-Ito palette (off: violet, cyan, gold, rose) |
| `ritualSoundVolume` | 1.0 | ritual and table gesture sounds |
| `metronomeCue` | false | a tick on every beat, not only during the count-in |
| `timingAssist` | 1.0 | widen your timing windows up to 1.5×; the server caps it (`maxClientTimingAssist`) |

## Server configuration

`serverconfig/immersive_enchanting-server.toml` is per world and synced to clients.

| Section | Option | Default | Notes |
|---|---|---|---|
| general | `enabled` | true | master switch; off = vanilla enchanting |
| | `ritualsForItems`, `ritualsForBooks` | true | which targets need a ritual |
| | `previewRitualDifficulty` | true | offer complexity gauge and tooltip line |
| difficulty | `globalDifficultyMultiplier` | 1.0 | scales every complexity score |
| | `tempoMultiplier`, `eventCountMultiplier`, `timingWindowMultiplier` | 1.0 | independent scaling |
| | `maxClientTimingAssist` | 1.25 | 1.0 gives everyone identical windows |
| | `vanillaReferenceMaxCost` | 30 | displayed level that counts as full power at a vanilla table |
| outcome | `perfectScore`, `fullRewardScore`, `frayedScore`, `weakScore`, `failureScore` | 90, 80, 65, 50, 35 | must descend; invalid settings are logged and replaced by the defaults |
| | `frayedRetention`, `weakRetention` | 0.75, 0.45 | arcane value kept by partial bindings |
| costs | `failureCostMode` | `FULL` | `FULL`, `LAPIS_ONLY` or `NONE` for failed and abandoned rituals |
| | `advanceSeedOnFailure` | true | failures reroll the offers |
| limits | `maxPatternEvents`, `maxRitualDurationSeconds`, `sessionGraceSeconds` | 96, 25, 5 | hard caps |
| bypass | `creativeBypass` | false | creative players enchant instantly |
| | `allowServerBypassPermission` | true | players with permission `immersive_enchanting.bypass_ritual` enchant instantly |
| compat | `serverGuardVanillaEnchantButton` | true | refuse direct enchant-button packets while a ritual is required |
| | `vanillaCompatibleMenus` | [] | class names of `EnchantmentMenu` subclasses that keep vanilla selection and clicks |
| | `apotheosisReferenceMaxCost` | 50 | full-power level for Apotheosis tables |
| debug | `verboseLogging` | false | log adapter choice, profiles, complexity and session transitions at INFO |

## Datapacks

Profiles and pattern sets are server data, reloaded with `/reload`. A malformed file is reported in the log with its
id and skipped; if a reload fails outright, the previous data stays active.

### Enchantment profiles

`data/<namespace>/immersive_enchanting/enchantment_profiles/<name>.json`. Every field is optional; a profile changes
only what it sets.

```json
{
  "priority": 100,
  "selector": { "enchantments": ["examplemod:storm_binding"] },
  "difficulty": { "multiplier": 1.2, "offset": 5.0, "min_tier": 3, "max_tier": 5, "arcane_value_multiplier": 1.15 },
  "pattern": {
    "pattern_set": "immersive_enchanting:default",
    "motif_weight_overrides": { "immersive_enchanting:echo": 1.4, "immersive_enchanting:hold_anchor": 1.2 },
    "chord_bias": 0.15,
    "hold_bias": 0.1
  },
  "behavior": { "enabled": true, "protect_as_primary": false },
  "presentation": { "theme": "immersive_enchanting:arcane" }
}
```

- **Selector**: `enchantments` (ids), `namespaces`, `rarities` (`common`, `uncommon`, `rare`, `very_rare`), `curse`,
  `treasure`, and `all: true`. Every criterion given must match; within a list, any entry matches. An empty selector
  matches nothing.
- **difficulty**: `multiplier` (0-10) and `offset` (-100 to 100) adjust the 0-100 complexity score; `min_tier` and
  `max_tier` clamp it; `arcane_value_multiplier` changes how much the enchantment is worth when a partial binding
  decides what to keep.
- **pattern**: `pattern_set` and `motif_weight_overrides` are taken from the primary binding's profile, while the
  biases are averaged across the bundle. Overrides multiply the weight of motifs already in the set; a motif not in
  the set is added with that weight. Biases range from -1 to 1: -1 removes motifs containing holds or chords, and 1
  triples their weight.
- **behavior**: `enabled: false` makes offers containing the enchantment enchant directly, without a ritual.
  `protect_as_primary: true` makes a secondary enchantment as hard to lose as the primary binding.
- **presentation**: `theme` tints the ritual. Built-in themes: `arcane` (the default), `ember`, `frost`, `tide`,
  `verdant`, `storm` and `void`, all in the `immersive_enchanting` namespace. Unknown themes fall back to `arcane`.

In a bundle of several enchantments, multipliers and offsets are averaged, weighted by each enchantment's arcane
value. The minimum tier is the highest requested and the maximum tier the highest allowed.

**Precedence.** Matching profiles apply from least to most specific, each overriding only the fields it sets:

1. the generic fallback (used for any enchantment no profile names);
2. bundled profiles, meaning anything in the `immersive_enchanting` namespace (this mod's own files);
3. profiles with broad selectors (rarity, curse, treasure, `all`);
4. profiles with namespace selectors;
5. profiles naming exact enchantments;
6. then the server configuration's multipliers and caps.

Within one layer, a higher `priority` applies later and wins. Equal priorities apply in id order, so the lexically
greater id wins; ties are logged at debug level. `/immersiveenchanting debug enchantment <id>` shows exactly which
profiles matched and the result.

### Pattern sets

`data/<namespace>/immersive_enchanting/pattern_sets/<name>.json`. The built-in `immersive_enchanting:default` (the
tier table above) is always available. A set has either the **flat** form, whose values apply at every tier with
runes and tempo interpolated across the whole 0-100 complexity range:

```json
{
  "event_count": { "min": 20, "max": 44 },
  "bpm": { "min": 95.0, "max": 145.0 },
  "timing_windows_ms": { "perfect": 70, "good": 115, "graze": 165 },
  "allowed_event_types": ["tap", "hold", "chord"],
  "motifs": [ { "id": "immersive_enchanting:alternating_pair", "weight": 1.0 },
              { "id": "immersive_enchanting:palindrome", "weight": 0.75 } ],
  "limits": { "max_chord_size": 2, "max_simultaneous_holds": 1, "max_duration_seconds": 25.0 }
}
```

The flat form may also set `anchors` (3 or 4); otherwise rituals use three anchors below tier 2 and four from tier 2.

The **tiered** form is `"tiers": [ ... ]`: exactly six objects with the same fields plus `anchors` and an optional
per-tier `motifs` list. Values interpolate within each tier. Top-level `motifs`, `limits` and `count_in_beats` (2-4,
default 3) apply to both forms. Missing fields take the default set's values for the same tier; in the flat form,
tier 3's. Chords always use two lanes, and at most one hold is active at a time in this version.

Motifs (id prefix `immersive_enchanting:`), with the lowest tier they appear at:

| Motif | Tier | Notes | Motif | Tier | Notes |
|---|---|---|---|---|---|
| `scatter` | 0 | always-available fallback | `mirrored_cascade` | 2 | up and back |
| `alternating_pair` | 0 | A B A B | `left_right_split` | 2 | needs 4 anchors |
| `ascending_cascade` | 0 | sweep I → IV | `center_cross` | 2 | needs 4 anchors |
| `descending_cascade` | 1 | sweep IV → I | `simple_hold` | 2 | hold |
| `pulse` | 1 | one anchor repeated | `hold_anchor` | 3 | hold while tapping others |
| `echo` | 1 | a phrase repeated | `chord_pulse` | 3 | chords |
| `palindrome` | 1 | A B C B A | `syncopated_echo` | 3 | off-beat pairs |
| | | | `chord_cascade` | 4 | chords |

A motif entry may set `"min_tier"` to override its tier. Unknown motif ids are ignored with a warning.

## Commands

Operators (permission level 2); output can reveal hidden enchantments:

- `/immersiveenchanting debug offer [0-2]`: adapter, true costs, planned enchantments, complexity breakdown,
  pattern set and theme for the open table.
- `/immersiveenchanting debug enchantment <id> [level]`: matched profiles in precedence order, the resolved
  profile, arcane values by level, and a sample complexity.
- `/immersiveenchanting debug pattern <tier> [seed]`: a generated pattern's shape and events.
- `/immersiveenchanting session inspect <player>` / `session abort <player>`: an abort is always free.

Client: `/ritualpractice [tier]`.

## Compatibility

- **Enchantment mods** need nothing: whatever the table rolls is used as-is, including custom applicability,
  enchantability, compatibility rules (for example Universal Enchants), datapack-defined 1.21.1 enchantments, and
  `#forge:enchanting_fuels` (Forge 1.20.1) / `#c:enchanting_fuels` (NeoForge 1.21.1).
  Unknown enchantments get a generic profile from their rarity (derived from enchantment weight on 1.21.1), level
  range and cost curve.
- **Enchanting-screen mods** keep working. The vanilla screen is never replaced; screens that subclass or replace it
  over a supported menu are handled when they send their enchant click, so their layout is never guessed.
- **Easy Magic** (Forge 1.20.1: Easy Magic 8.x, tested with 8.0.1; NeoForge 1.21.1: Easy Magic 21.1.x, tested with
  21.1.4 + Puzzles Lib 21.1.66): dedicated adapter with full Living Grimoire support. Persistent table inventory is
  honored, Easy Magic's floating item renderer is cleanly suppressed while owned to prevent duplicate items, Easy
  Magic's clue projection (`ModEnchantmentMenu#clues` on 1.21.1) is surfaced on the grimoire pages, and the reroll
  action (button 4) is exposed on the table's left shoulder medallion with its catalyst count without ever triggering
  a ritual.
- **Apotheosis 7.x (Forge 1.20.1) & Apothic Enchanting 1.6.x (NeoForge 1.21.1)** (Forge tested with Apotheosis 7.4.8,
  Placebo 8.6.3, Apothic Attributes 1.3.7; NeoForge tested with Apothic Enchanting 1.6.4, Placebo 9.9.4, Apothic
  Attributes 2.11.0, Patchouli 1.21.1-93): dedicated adapter with full Living Grimoire support. Offers come from
  Apotheosis / Apothic Enchanting's own selection; Eterna, Quanta, Arcana and Clues display in the table status strip;
  exact XP-point costs display on the grimoire page; its advancement trigger receives the table stats. Level caps and
  treasure status come from the mod's configuration. Infusion recipes need a full (Stable or Perfect) binding; a partial
  binding is charged as a failure and leaves the item unchanged without playing a victorious finish. Bundled ritual
  themes cover the target version's enchantments (`apotheosis:*` on 1.20.1; `apothic_enchanting:*` on 1.21.1), with
  Life-Mending and Knowledge of the Ages marked Expert or harder and protected as primary.
- **Other enchanting blocks and custom adapters** retain safe menu-specific screen interception unless they opt into
  world presentation through `EnchantingContextAdapter#tablePresentation` and `supportsPhysicalTableClient`.
- Clients need the mod: the network channel is required on both sides.

## Java API

The supported integration package remains `com.otectus.immersiveenchanting.api`.

Register adapters (and vanilla-compatible menu classes) during mod construction or `FMLCommonSetupEvent`, on both
sides:

```java
ImmersiveEnchantingApi.registerAdapter(new MyTableAdapter());
ImmersiveEnchantingApi.registerVanillaCompatibleMenu("com.example.MyEnchantmentMenu");
```

An `EnchantingContextAdapter` claims menus by type (`supportsMenu`, which also runs on the client).
- `snapshot` captures the exact plan and true cost from the system's own code.
- `checkStart` and `stillMatches` apply the system's own rules.
- `apply` charges and applies a resolved outcome, validating before mutating anything.
- `passThrough` performs the normal enchant for exempt players.
- `maxLevel` and `isTreasure` (optional) report the system's own level caps and treasure rules, when they differ
  from the enchantment's vanilla values. On NeoForge 1.21.1, these take `Holder<Enchantment>` instead of `Enchantment`
  to match Minecraft 1.21.1's datapack-driven dynamic enchantment registry.

The resolved list is always a subset of the plan at equal or lower levels, and must not be re-validated against
vanilla rules.

Server-thread events on the Forge bus:
- `RitualPlanEvent`: scale or offset the complexity, override the pattern set. Also posted for previews; see
  `isPreview()`. Since 1.1.1, `deny(Component)` refuses the offer to that player: a real ritual is rejected before
  anything is charged (`AbortReason.DENIED_BY_MOD`, the reason shown), and the offer preview marks it locked with the
  reason in its tooltip. The denial outranks the per-enchantment ritual bypass, so a gated offer cannot be enchanted
  directly either. Progression mods gate rituals here.
- `RitualResultEvent.Pre` (cancelable): cancelling aborts without cost, and `setResolved` narrows the result.
- `RitualResultEvent.Post`: reports what was applied.

Advancements (since 1.1.1, awarded from code, never required for anything): `immersive_enchanting:first_binding` for
the first ritual that binds something and `immersive_enchanting:perfect_binding` for a Perfect band.

The network protocol is `3` (adding world-table context, private page updates, validated transfers, request
correlation and sanitized public observer sync); `PatternGenerator.VERSION` remains `1`. Clients and servers must match.

## Documentation

Complete player and pack-maker documentation is available in [`docs/README.md`](docs/README.md):

- **Players:** [Getting Started](docs/GETTING_STARTED.md) · [Enchanting Rituals](docs/ENCHANTING_RITUALS.md) · [Books, Anvils & Grindstones](docs/ANVIL_AND_GRINDSTONE.md) · [Living Grimoire & Accessibility](docs/WORKSTATIONS_AND_ACCESSIBILITY.md) · [FAQ & Troubleshooting](docs/FAQ.md)
- **Server Owners & Pack Makers:** [Commands & Permissions](docs/COMMANDS.md) · [Configuration](docs/CONFIGURATION.md) · [Pack Authors & Datapacks](docs/PACK_AUTHORS.md) · [Compatibility & Java API](docs/COMPATIBILITY.md)

## Building and testing

### Forge 1.20.1 (repository root)

Use JDK 17 and the Gradle wrapper. The Forge target reads its identity from `gradle.properties`.
A clean build writes `build/libs/immersive-enchantment-1.3.0.jar`. Use the matching version if you change
`mod_version`. For isolated production checks, `reobfSmokeAgentJar` writes a separate QA mod to `build/qa/`.
Keep it out of distributions and regular saves. In a disposable test instance install the production JAR
and QA mod and set `-Dimmersive_enchanting.smoketest.output=<absolute-instance-path>/smoketest`.
After the smoke run, `python3 tools/check_strike_masks.py <instance-path>` checks the PNG captures with Pillow.
The agent creates a test world, performs the tour, writes JSON and exits.
Use `python3 tools/check_release.py [previous-jar]` with Python 3.11+ to inspect the archive and optionally
compare public signatures. See [release verification](docs/VERIFICATION.md) for the test conditions and limitations.

```
./gradlew build                  # jar in build/libs, plus the JUnit suite (pure ritual logic & table geometry)
./gradlew runGameTestServer      # server GameTests: real tables, sessions, transfers, privacy, costs, datapacks
./gradlew runClient -PsmokeTest  # client agent: Living Grimoire + screen regression, writes smoketest-result.json
./gradlew runClient -PsmokeTest -PcompatMods=apotheosis -PsmokeExpect=apotheosis   # or easymagic
./gradlew runGameTestServer -PcompatMods=apotheosis   # or easymagic
```

### NeoForge 1.21.1 (`neoforge-1.21.1/`)

Use JDK 21 and the Gradle wrapper inside `neoforge-1.21.1/`. A clean build writes
`neoforge-1.21.1/build/libs/immersive-enchantment-neoforge-1.21.1-1.3.0.jar`, runs the JUnit suite, and validates
JAR contents (`checkJarContents`). `smokeAgentJar` builds the optional QA companion into `neoforge-1.21.1/build/qa/`.
See [NeoForge 1.21.1 port report](docs/NEOFORGE_1.21.1_PORT_REPORT.md),
[cross-loader parity](docs/CROSS_LOADER_PARITY.md), and
[NeoForge 1.21.1 testing report](docs/NEOFORGE_1.21.1_TESTING.md).

```
cd neoforge-1.21.1
./gradlew build                                                                      # production JAR + JUnit + checkJarContents
./gradlew runGameTestServer                                                          # vanilla + datapack GameTests
./gradlew runGameTestServer -PcompatMods=apothic_enchanting                          # Apothic Enchanting 1.6.x GameTests
./gradlew runGameTestServer -PcompatMods=easymagic                                   # Easy Magic 21.1.x GameTests
./gradlew runClient -PsmokeTest                                                      # Living Grimoire + classic screen smoke test
./gradlew runClient -PsmokeTest -PcompatMods=apothic_enchanting -PsmokeExpect=apotheosis
./gradlew runClient -PsmokeTest -PcompatMods=easymagic -PsmokeExpect=easymagic
```

Sounds are synthesized by `tools/generate_sounds.py` (numpy and sox), pixel-art table textures by
`tools/generate_textures.py` (Pillow), and the logo by `tools/generate_logo.py` (Pillow). No third-party assets are used.

## License

GPL-3.0. See `LICENSE`.
