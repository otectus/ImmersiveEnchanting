# Immersive Enchantment — NeoForge 1.21.1 Testing & Verification Report

All tests reported below were actually executed on this machine against the final NeoForge 1.21.1 port (`neoforge-1.21.1/`) and the preserved Forge 1.20.1 build (repository root).

---

## 1. Tested Dependency Versions

| Component | Version / Artifact |
|---|---|
| Java Toolchain | Eclipse Adoptium OpenJDK `21.0.12.1+1-LTS` (NeoForge) / JDK `17` (Forge) |
| Minecraft / NeoForge (Dev) | `1.21.1` / NeoForge `21.1.268` (ModDevGradle `2.0.150`, Parchment `2024.11.17`) |
| Standalone Dedicated Server | NeoForge `21.1.250` (`/tmp/ie-neoforge-prod-server`, production JAR only) |
| Apothic Enchanting Stack | `apothic-enchanting` `1.6.4` (`JAQJkLJ1`), `placebo` `9.9.4` (`B5zbSVlT`), `apothic-attributes` `2.11.0` (`64fZbLnj`), `patchouli` `1.21.1-93` (`BIogJv2D`) |
| Easy Magic Stack | `easy-magic` `21.1.4` (`MxbfrOEv`), `puzzles-lib` `21.1.66` (`kmN5PWk9`) |
| Forge Reference Build | Minecraft `1.20.1` / Forge `47.4.10` |

---

## 2. Automated Verification Matrix

### 2.1 Build, JUnit Unit Suite & Static Mod Audit

| Check | Command | Result | Details |
|---|---|---|---|
| NeoForge Build + Unit Tests + JAR Integrity | `/home/otectus/Projects/.mcmod-tools/gradlew-quiet.sh neoforge-1.21.1 build compileGameTestJava smokeAgentJar` | **PASS** | `56/56` JUnit tests passed (`0` failed, `0` skipped), including `NeoForge1211MigrationTest` (weight-to-rarity parity, all 13 `StreamCodec` packet round-trips, oversized batch malformed guard). `checkJarContents` verified `immersive-enchantment-neoforge-1.21.1-1.3.0.jar` (`324` entries, `844 KB`, zero Forge/Apotheosis/test bytecode references, zero plural 1.20.1 data folders). |
| NeoForge Static Validator | `python3 /home/otectus/Projects/.mcmod-tools/check_mod.py neoforge-1.21.1` | **PASS** | `0 errors, 0 warnings, 0 notes` |
| Forge 1.20.1 Regression Build & Audit | `/home/otectus/Projects/.mcmod-tools/gradlew-quiet.sh . build && python3 /home/otectus/Projects/.mcmod-tools/check_mod.py .` | **PASS** | Root Forge 1.20.1 builds, passes all JUnit tests, and reports `0 errors, 0 warnings, 0 notes`. |

### 2.2 Server GameTest Suites (Real Tables, Sessions, Datapacks, Adapters)

| Environment | Command | Result | Coverage Highlights |
|---|---|---|---|
| **Vanilla + Datapacks** | `gradlew-quiet.sh neoforge-1.21.1 runGameTestServer` | **PASS (`31/31`)** | Plan capture parity, Perfect/Sloppy/Shattered bindings, `DataComponents` preservation (`CUSTOM_NAME`, `LORE`, `CUSTOM_DATA`, `DAMAGE`) on items & enchanted books, datapack enchantment (`ie_test:odd_binding`, `ie_test:profile_disabled`), profile precedence, malformed JSON skipping, flat pattern sets, count-in free cancel, mid-ritual close/disconnect abandonment, item swap abort, malformed & early-finish rejection, `RitualPlanEvent.deny` (including over disabled profile), `RitualResultEvent.Pre` reentrant close single-settlement, Living Grimoire revisioned transfers & inventory conservation, `FULL`/`LAPIS_ONLY`/`NONE` failure cost modes, creative bypass, admin abort, observer stack privacy & single public owner promotion. |
| **Apothic Enchanting 1.6.4** | `gradlew-quiet.sh neoforge-1.21.1 runGameTestServer -PcompatMods=apothic_enchanting` | **PASS (`31/31`)** | Adapter registration (`immersive_enchanting:apotheosis`, priority 100), `EnchHooks#getMaxLevel` cap driving difficulty, full-binding carrot → golden carrot infusion, partial-binding non-infusion charged as failure with seed advance. |
| **Easy Magic 21.1.4** | `gradlew-quiet.sh neoforge-1.21.1 runGameTestServer -PcompatMods=easymagic` | **PASS (`31/31`)** | Adapter registration (`immersive_enchanting:easymagic`, priority 100), `ModEnchantmentMenu` ownership on `easymagic:enchanting_table`, persistent table inventory reporting, reroll button `4` non-interception, end-to-end perfect binding. |

