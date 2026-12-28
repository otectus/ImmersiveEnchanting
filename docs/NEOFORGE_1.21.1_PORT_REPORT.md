# Immersive Enchantment — NeoForge 1.21.1 Port Report

**Mod ID:** `immersive_enchanting`  
**Mod Version:** `1.3.0`  
**Target Platform:** Minecraft `1.21.1` · NeoForge `21.1.268` (`[21.1.150,21.2)`) · Java `21` · ModDevGradle `2.0.150`  
**Production JAR:** `neoforge-1.21.1/build/libs/immersive-enchantment-neoforge-1.21.1-1.3.0.jar`  
**Preserved Reference Build:** Forge `1.20.1` (`47.4.10`, Java `17`) at repository root (`build/libs/immersive-enchantment-1.3.0.jar`)

---

## 1. Project Structure & Build Migration

Following the repository's multi-loader sibling layout, the Forge 1.20.1 build remains intact and independently buildable at the repository root, while the NeoForge 1.21.1 port resides in `neoforge-1.21.1/` as an independent Gradle 9.2.1 / ModDevGradle 2.0.150 project.

- **Build & Tooling (`neoforge-1.21.1/build.gradle`, `gradle.properties`, `settings.gradle`):**
  - Java 21 toolchain, NeoForge `21.1.268`, Parchment `1.21.1` (`2024.11.17`).
  - `generateModIdentity` keeps `ModIdentity.java` synchronized with `gradle.properties`.
  - Dedicated `gameTest` and `smokeTest` source sets isolated from the production JAR.
  - `checkJarContents` validates every production JAR build: enforces `META-INF/neoforge.mods.toml`, `immersive_enchanting.mixins.json`, shader/lang/sound/advancement/datapack entries; rejects Forge-era files (`META-INF/mods.toml`, `*.refmap.json`), 1.20.1 plural datapack folders (`advancements`, `recipes`, `loot_tables`, `tags/items`, `tags/blocks`), and forbidden bytecode references (`net/minecraftforge/`, `dev/shadowsoffire/apotheosis/`, `org/junit/`, test/smoketest packages).
  - `smokeAgentJar` builds the optional QA companion mod into `neoforge-1.21.1/build/qa/`.
- **Metadata & Resources:**
  - Migrated `META-INF/mods.toml` → `META-INF/neoforge.mods.toml` (`[[mixins]]` entry, `type="required"` dependencies, `neoforge` `[21.1.150,21.2)`).
  - Updated `immersive_enchanting.mixins.json` to `compatibilityLevel: "JAVA_21"` with no refmap.
  - Migrated datapack folder `data/immersive_enchanting/advancements/` → `data/immersive_enchanting/advancement/` and updated advancement icon JSON (`"item"` → `"id"`).
  - Preserved all 5 locales (`en_us`, `es_es`, `pt_br`, `ru_ru`, `zh_cn`), textures, sounds, and bundled datapack profiles/pattern sets.

---

## 2. Minecraft 1.21.1 Enchantment & Data Component Architecture

Minecraft 1.21.1 replaces static `BuiltInRegistries.ENCHANTMENT` objects and item NBT with datapack-driven dynamic registries (`Registries.ENCHANTMENT`, `Holder<Enchantment>`) and structured `DataComponents`.

- **`EnchantmentSupport` (`enchanting/EnchantmentSupport.java`):**
  - Replaces removed `Enchantment.Rarity` with `EnchantmentSupport.Rarity.fromWeight(int)` mapped directly from `Enchantment#getWeight()`:
    - `weight >= 10` → `COMMON` (rank 0)
    - `weight >= 5` → `UNCOMMON` (rank 1)
    - `weight >= 2` → `RARE` (rank 2)
    - `weight <= 1` → `VERY_RARE` (rank 3)
  - Preserves bit-identical difficulty scores for all vanilla enchantments (weights `10, 5, 2, 1`) while cleanly handling custom datapack enchantment weights.
  - Uses `EnchantmentTags.CURSE` and `EnchantmentTags.TREASURE` for curse/treasure classification.
  - Resolves localized names via `Enchantment.getFullname(Holder<Enchantment>, int)` and client dynamic registry lookups when rendering receipts/clues.
- **Data Component Preservation:**
  - `VanillaEnchantingAdapter#apply` and `ApotheosisAdapter#apply` delegate to `item.getItem().applyEnchantments(item, resolved)` (NeoForge `IItemExtension`), which converts `Items.BOOK` via `stack.transmuteCopy(Items.ENCHANTED_BOOK)` and preserves all unrelated components (`DataComponents.CUSTOM_NAME`, `DataComponents.LORE`, `DataComponents.CUSTOM_DATA`, `DataComponents.DAMAGE`, attributes, modded components) while applying `DataComponents.ENCHANTMENTS` / `DataComponents.STORED_ENCHANTMENTS`.
  - `ItemFingerprint` fingerprints item + count + `DataComponents` patch (`stack.getComponentsPatch().hashCode()`).
  - `TableDisplayService.SafeItem` / `TableDisplaySyncS2C` / `TableDisplayFinishS2C` strip all private components (`CUSTOM_NAME`, `CUSTOM_DATA`, `LORE`, etc.) and reconstruct sanitized observer stacks using only item ID, `DataComponents.ENCHANTMENT_GLINT_OVERRIDE`, and `DataComponents.DYED_COLOR`.
