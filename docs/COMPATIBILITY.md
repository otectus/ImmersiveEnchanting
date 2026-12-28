# Immersive Enchantment: Compatibility & Java API

Immersive Enchantment wraps each enchanting table's own roll and application logic rather than replacing `EnchantmentMenu` or reimplementing enchantment selection. As a result, enchantment-adding mods work with zero configuration, dedicated adapters bring full **Living Grimoire** parity to **Easy Magic** and **Apotheosis / Apothic Enchanting**, and add-on developers can integrate custom tables or progression gates through `com.otectus.immersiveenchanting.api`.

---

## Cross-Loader Platform Matrix (`1.3.0`)

| Area | Forge `1.20.1` | NeoForge `1.21.1` |
| --- | --- | --- |
| **Distribution JAR** | `immersive-enchantment-1.3.0.jar` | `immersive-enchantment-neoforge-1.21.1-1.3.0.jar` |
| **Mod ID & Namespaces** | `immersive_enchanting` | `immersive_enchanting` (100% identical) |
| **Loader & Java** | Forge `47.0+` (`47.4.23`), Java `17` | NeoForge `21.1.150+` (`21.1.268`), Java `21` |
| **Enchantment Registry** | Static `BuiltInRegistries.ENCHANTMENT` + `Enchantment.Rarity` | Dynamic `Registries.ENCHANTMENT` (`Holder<Enchantment>`), `#minecraft:curse`/`#minecraft:treasure`, weight-to-rarity mapping (`>=10` Common, `>=5` Uncommon, `>=2` Rare, `<=1` Very Rare) |
| **Item Metadata Preservation** | Copies item & book `CompoundTag` NBT | Preserves all `DataComponents` (`CUSTOM_NAME`, `LORE`, `CUSTOM_DATA`, `DAMAGE`, attributes, modded components) via `IItemExtension#applyEnchantments` |
| **Enchanting Fuel Tag** | `#forge:enchanting_fuels` (`data/forge/tags/items/enchanting_fuels.json`) | `#c:enchanting_fuels` (`data/c/tags/item/enchanting_fuels.json`) |
| **Advancement Folder** | `data/immersive_enchanting/advancements/` | `data/immersive_enchanting/advancement/` |
| **Networking Transport** | Forge `SimpleChannel` (`immersive_enchanting:main`, protocol `"3"`) | NeoForge `CustomPacketPayload` + `StreamCodec` (`versioned("3")`) |
| **Easy Magic Integration** | **Easy Magic `8.x`** (tested `8.0.1` + Puzzles Lib) | **Easy Magic `21.1.x`** (tested `21.1.4` + Puzzles Lib `21.1.66`) |
| **Apotheosis Integration** | **Apotheosis `7.x`** (`apotheosis`, tested `7.4.8` + Placebo `8.6.3`) | **Apothic Enchanting `1.6.x`** (`apothic_enchanting`, tested `1.6.4` + Placebo `9.9.4`) |

---

## Multiplayer, Server Authority & Observer Privacy

- **Required on Both Sides:** Clients and servers must both install Immersive Enchantment `1.3.0` with matching protocol versions (`ModNetwork.VERSION = "3"`, `PatternGenerator.VERSION = 1`).
- **Strict Server Authority:**
  - Clients transmit only validated table slot-transfer requests (`TableTransferC2S`, rate-limited to `16` operations/sec with monotonic `revision` and `openToken` checks), offer start requests (`StartRitualC2S`), timestamped lane key presses/releases (`RitualInputBatchC2S`), and cancellations (`RitualCancelC2S`).
  - No client packet ever carries an item stack, an enchantment list, or a score.
  - While an authoritative session is active, `ServerGamePacketListenerMixin` and `EnchantGuard` lock container slot clicks and raw enchant-button packets, preventing item swapping or mid-song tampering.
- **Sanitized Bystander View (`TableDisplayService`):**
  - Nearby players within **`48` blocks** in the same dimension see the physical table come alive—the displayed item resting on the cradle, the articulated grimoire opening and turning, calm ambient magic, and a coarse `APPLIED` or `UNBOUND` finish.
  - **Strict Privacy:** Public observer packets strip all custom item names, lore, NBT, and `CUSTOM_DATA` (transmitting only the base item registry ID, foil glint boolean, and leather dye color). Bystanders **never** see your offer clues, fuel count, rune tracks, inputs, timing judgements, or score band.
  - **Single Public Owner Promotion:** At most one active operator owns the public visual display per `(dimension, BlockPos)`; if multiple players open a vanilla table simultaneously and the first player leaves, the next earliest active operator is promoted seamlessly. (Shared persistent tables such as Easy Magic additionally prevent overlapping rituals on the same inventory.)