### 2.3 Client Smoke Tests & Visual Inspection (Live OpenGL Rendering)

| Environment | Command | Result | Key Verified Metrics & Captures |
|---|---|---|---|
| **Vanilla Client Smoke** | `gradlew-quiet.sh neoforge-1.21.1 runClient -PsmokeTest` | **PASS** (`"pass": true`, `248s`) | Living Grimoire `AUTO` loop (hands-on sword placement, 3 lapis seating, bookmark select, separate Seal, frozen overhead camera, world-space play `100.0`, exact binding, direct retrieval, consecutive second item, reduced motion, low-ceiling `work_open_adj`, world-table practice), fixed 4-lane strike tour (empty/sword/glint/trident/oversized, contact 1499/1500/1501 ms, resize 854/1280/1920/2560, key rebind, all 6 live grades), classic `SCREEN` tour (`RADIAL`, `CLASSIC_LANES`, silent failure, held-key-repeat guard, free count-in cancel, tier-5 practice). Frame time: idle median `8.53 ms` (`p95 10.58 ms`), active grimoire median `8.43 ms` (`p95 10.12 ms`). |
| **Strike Mask Verification** | `python3 tools/check_strike_masks.py neoforge-1.21.1/run` | **PASS** | Lanes 1–4 retained `746 / 688 / 728 / 888` rim pixels across all 7 mask/contact frames; white notice borders verified for all grades and mixed chord rows. |
| **Apothic Enchanting 1.6.4 Client Smoke** | `gradlew-quiet.sh neoforge-1.21.1 runClient -PsmokeTest -PcompatMods=apothic_enchanting -PsmokeExpect=apotheosis -PsmokeRunDir=run-smoke-apothic` | **PASS** (`"pass": true`, `134s`) | `grimoire_adapter: immersive_enchanting:apotheosis`, `grimoire_apoth_stats_visible: true` (`Eterna 30.0 · Quanta 15% · Arcana 0% · Clues 1`), XP-point cost display (`x305`), real `ApothEnchantmentScreen` fallback, full Living Grimoire & classic screen pass. Idle/active median `8.52 ms` / `8.43 ms`. |
| **Easy Magic 21.1.4 Client Smoke** | `gradlew-quiet.sh neoforge-1.21.1 runClient -PsmokeTest -PcompatMods=easymagic -PsmokeExpect=easymagic -PsmokeRunDir=run-smoke-easymagic` | **PASS** (`"pass": true`, `153s`) | `grimoire_adapter: immersive_enchanting:easymagic`, `grimoire_easymagic_reroll_exposed: true`, real clues (`Unbreaking I`, `Smite II`, `Looting II`) rendered via `ModEnchantmentMenu#clues`, `grimoire_world_practice_started: true`, real `ModEnchantmentScreen` fallback. Idle/active median `8.44 ms` / `8.46 ms`. |

Visual inspection of captured screenshots (`smoketest_grimoire_selected.png`, `smoketest_grimoire_play.png`, `smoketest_grimoire_receipt.png`, `smoketest_live_chord.png`, `smoketest_radial.png`, `smoketest_lanes.png`, plus Apothic and Easy Magic captures) confirmed:
- Readable grimoire pages, costs, Apothic stats strip, and 9-slice classic UI frames.
- Crisp 4-lane world-aligned strike targets and dual-color chord highlight via the 1.21.1 `item_reaction` core shader.
- Both `First Binding` and `Perfect Binding` custom advancements firing with toasts and icons.

