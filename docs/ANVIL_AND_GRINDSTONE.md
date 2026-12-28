# Immersive Enchantment: Books, Anvils & Grindstones

Immersive Enchantment `1.3.0` (*The Living Grimoire*) centers all mini-game gameplay on the **Enchanting Table**—both for direct equipment enchanting and for enchanting plain **Books**—while keeping **Anvils** and **Grindstones** fast, native, and completely free of mini-game gates.

> [!NOTE]
> **Looking for `1.2.0` Anvil & Grindstone Rune Stitching?**
> In `1.2.0`, applying books at an anvil, cleansing items at a grindstone, and using Apotheosis `7.4.x` scrapping/extraction tomes triggered a hold-and-release *Rune Stitching* timing gate. **Version `1.3.0` retires anvil and grindstone interception entirely:** anvils, grindstones, and Apotheosis / Apothic Enchanting tomes now execute immediately using their native vanilla and modded mechanics.

---

## Enchanting Books at the Living Grimoire

Plain books (`minecraft:book`) are enchanted on the Living Grimoire cradle using the exact same bookmark inspection, seal press, and rune-weaving ritual as weapons, tools, and armor.

### How Book Rituals Work

- **Independent Server Toggle (`ritualsForBooks`):** Book rituals are enabled by default (`ritualsForBooks = true` in `immersive_enchanting-server.toml`). Pack authors who want hands-on rituals for gear while allowing instant book enchanting—or vice versa—can toggle `ritualsForItems` and `ritualsForBooks` independently in [Configuration](CONFIGURATION.md#general).
- **Multi-Enchantment Book Rolls & Partial Bindings:**
  - High-level table offers often roll multiple enchantments onto a single book while hinting only one clue enchantment on the grimoire page.
  - Scoring **Perfect** (`90–100`) or **Stable** (`80–89`) stores every rolled enchantment onto the resulting `minecraft:enchanted_book`.
  - Scoring **Frayed** (`65–79`) or **Weak** (`50–64`) trims secondary stored enchantments first while **Primary Protection** guarantees that the book's hinted clue enchantment always survives at least at its minimum level.
  - Scoring **Failed** (`35–49`) or **Shattered** (`0–34`) leaves the plain `minecraft:book` unenchanted on the cradle.
- **Custom Name & Data Component Preservation:**
  - **Forge `1.20.1`:** Copies any existing `CompoundTag` metadata from the source `Book` onto the resulting `Enchanted Book` before recording stored enchantments via `EnchantedBookItem.addEnchantment`.
  - **NeoForge `1.21.1`:** Delegates to NeoForge's `IItemExtension#applyEnchantments` (`transmuteCopy`), preserving custom names (`DataComponents.CUSTOM_NAME`), lore (`DataComponents.LORE`), `CUSTOM_DATA`, and modded components while writing `DataComponents.STORED_ENCHANTMENTS`.

---

## Recovering & Upgrading Gear at Anvils

Because Immersive Enchantment writes standard Minecraft enchantment data onto items and books—with **no custom lock tags, hidden anvil penalties, or permanent "frayed" item defects**—every enchanted item behaves like a 100% native enchanted item afterward.

If a tough *Master* or *Arcane* ritual ends in a **Frayed** or **Weak** binding, you have three clean ways to finish your build at an **Anvil**:

1. **Top Up Dropped Levels with Enchanted Books:**
   - Suppose a level-30 sword roll planned *Sharpness IV + Unbreaking III*, and a **Frayed Binding** bound *Sharpness IV + Unbreaking II*.
   - Enchant (or trade/loot) an *Unbreaking II* book and combine it with your sword on any vanilla or modded anvil to reach *Unbreaking III* immediately.
2. **Re-Add Lost Secondary Enchantments:**
   - If a **Weak Binding** kept your primary *Fortune II* clue on a pickaxe while dropping *Efficiency IV*, simply apply an *Efficiency* book or combine a second enchanted pickaxe on an anvil.
3. **Repair & Rename Freely:**
   - Material repairs, item combinations, and custom item renaming at anvils work instantly with standard vanilla/modded XP costs and prior-work rules.

---

## Resetting Partial Bindings at Grindstones

When an item receives a low **Weak Binding** roll that isn't worth upgrading with books on an anvil (because anvil combinations increment vanilla's `RepairCost` prior-work penalty), take it to a **Grindstone**:

- **Zero Prior-Work Reset:** Disenchanting the item at a grindstone strips all non-curse enchantments at once, refunds normal grindstone experience orbs, and resets the item's anvil prior-work count to `0`.
- **Re-Enchant Cleanly:** Carry the clean item right back to the Living Grimoire cradle for a fresh roll.
- **Curses Follow Vanilla Rules:** Just like vanilla Minecraft, grindstones do not strip curses (`#minecraft:curse` on `1.21.1` / `Enchantment#isCurse()` on `1.20.1`).

---

## Apotheosis & Apothic Enchanting Post-Table Workflows

On packs running **Apotheosis `7.x`** (Forge `1.20.1`) or **Apothic Enchanting `1.6.x`** (NeoForge `1.21.1`):

| Mechanic / Station | Behavior with Immersive Enchantment `1.3.0` |
| --- | --- |
| **Enchanting Table & Infusions** | Full Living Grimoire integration (`immersive_enchanting:apotheosis`): displays Eterna, Quanta, Arcana, and Clues; charges exact XP points; requires `Stable` or `Perfect` for infusion recipes |
| **Anvils (Raised Level Caps)** | Native instant anvil behavior, preserving Apotheosis / Apothic Enchanting higher level caps (e.g., *Sharpness IX*) |
| **Scrapping & Extraction Tomes** | Native instant anvil behavior (no stitching mini-game gate in `1.3.0`) |
| **Enchantment Library** | Stores and extracts enchanted books produced by Living Grimoire rituals identically to vanilla-rolled books |
| **Falling-Anvil Splitting & Obliteration** | Native instant world physics behavior |

---

## Migrating `1.2.0` Configs & Datapacks

If you are updating a modpack from `Immersive Enchanting 1.2.0` to `Immersive Enchantment 1.3.0`:

- **Server config (`immersive_enchanting-server.toml`):** Any leftover `[runeStitching]` section from `1.2.0` is unused in `1.3.0` and can be removed cleanly; table settings (`[general]`, `[difficulty]`, `[outcome]`, `[costs]`, `[limits]`, `[bypass]`, `[compat]`, `[debug]`) remain in the exact same file.
- **Datapack profiles (`enchantment_profiles`):** `1.3.0` profiles read `priority`, `selector`, `difficulty`, `pattern`, `behavior`, and `presentation` (any `1.2.0` `binding` block is ignored).
- **Practice command:** Use `/ritualpractice` or `/ritualpractice <0-5>` to rehearse table rituals (`/ritualpractice binding` was retired with `1.2.0` Rune Stitching).
