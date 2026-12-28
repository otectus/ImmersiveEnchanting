# Changelog

All notable changes to Immersive Enchantment are recorded here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## 1.3.0 - 2026-12-21

**The Living Grimoire**

Immersive Enchantment is the successor name for Immersive Enchanting. Replace the old JAR with
`immersive-enchantment-1.3.0.jar` on every client and server. The Forge ID, pack namespaces, API, commands,
controls and settings are preserved. Multiplayer requires matching versions because the network protocol changed.
See [upgrade and rollback instructions](docs/UPGRADE.md).

### Added

- **NeoForge 1.21.1 port (`neoforge-1.21.1/`).** Added a full, independently buildable Minecraft 1.21.1 NeoForge
  (Java 21 / ModDevGradle) implementation (`immersive-enchantment-neoforge-1.21.1-1.3.0.jar`) alongside the preserved
  Forge 1.20.1 build, achieving complete gameplay, Living Grimoire rendering, networking, configuration, datapack,
  public API, and third-party compatibility parity:
  - Native 1.21.1 datapack enchantment registry (`Holder<Enchantment>`, `EnchantmentTags.CURSE`/`TREASURE`, weight-to-rarity
    compatibility mapping preserving 1.20.1 difficulty scores) and `DataComponents` item preservation (`CUSTOM_NAME`,
    `LORE`, `CUSTOM_DATA`, durability, modded components, `DYED_COLOR`, `ENCHANTMENT_GLINT_OVERRIDE`, `STORED_ENCHANTMENTS`).
  - Native NeoForge 1.21.1 `CustomPacketPayload` + `StreamCodec` networking (protocol version `3`) with strict
    server authority and physical-side isolation.
  - Native 1.21.1 Living Grimoire rendering pipeline (`RenderLevelStageEvent`, `RenderFrameEvent`, `RenderGuiLayerEvent`,
    `POSITION_TEX_COLOR` `item_reaction` core shader, 1.21.1 `GuiGraphics` sprite & 9-slice rendering, `EnchantingTableBlock`
    subclass support).
  - Native compatibility adapters for **Apothic Enchanting 1.6.x** (`apothic_enchanting`, Placebo 9.9.x, Eterna/Quanta/Arcana/Stability/Clues,
    exact XP-point costs, infusion full-binding enforcement, updated `apothic_enchanting:*` bundled profiles) and
    **Easy Magic 21.1.x** (`easymagic`, Puzzles Lib 21.1.x, persistent inventory, `ModEnchantmentMenu#clues` projection,
    reroll button 4 preservation, floating item renderer suppression, world-table rehearsal on `easymagic:enchanting_table`).
- **World-space Living Grimoire enchanting table (`tablePresentation = AUTO`).** Supported enchanting tables (Vanilla,
  Easy Magic, Apotheosis) open into a hands-on three-quarter view while keeping the real `EnchantmentMenu` and screen
  alive underneath — no duplicate station, no parallel table inventory, no forced tutorial.
  - Subdued approach highlight on targeted tables (no proximity camera pull) and optional single-gesture placement for
    a clear held item or fuel.
  - Physical near-edge item cradle, three shoulder fuel sockets showing the real fuel item (`#forge:enchanting_fuels`),
    compact setup hotbar strip, optional materials drawer (`E` / inventory key), and full keyboard-only navigation
    (`1–9`, `Tab` / `Shift+Tab`, arrows, `Enter`, `M` reading magnifier, `V` presentation toggle).
  - Articulated floating grimoire with three numbered left-page offers and a gold selection
    bookmark, auto-fitted ink text, separate right-page relief seal requiring a deliberate second press, full cost and
    failure-policy disclosure, and a scrollable resolution receipt with direct item retrieval and consecutive setup
    without closing the table.
  - Overhead camera arc with solid-obstruction clearance testing (open rig, compact rig, angle variations, clean screen
    fallback) that settles completely **before** sending `StartRitualC2S`, then remains frozen throughout count-in and
    timed play.
  - The book separates eligibility from the quoted XP and fuel amounts. The receipt reports actual server debits.
  - Foreground targets, notes, the brass timing line and keycaps share projected lane positions across play and practice.