### 2.4 Standalone Dedicated Production Server (Production JAR Only)

- **Environment:** Standalone NeoForge `21.1.250` server in isolated `/tmp/ie-neoforge-prod-server` with **only** `immersive-enchantment-neoforge-1.21.1-1.3.0.jar` in `mods/` (zero optional dependencies).
- **Verified:**
  - Clean startup in `0.415s`, zero client-only class loading errors, zero mixin errors, only `immersive_enchanting:vanilla` adapter registered.
  - `/immersiveenchanting debug enchantment minecraft:sharpness 5` → `common, levels 1–5, curse false, treasure false`, `complexity 53.00 (Expert)`.
  - `/immersiveenchanting debug enchantment minecraft:mending 1` → `rare, levels 1–1, curse false, treasure true`, `complexity 50.30 (Expert)`.
  - `/immersiveenchanting debug pattern 4 12345` → `Tier 4 (Master), seed 12345: 42 runes over 13.75 s at 137.50 BPM on 4 anchors, 1 holds, 4 chords; windows 60/100/145 ms; perfect play scores 100.00`.
  - `/reload` → reloaded cleanly; `/immersiveenchanting debug enchantment minecraft:flame 1` matched bundled `immersive_enchanting:themes/fire` (`theme immersive_enchanting:ember`).
  - Clean server shutdown (`exit 0`).

---

## 3. Issues Discovered & Resolved During Testing

1. **1.21.1 Core Shader Vertex Format (`TableRenderTypes.java`):** `POSITION_COLOR_TEX_SHADER` was removed in 1.21.1. Migrated `item_reaction.json` and `TableRenderTypes` to `DefaultVertexFormat.POSITION_TEX_COLOR` (`GameRenderer::getPositionTexColorShader`).
2. **Easy Magic 21.1.4 Block & Clue Discovery:** Live Easy Magic client smoke testing exposed two real bugs:
   - `TableFocus`, `EnchantmentScreenHooks`, and `RitualPracticeScreen` tested `is(Blocks.ENCHANTING_TABLE)` instead of `getBlock() instanceof EnchantingTableBlock`, blocking approach highlights and world-table practice on `easymagic:enchanting_table`. Fixed across all 3 client classes.
   - Easy Magic 21.1.4 stores offer clues in `ModEnchantmentMenu#clues` instead of vanilla `enchantClue[]`, causing grimoire pages to render `"Unknown magic"`. Updated `EasyMagicAdapter` to reflect `clues` and include clue changes in `offerStateKey`, then re-verified with Easy Magic GameTest + client smoke test (`pass: true`).
3. **Apothic Enchanting 1.6.4 Eterna Scale & Removed Enchantments:** Verified `carrot.json` infusion uses Eterna `20` (still 10 vanilla bookshelves at `2.0` eterna/bookshelf in 1.6.4) and removed obsolete `spearfishing`/`obliteration`/`splitting` profile references that no longer exist in Apothic Enchanting 1.6.4.

---

## 4. Remaining Limitations & Notes

- **Live two-client LAN / dedicated-server multiplayer visual session:** Observer privacy, single public owner promotion, stale-session cleanup, disconnect settlement, and protocol version `3` serialization were verified in server GameTests (`observerPrivacyAndSinglePublicOwnerPromotion`, `disconnectingMidRitualResolvesOnce`), JUnit `StreamCodec` tests, and standalone dedicated server boot, while interactive client gameplay was verified in single-player integrated server sessions across Vanilla, Apothic Enchanting, and Easy Magic. A two-client interactive multiplayer playtest was not run in this automated pass.
- **No external third-party mods beyond Easy Magic 21.1.4 and Apothic Enchanting 1.6.4** were installed in runtime tests; arbitrary datapack enchantments were verified via `ie_test:odd_binding` and `ie_test:profile_disabled`.