---

## Mod Compatibility

### Enchantment & Enchanting-Rule Mods
Any mod or datapack that adds new enchantments or alters compatibility/applicability rules (such as **Universal Enchants**, modded equipment types, or 1.21.1 datapack enchantments) works automatically:
- Immersive Enchantment captures the exact list produced by the table's own `getEnchantmentList` roll and never re-checks vanilla mutual-exclusivity rules when applying a downgraded subset.
- Unprofiled enchantments automatically receive sensible complexity and arcane-value curves from their rarity/weight, min/max levels, and `getMinCost` curve.

### Easy Magic (`8.x` on Forge `1.20.1` · `21.1.x` on NeoForge `1.21.1`)
Owned by `EasyMagicAdapter` (`immersive_enchanting:easymagic`, priority `100`, matched reflectively against `fuzs.easymagic.world.inventory.ModEnchantmentMenu` with zero hard compile dependency):
- **Persistent Inventory:** Items and fuel left in the table remain in the block entity when you close the view, and active sessions lock concurrent mutations across viewers of the same block.
- **Left-Shoulder Reroll Medallion:** Exposes Easy Magic's reroll button (`buttonId = 4`) as an in-world **Reroll Offers** action showing your available catalyst count, without ever mistaking reroll clicks for offer starts.
- **No Duplicate Floating Items:** Suppresses Easy Magic's block-entity item/book renderer while the Living Grimoire owns the table.
- **NeoForge `1.21.1` Enhancements:** Reflects `ModEnchantmentMenu#clues` so offer clues render accurately on the grimoire pages, and supports approach highlights and `/ritualpractice` world-table rehearsal directly on `easymagic:enchanting_table`.

### Apotheosis `7.x` (Forge `1.20.1`) & Apothic Enchanting `1.6.x` (NeoForge `1.21.1`)
Owned by `ApotheosisAdapter` (`immersive_enchanting:apotheosis`, priority `100`, matching `ApothEnchantmentMenu`—and subclasses such as `RavenEnchantmentMenu` on `1.21.1`):
- **Table Stats & Selection:** Captures offers from Apotheosis / Apothic Enchanting's own roll logic (honoring Eterna, Quanta, Arcana, Rectification / Stability, Clues, treasure shelves, and blacklists) and displays **Eterna · Quanta · Arcana · Clues** in the Living Grimoire status strip.
- **Exact XP-Point Economy:** Displays and charges exact experience points (`ApothMiscUtil#getExpCostForSlot` / `MiscUtil#getExpCostForSlot` + Placebo `EnchantmentUtils`) and triggers the mod's extended `EnchantedTrigger` advancement with live table stats.
- **High-Cap Difficulty Scaling:** Uses `compat.apotheosisReferenceMaxCost` (`50` default) and queries `EnchHooks#getMaxLevel` (plus `EnchHooks#isTreasureOnly` on `1.20.1`), so high-cap rolls such as *Sharpness IX* scale complexity accurately above *Sharpness V*.
- **Infusion Recipes:** Detected automatically and flagged on the grimoire (*"Infusion recipe: requires Stable or Perfect binding."*). Partial bindings (`Frayed` / `Weak`) leave the item untransformed, suppress victory audio/FX, and apply the configured failure charge.

### Custom Enchanting Menus, Shaders & Camera Mods
- **Subclassed Vanilla Menus:** Any mod whose menu subclasses `EnchantmentMenu` and keeps vanilla offer slots/buttons `0–2` can be added to `compat.vanillaCompatibleMenus` in `immersive_enchanting-server.toml` (or registered via `ImmersiveEnchantingApi.registerVanillaCompatibleMenu`). Unclaimed custom enchanting blocks stay untouched.
- **Shader Packs (Iris / Oculus):** `TableRenderTypes` detects active external shader pipelines or missing core shaders and falls back automatically from `item_reaction` to standard translucent tinting.
- **Third-Party Camera Mods:** Client presentation mixins use `require = 0`, and `TableCamera.verifyRenderedCamera` automatically hands off an active ritual to linear `CLASSIC_LANES` screen mode if another mod overrides camera placement mid-ritual.

---

## Upgrading from `Immersive Enchanting` (`1.0.x – 1.2.0`)