- **Dynamic Registry Lifecycle & Reloads (`data/EnchantmentProfileManager.java`):**
  - Profile cache keys on `ResourceLocation` (not stale `Enchantment` object identity) and clears cleanly on datapack reload.
  - Enchanting fuel checks migrated from `Tags.Items.ENCHANTING_FUELS` (`#forge:enchanting_fuels`) to NeoForge 1.21.1 `Tags.Items.ENCHANTING_FUELS` (`#c:enchanting_fuels`).

---

## 3. Networking, Lifecycle, Mixins & Server Authority

- **Native NeoForge Payloads (`network/`):**
  - Migrated all 4 C2S (`StartRitualC2S`, `RitualInputBatchC2S`, `RitualCancelC2S`, `TableTransferC2S`) and 9 S2C (`RitualStartedS2C`, `RitualResolvedS2C`, `RitualAbortedS2C`, `OfferDifficultyS2C`, `TableContextS2C`, `TablePageUpdateS2C`, `TableTransferResultS2C`, `TableDisplaySyncS2C`, `TableDisplayFinishS2C`) messages to `CustomPacketPayload` + `StreamCodec<RegistryFriendlyByteBuf, T>` registered via `RegisterPayloadHandlersEvent` with `versioned("3")`.
  - Preserves protocol version `"3"`, strict server authority, malformed/oversized batch detection, and physical-side isolation (`FMLEnvironment.dist == Dist.CLIENT` guards on S2C handlers).
- **Lifecycle, Config, Commands, Permissions:**
  - Constructor-injected `IEventBus` + `ModContainer` (`ImmersiveEnchantment(IEventBus, ModContainer)`).
  - `ModConfigSpec` configs registered via `ModContainer#registerConfig` with identical keys, categories, bounds, and defaults.
  - `RegisterCommandsEvent` passes `CommandBuildContext` for `ResourceArgument.resource(context, Registries.ENCHANTMENT)`.
  - `PermissionNode` migrated to `net.neoforged.neoforge.server.permission.*`.
  - `AdvancementHolder` replaces `Advancement` in `ModAdvancements`.
- **Mixins Verified Against 1.21.1 Bytecode:**
  - `EnchantmentMenuAccessor`: `getEnchantmentList(RegistryAccess, ItemStack, int, int)`.
  - `EnchantmentMenuMixin`: preserves server-side offer button interception & `removed` hook.
  - `ServerGamePacketListenerMixin`: adapts to record accessor `ServerboundContainerButtonClickPacket#buttonId()` and container click lock while a ritual is active.
  - `BlockEntityRenderDispatcherMixin`: retargeted from removed `setupAndRender` to `render` at `HEAD`, suppressing duplicate vanilla/Easy Magic floating book & item renderers when Living Grimoire owns the table.
  - `CameraMixin`, `EnchantmentTableParticlesMixin`, `GameRendererMixin`, `MultiPlayerGameModeMixin`: verified cleanly against 1.21.1 Mojmap targets.

---

## 4. Living Grimoire & Rendering Pipeline Migration

- **World Projection & Render Stages:**
  - `TableProjector.capture` combines `RenderLevelStageEvent#getModelViewMatrix()` with `event.getPoseStack().last().pose()` (in 1.21.1 `RenderLevelStageEvent#getPoseStack()` starts at identity rather than pre-multiplied by the camera rotation).
  - `DeltaTracker#getGameTimeDeltaPartialTick(false)` replaces raw float partial ticks.
- **Core Shader & Vertex Format:**
  - Updated `assets/immersive_enchanting/shaders/core/item_reaction.json` and `TableRenderTypes` from removed `DefaultVertexFormat.POSITION_COLOR_TEX` to 1.21.1 `DefaultVertexFormat.POSITION_TEX_COLOR` (`GameRenderer::getPositionTexColorShader`) with matching attribute ordering (`Position`, `UV0`, `Color`).
  - Migrated all direct `BufferBuilder` / `Tesselator` geometry (`TableSceneRenderer`, `TableBookRenderer`, `TableHudOverlay`, `RitualOverlayRenderer`) to 1.21.1 `Tesselator.getInstance().begin(mode, format)` + `BufferUploader.drawWithShader(mesh)` without `.endVertex()`.