- **Strike feedback.** Per-lane marks and grade text sit over a restrained item highlight. A chord gives one cue.
- **Typed once-only scoring feedback (`ClientRitual.ReactionEvent`).** Keyed by `(generation, sequence)` with
  `CHORD_PRIME`, `CHORD_PARTIAL`, `HOLD_START`, `HOLD_BROKEN` (Graze vs Miss), `HOLD_COMPLETE`, `HIT`, `MISS` and
  `STRAY` so chords never double-fire and frame stalls still present a crisp onset.
- **Original table assets and audio.** Added procedural pixel-art generator `tools/generate_textures.py` (`table_overlay`,
  `grimoire_pages`, `rune_atlas`), softened ceramic/muted-string `rune.miss`, `rune.stray`, `rune.hold_release`, and
  seven tactile `table.*` placement/book/seal sounds via `tools/generate_sounds.py`.
- **Sanitized multiplayer observer view (`TableDisplayService` + `ObservedTables`).** Nearby players see only the
  sanitized displayed item (custom names and NBT stripped), articulated book with blank pages, calm ambient magic, and
  coarse applied/unbound finish — never lanes, strikes, clues, sockets, grades or scores. Single stable public owner
  per `(dimension, BlockPos)` with automatic promotion.
- **World-table rehearsal.** `/ritualpractice [tier]` rehearses directly on a nearby enchanting table with the same
  camera, lanes and item reactions at zero cost, falling back to the standalone practice screen when no table is nearby.
- **Compatibility & comfort.** Added optional `TablePresentationCapability` SPI; exposed Easy Magic's reroll medallion
  while suppressing duplicate floating items; exposed Apotheosis Eterna/Quanta/Arcana/Clues stats and exact XP-point
  costs; added `tablePresentation`, `cameraMode`, `reactionIntensity`, `reducedFlash`, `showFirstPersonHand` and
  `showDecorativeShell` client config options; updated all five locales (`en_us`, `es_es`, `pt_br`, `ru_ru`, `zh_cn`)
  with full key and placeholder parity.

### Changed

- Keycaps and judgement notices now have white borders. Mixed chords show each lane's result separately.
- Book text follows the projected page centers. Practice instructions, accuracy and combo have dedicated space,
  and the receipt aligns labels and values in columns.
- **Network protocol bumped to `3`** (`ModNetwork.VERSION = "3"`; `PatternGenerator.VERSION` unchanged at `1`) to carry
  table context, private page summaries, server-validated placement/retrieval intents, request correlation and
  sanitized observer sync. Clients and servers must match.
- `RitualEffects.play` now emits coarse public applied/unbound effects only, keeping score-band flourishes private to
  the operator.
- Emergency mid-song fallback from world mode preserves the live session clock, pattern, holds and scoring engine on
  linear `CLASSIC_LANES`.

### Fixed

- `EnchantGuard.shouldBlock` now enforces `RitualPlanEvent.deny` even when an enchantment's profile sets
  `behavior.enabled: false`, matching `RitualSessionManager.start` across both seal presses and direct button packets.
- Server container-click and non-offer button mutations are now locked and resynchronized while an authoritative ritual
  session is active, preventing slot tampering mid-song.
- Added a reentrant `RESOLVING` guard in `RitualSessionManager` so listener-triggered closes or duplicate packets
  cannot settle a session twice.
- Non-applied outcomes (such as incomplete Apotheosis infusions) no longer play victorious binding audio or visuals.

## 1.1.2 - 2026-10-18

### Added

- Added Spanish, Brazilian Portuguese, Russian, and Simplified Chinese translations.

## 1.1.1 - 2026-10-12

1.1.0 was never released; its changes ship in this version.

### Added

- **Ritual gating for other mods.** `RitualPlanEvent.deny(Component)` refuses an offer to a player with a reason, so a
  progression mod can lock enchanting before the player plays a ritual. `isDenied()` and `getDenial()` report the
  denial. The first denial stands, and later calls do not replace it.
  - A denied offer is refused before anything is charged: no levels or lapis are spent, the enchantment seed does not
    advance and no session starts. The player sees the denial's reason, and the abort carries the new
    `AbortReason.DENIED_BY_MOD`.
  - A denial takes precedence over profiles with `behavior.enabled: false`, so a gated offer cannot be enchanted
    directly instead. Players exempt from rituals altogether (creative bypass, the bypass permission, or rituals
    switched off globally or for that item or book) enchant as before.
  - The event is also posted for offer previews, so the enchanting screen marks a locked offer: its complexity gauge
    is dimmed and its tooltip gains a red *Locked: reason* line.