1. Stop the server and clients, and back up your world save and `config/` directory.
2. Delete the old `immersive-enchanting-*.jar` and install the single `immersive-enchantment-1.3.0` JAR for your loader on **both server and all clients**.
3. Because `mod_id` (`immersive_enchanting`), config filenames (`immersive_enchanting-client.toml`, `immersive_enchanting-server.toml`), keybind keys, advancements, and datapack folders (`data/<ns>/immersive_enchanting/`) are unchanged, existing worlds, player advancements, keybinds, and datapacks load seamlessly. See [UPGRADE.md](UPGRADE.md) for the full verification checklist.

---

## Public Java Developer API

Package: `com.otectus.immersiveenchanting.api` (and `.api.event`, plus `com.otectus.immersiveenchanting.ritual.OutcomeBand`) — preserved across `1.0.0` through `1.3.0` for binary and source compatibility.

### Entry Points (`ImmersiveEnchantingApi`)

Register custom adapters or vanilla-compatible menu classes during your mod constructor or `FMLCommonSetupEvent` on **both client and server** (registration freezes at `FMLLoadCompleteEvent`):

```java
ImmersiveEnchantingApi.registerAdapter(new MyTableAdapter());
ImmersiveEnchantingApi.registerVanillaCompatibleMenu("com.example.mod.MyEnchantmentMenu");

boolean active = ImmersiveEnchantingApi.isRitualActive(serverPlayer);
Optional<RitualSessionView> view = ImmersiveEnchantingApi.activeSession(serverPlayer);
```

### Implementing `EnchantingContextAdapter` & `TablePresentationCapability`

- **Menu ownership:** Adapters are queried in descending `priority()` order. `supportsMenu(AbstractContainerMenu)` runs on both logical sides and must remain client-safe; `snapshot`, `checkStart`, `stillMatches`, `apply`, and `passThrough` run on the server thread only.
- **Subset invariant:** The `List<EnchantmentInstance> resolved` passed to `apply(...)` is guaranteed to be a subset of `snapshot.plannedEnchantments()` at equal or lower levels—do **not** re-filter it against vanilla mutual-exclusivity checks.
- **Opting into the 3D Living Grimoire:** Override `supportsPhysicalTableClient(menu)` (`true` on client) and `tablePresentation(player, menu)` + `position(player, menu)` on server to return a `TablePresentationCapability` (declaring `targetSlotIndex`, `fuelSlotIndex`, `surfaceHeight`, `persistentInventory`, `extraActions`, `tableStats`, and `isTransformationClue`). Adapters that leave `tablePresentation` empty continue using the protected 2D screen overlay automatically.
- **Forge `1.20.1` vs. NeoForge `1.21.1` Signatures:**
  - On Forge `1.20.1`, `maxLevel(Enchantment)` and `isTreasure(Enchantment)` take `Enchantment`.
  - On NeoForge `1.21.1`, `maxLevel(Holder<Enchantment>)` and `isTreasure(Holder<Enchantment>)` take `Holder<Enchantment>` (matching vanilla `1.21.1`'s `EnchantmentInstance`).

### Server-Thread Events (`MinecraftForge.EVENT_BUS` / `NeoForge.EVENT_BUS`)

- **`RitualPlanEvent`:** Fired when planning an offer—both for real starts (`isPreview() == false`) and for table/tooltip previews (`isPreview() == true`):
  - `setDifficultyMultiplier(double)` (`0.0 – 10.0`) and `setDifficultyOffset(double)` (`-100.0 – 100.0`).
  - `setPatternSetOverride(ResourceLocation)`.
  - `deny(Component reason)`: Locks the offer on the grimoire and classic screen tooltip (*"Locked: \<reason\>"*) and rejects start attempts before any cost or `behavior.enabled: false` profile bypass runs (`AbortReason.DENIED_BY_MOD`). First denial wins.
- **`RitualResultEvent.Pre`** *(cancelable: `@Cancelable` on Forge `1.20.1`; `ICancellableEvent` on NeoForge `1.21.1`)*: Fired after scoring and before mutating items or charging costs. Canceling aborts the ritual at **zero cost** (`AbortReason.CANCELLED_BY_MOD`). `setResolved(List<EnchantmentInstance>)` may further narrow the bound enchantments to a valid subset of `getPlanned()`.
- **`RitualResultEvent.Post`:** Fired after `adapter.apply(...)` succeeds, exposing `getBand()`, `getScore()`, `getPlanned()`, `getApplied()`, and `getApplyResult()`.