- **GUI & HUD Events:**
  - Replaced removed `GuiGraphics#blitNineSliced` and `textures/gui/widgets.png` in `VanillaGui` with a clean 9-slice renderer over `demo_background.png` and 1.21.1 `GuiGraphics#blitSprite` (`widget/button`, `widget/button_highlighted`).
  - Migrated `RenderGuiOverlayEvent` / `ForgeGui` → `RenderGuiLayerEvent.Pre/Post` (`VanillaGuiLayers.CROSSHAIR`, `HOTBAR`, `SELECTED_ITEM_NAME`) and `mc.gui.leftHeight` / `rightHeight`.
  - Migrated `TickEvent.RenderTickEvent` / `ClientTickEvent` → `RenderFrameEvent.Pre` / `ClientTickEvent.Post`.
  - Migrated first-person placement sleeve (`TableHandRenderer`) to `AbstractClientPlayer#getSkin()` (`PlayerSkin.Model.SLIM`) and `ModelPart#render(..., int packedColor)`.
  - Generalized client enchanting-table block checks (`TableFocus`, `EnchantmentScreenHooks`, `RitualPracticeScreen`) from `is(Blocks.ENCHANTING_TABLE)` to `getBlock() instanceof EnchantingTableBlock` so Easy Magic (`easymagic:enchanting_table`) and custom enchanting tables support approach highlighting and world-table rehearsal natively.

---

## 5. Third-Party Compatibility Integrations

### Apothic Enchanting 1.6.4 (`apothic_enchanting`)
- Investigated the 1.21.1 modularization of Apotheosis: enchanting moved into standalone **Apothic Enchanting** (`dev.shadowsoffire.apothic_enchanting.*`, mod ID `apothic_enchanting`), depending on **Placebo** `9.9.4`, **Apothic Attributes** `2.11.0`, and **Patchouli** `1.21.1-93`.
- Ported `ApotheosisAdapter` to `ApothEnchantmentMenu` (also covering subclass `RavenEnchantmentMenu`), `EnchantmentTableStats` (`eterna(Player)`, `quanta()`, `arcana()`, `clues()`, `treasure()`, `stable()` mapped to `100F`/`0F`), `MiscUtil#getExpCostForSlot`, Placebo `EnchantmentUtils`, `EnchHooks#getMaxLevel`, `Ench.Enchantments.INFUSION`, `InfusionRecipe#findMatch`/`assemble`, and `Ench.Triggers.ENCHANTED`.
- Updated bundled datapack profiles under `data/immersive_enchanting/immersive_enchanting/enchantment_profiles/apotheosis/` to verified 1.21.1 `apothic_enchanting:*` IDs (`berserkers_fury`, `icy_thorns`, `life_mending`, `knowledge_of_the_ages`, `crescendo_of_bolts`, `natures_blessing`, `growth_serum`, `boon_of_the_earth`, `scavenger`), removing `tide.json` (`spearfishing`) and `void.json` (`obliteration`, `splitting`) which no longer exist in Apothic Enchanting 1.6.4.

### Easy Magic 21.1.4 (`easymagic`)
- Verified against real **Easy Magic** `21.1.4` + **Puzzles Lib** `21.1.66` jars.
- Preserved reflection-based zero-hard-dependency isolation (`fuzs.easymagic.world.inventory.ModEnchantmentMenu`), updated `canUseReroll(Player)` reflection (with 0-arg fallback), preserved `getRerollCatalystCount()` and reroll button 4 non-interception, and suppressed `ModEnchantTableRenderer` via `BlockEntityRenderDispatcherMixin`.
- **1.21.1 Enhancement / Fix:** Easy Magic 21.1.4 populates `ModEnchantmentMenu#clues` instead of vanilla `enchantClue[]`; `EasyMagicAdapter` reflects `clues` so offer clues display accurately on the Living Grimoire pages instead of `"Unknown magic"`, and `EnchantingTableBlock` subclass checks enable approach highlight and world-table rehearsal on `easymagic:enchanting_table`.

---

## 6. Public API Differences (`com.otectus.immersiveenchanting.api`)

All API classes, package names (`com.otectus.immersiveenchanting.api`, `com.otectus.immersiveenchanting.ritual.OutcomeBand`), adapter registration (`ImmersiveEnchantingApi`), `TablePresentationCapability`, `RitualPlanEvent`, and `RitualResultEvent.Pre`/`.Post` are preserved. Unavoidable 1.21.1 source-level changes:

- `EnchantingContextAdapter#maxLevel(Holder<Enchantment>)` and `isTreasure(Holder<Enchantment>)` accept `Holder<Enchantment>` instead of `Enchantment`.
- `EnchantmentInstance` (vanilla 1.21.1) holds `Holder<Enchantment>` instead of `Enchantment`.
- `RitualResultEvent.Pre` implements NeoForge's `ICancellableEvent` instead of `@Cancelable`; `RitualPlanEvent` and `RitualResultEvent` post on `NeoForge.EVENT_BUS`.