- **Advancements.** `immersive_enchanting:first_binding` is awarded for the first ritual that binds at least one
  enchantment, and `immersive_enchanting:perfect_binding` for a Perfect binding. The `immersive_enchanting:root`
  advancement is earned with the first binding. All three are awarded from code, and nothing in the mod depends on
  them.

### Changed

- **Minecraft's own look.** The ritual, its result, the "Preparing the ritual" box and the offer gauge use vanilla's
  GUI in place of the Stoneborn theme (dark stone with brass corners), as Immersive Smithing does since its 1.1.0.
  - The panels are vanilla container panels with dark grey labels. The runes play in a dark display, and the result's
    sigil and readout sit in dark displays so their colours stay readable. Key labels are vanilla button faces that
    light up while held.
  - The offer gauge lights its steps in the gold of the tooltip's ritual line; empty steps are slot grey, and a locked
    offer's steps are dimmed grey.
  - Messages over the table use the player's text background with white text.
  - Rune themes, lane colours and shapes, layouts, timing and controls are unchanged. The panels are drawn from
    Minecraft's textures, so a resource pack that restyles vanilla containers restyles them too. The mod's own
    `gui/stone.png` and `gui/slot.png` are removed.
- When the enchanting table closes mid-ritual, the outcome is written to chat: the binding, what happened to each
  enchantment and what was consumed. 1.0.0 showed only the binding band in the action bar.
- Notices over the table, such as the reason a ritual did not start, stay on screen for at least five seconds and
  longer for longer text. In 1.0.0 they stayed for 3.5 seconds.
- **Compatibility:** the network protocol is now `2`, because the offer-preview and abort packets carry denial
  reasons. The client and server must both run 1.1.1.

### Fixed

- Holding Esc no longer confirms abandoning a ritual. Its key repeat counted as the confirming second press; now only
  a new press confirms.
- A key held as the result panel appears no longer dismisses the panel through key repeat. A new press is required.

## 1.0.0 - 2026-09-26

The first release, for Minecraft 1.20.1 on Forge.

### Added

- **Rune-weaving rituals.** Clicking an enchanting offer starts a short ritual instead of enchanting on the spot.
  Runes travel to three or four binding anchors, and the player binds each one with a tap, a hold or a two-key chord.
  Timing is judged Perfect, Good, Graze or Miss.
- **The table still decides the roll.** A ritual never adds or swaps an enchantment. The score sets the binding band:
  Perfect and Stable keep the full roll, Frayed and Weak keep part of its arcane value, and Failed and Shattered bind
  nothing. A partial binding weakens or drops secondary enchantments first and keeps the primary binding at least at
  its minimum level. Cancelling during the count-in is free.
- **Complexity tiers** from Initiate to Arcane, derived from the enchantments actually rolled. Each tier sets the rune
  count, tempo, timing windows, and whether holds and chords appear. The enchanting screen previews each offer's tier
  as a gauge and a tooltip line.
- `/ritualpractice [tier]` opens a client-side practice ritual that uses the real patterns and scoring.
- **Accessibility options:** a classic-lanes layout, approach-time scaling, a distinct rune shape per lane,
  high-contrast runes, a colorblind-safe palette (on by default), reduced motion, text judgements, a metronome cue and
  client timing assist capped by the server.
- **Server configuration** for the master switch, difficulty scaling, score thresholds, failure costs, hard limits,
  creative and permission bypasses, and the button guard.
- **Datapacks:** enchantment profiles (difficulty, pattern bias, ritual opt-out, protection and theme) with a defined
  precedence, and pattern sets in flat or six-tier form. Both reload with `/reload`.
- **Operator commands:** `/immersiveenchanting debug offer|enchantment|pattern` and
  `/immersiveenchanting session inspect|abort`.
- **Compatibility:** enchantments from any mod work without integration. Easy Magic and Apotheosis have dedicated
  adapters, and screens that replace the vanilla enchanting screen keep working.
- **Java API:** `EnchantingContextAdapter` for other enchanting systems, `RitualPlanEvent` to adjust complexity or the
  pattern set, and `RitualResultEvent.Pre` and `.Post` to narrow or observe results.
