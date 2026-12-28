# Immersive Enchantment: Getting Started

**Make the magic happen yourself.** Immersive Enchantment turns the enchanting table into a **Living Grimoire** right in the world—using Minecraft's real enchanting table block, menu, inventory, and enchanting economy underneath, with **no new blocks, items, or crafting recipes** to learn.

Lay your equipment or book onto the table's near cradle, seat lapis into the three shoulder sockets, choose one of the three embossed bookmarks on the open grimoire, and press its relief seal. The camera arcs overhead and locks completely still before the first beat as runes travel along 3 or 4 threads of light from the pages to your item.

---

## What Changes—and What Stays the Same

- **Zero new stations to craft:** Every vanilla enchanting table—plus supported tables from **Easy Magic** and **Apotheosis / Apothic Enchanting**—works automatically.
- **The table still chooses the roll:** Vanilla, loader, and modded enchanting rules decide which enchantments appear in the three offers.
- **Your ritual decides how cleanly that roll binds:**
  - **Clean play (`Perfect` or `Stable`)** binds 100% of the enchantments and levels the table rolled.
  - **Rough play (`Frayed` or `Weak`)** weakens the binding: secondary enchantment levels drop or secondary enchantments slip away, while the offer's hinted clue enchantment is protected until last.
  - **Failed play (`Failed` or `Shattered`)** binds nothing and leaves the item unharmed.
  - A ritual **never** adds unrolled enchantments or raises levels above what the table rolled.
- **Modded enchantments work out of the box:** Any enchantment the table can roll—including custom and datapack enchantments—works automatically without compatibility patches.
- **Anvils and grindstones stay native:** In `1.3.0`, anvils and grindstones keep their instant vanilla and modded behavior with no mini-game gate (see [Books, Anvils & Grindstones](ANVIL_AND_GRINDSTONE.md)).
- **Private play in multiplayer:** Nearby players see your displayed item (with private names and custom data stripped), the articulated book, and calm ambient magic—never your clues, lanes, strikes, or score.

---

## Requirements & Supported Platforms

Immersive Enchantment `1.3.0` ships dedicated builds for **Forge 1.20.1** and **NeoForge 1.21.1**. In multiplayer, **both the client and the server** must install the matching version (network protocol `3`).

| Component | Forge `1.20.1` | NeoForge `1.21.1` | Side | Required? | Notes |
| --- | --- | --- | --- | --- | --- |
| **Minecraft** | `1.20.1` (`[1.20.1,1.20.2)`) | `1.21.1` (`[1.21.1,1.21.2)`) | Client & Server | **Yes** | — |
| **Mod Loader** | Forge `47.0+` (built/tested on `47.4.23`) | NeoForge `21.1.150+` (`[21.1.150,21.2)`, built/tested on `21.1.268`) | Client & Server | **Yes** | — |
| **Java Runtime** | Java `17` | Java `21` | Client & Server | **Yes** | — |
| **Immersive Enchantment** | `immersive-enchantment-1.3.0.jar` | `immersive-enchantment-neoforge-1.21.1-1.3.0.jar` | Client & Server | **Yes** | Mod ID `immersive_enchanting`; protocol `3` (`PatternGenerator` v`1`) |
| **Easy Magic** | `8.x` (tested with `8.0.1` + Puzzles Lib) | `21.1.x` (tested with `21.1.4` + Puzzles Lib `21.1.66`) | Client & Server | Optional | Persistent table inventory, left-shoulder **Reroll Offers** medallion, no duplicate floating items |
| **Apotheosis / Apothic Enchanting** | **Apotheosis `7.x`** (tested with `7.4.8` + Placebo `8.6.3` + Apothic Attributes `1.3.7` + Patchouli) | **Apothic Enchanting `1.6.x`** (tested with `1.6.4` + Placebo `9.9.4` + Apothic Attributes `2.11.0` + Patchouli `1.21.1-93`) | Client & Server | Optional | Eterna/Quanta/Arcana/Clues stats, XP-point costs, higher level caps, infusion full-binding rules |

> [!NOTE]
> **Upgrading from Immersive Enchanting (`1.0.x` – `1.2.0`)?** Replace the old `immersive-enchanting-*.jar` with the new `immersive-enchantment-1.3.0` JAR on both clients and servers. The internal mod ID (`immersive_enchanting`), config filenames, keybinds, datapack namespaces, and advancements are preserved so existing worlds and configs carry over cleanly.

---

## Controls & Keybinds

### Rune-Binding Keys (Configurable in *Options > Controls > Immersive Enchantment*)

Binding keys are active **only while a ritual or practice run is playing**, using an isolated key-conflict context so sharing `A`, `S`, `W`, and `D` with movement never triggers keybind conflicts. Mouse buttons are also supported, and on-screen keycaps always display your actual bindings.

| Control | Default Key | Lane Shape | Used In |
| --- | --- | --- | --- |
| **Bind Rune: Left** (`key.immersive_enchanting.bind_rune_1`) | `A` | Triangle (`▲`) | All rituals (3-lane & 4-lane) |
| **Bind Rune: Down** (`key.immersive_enchanting.bind_rune_2`) | `S` | Diamond (`◆`) | 4-lane rituals (**Adept** Tier 2 and above) |
| **Bind Rune: Up** (`key.immersive_enchanting.bind_rune_3`) | `W` | Circle (`●`) | All rituals (middle lane in 3-lane; 3rd lane in 4-lane) |
| **Bind Rune: Right** (`key.immersive_enchanting.bind_rune_4`) | `D` | Four-Point Star (`✦`) | All rituals (3-lane & 4-lane) |

### Living Grimoire Setup & Table Navigation

Every step at the enchanting table can be performed with the **mouse**, the **keyboard alone**, or both:

| Action | Mouse Input | Keyboard Input | Notes |
| --- | --- | --- | --- |
| **Open table / Direct-place held item** | `Right-Click` enchanting table | — | Holding a clear enchantable item/book or fuel while right-clicking places it directly on open (hold `Sneak` to open without auto-placing) |
| **Pick a hotbar stack** | Click compact hotbar strip or `Mouse Wheel` | `1` – `9` | Highlights a source stack without closing the view |
| **Toggle Materials drawer** | Click **Items** button | Inventory key (`E`) | Browse your full inventory (`Eligible` or `All Items`) |
| **Place / Swap / Take item on Cradle** | `Left-Click` cradle | Focus cradle (`Tab`) + `Enter` | Places your selected/held item, swaps with an occupied cradle, or retrieves the finished item |
| **Fill / Take fuel in Sockets** | `Left-Click` sockets (fill up to 3 / take all)<br>`Right-Click` sockets (seat or take 1)<br>`Shift + Click` (seat stack) | Focus sockets (`Tab`) + `Enter` (fill to 3 / take all)<br>`Ctrl + Enter` (1 unit)<br>`Shift + Enter` (stack) | Accepts Lapis Lazuli or any `#forge:enchanting_fuels` (`1.20.1`) / `#c:enchanting_fuels` (`1.21.1`) item |
| **Cycle table landmarks** | Hover parts directly | `Tab` / `Shift + Tab` | Cycles Cradle, Sockets, Bookmarks I–III, Seal, Extra Action, Items, Read, and Screen (with Narrator announcements) |
| **Browse offer bookmarks** | Hover or `Left-Click` Bookmark **I**, **II**, or **III** | `Up` / `Down` arrows + `Enter` | Inspects required level, actual XP & fuel cost, difficulty pips, and failure rules without starting |
| **Magnify grimoire pages** | Click **Read** button | `M` | Enlarges the open grimoire spread for easier reading |
| **Switch Living Grimoire ↔ Classic Screen** | Click **Screen** / **Living Grimoire** button | `V` | Switches views freely before a ritual starts without closing the menu |
| **Start ritual (Press the Seal)** | `Left-Click` embossed **Seal** on right page | Focus **Seal** + `Enter` | Requires a bookmark to be selected first so offers cannot start by accident |
| **Skip overhead camera transition** | `Left-Click` during camera glide | `Space` during camera glide | Snaps straight to the still overhead play view (never injects an accidental rune strike) |
| **Cancel / Back out / Abandon** | — | `Esc` | Setup: backs out one layer at a time. Count-in: **cancels for free**. Mid-ritual: requires a fresh second `Esc` press within `3 seconds` to confirm abandoning |
| **Scroll long outcome receipts** | `Mouse Wheel` on receipt | `Up` / `Down` arrows on receipt | Scrolls enchantment lists with more than 3 entries |

---

## Your First 10 Minutes

![Candlelit bookshelves framing an enchanting table altar inside an Enchanter's library](/screenshots/docs/immersive-enchantment/enchanters-library-altar.webp "Fifteen bookshelves surround the vanilla enchanting table—no new blocks or recipes are needed.")

1. **Rehearse risk-free (optional):** Stand within `4.5` blocks of an enchanting table and run `/ritualpractice` (defaults to Tier `2`, *Adept*, or pass `0`–`5` such as `/ritualpractice 0`). You will rehearse right on the physical table with the real camera, rune lanes, and item glow at **zero cost**—or away from a table on the standalone practice screen.
2. **Open the Living Grimoire:** Walk up to an enchanting table and `Right-Click` it. The camera glides (`360 ms`) into a steady three-quarter working pose. If you right-clicked while holding a sword, tool, armor piece, book, or lapis, it seats onto the table automatically.
3. **Seat your item and fuel:** Place an enchantable item or book onto the near **Item Cradle** and up to 3 lapis into the right-shoulder **Fuel Sockets** using your hotbar (`1–9`), mouse wheel, or the **Items** drawer (`E`).
4. **Inspect the three bookmarks:** Click Bookmark **I**, **II**, or **III** on the left page (or press `Up`/`Down` + `Enter`). The right page clearly separates **eligibility** (*Requires level 30*) from **what you actually spend** (*3 experience levels and 3 lapis*, or exact XP points with Apotheosis / Apothic Enchanting), shows the 6-pip complexity tier (*Initiate* through *Arcane*), and states the server's failure terms below the book.
5. **Press the Seal and watch the count-in:** Click **Seal** on the right page. The camera arcs overhead (`540 ms`) and locks **100% still** before requesting the ritual. Three count-in ticks pulse along the brass strike line—pressing `Esc` during count-in cancels for free.
6. **Bind the incoming runes:**
   - **Tap:** Press the matching lane key (`A`, `W`, `D` on 3 lanes; `A`, `S`, `W`, `D` on 4 lanes) as the filled rune enters its hollow target outline.
   - **Hold (Adept+):** Press as the rune head arrives, hold smoothly while the glowing ribbon feeds your item, and release at the tail cap.
   - **Chord (Expert+):** Press both linked keys simultaneously when a horizontal bar joins two runes.
7. **Read the receipt and continue:** Once the server settles the roll, the grimoire turns to an **Outcome Receipt** listing every kept (`✔`), weakened (`▼`), or lost (`✖`) enchantment alongside your score breakdown and exact debit. After a brief `600 ms` guard (preventing leftover ritual key presses from dismissing the page), click **Take Item** (or press `Enter`) to collect your gear, or click **Back to offers** / select your next item to keep enchanting without closing the table.

---

## Advancements

Immersive Enchantment includes three advancements under its own advancement tab (awarded automatically from server code when rituals resolve; nothing in the mod is locked behind them):

| Advancement | ID | How to Unlock |
| --- | --- | --- |
| **Immersive Enchantment** | `immersive_enchanting:root` | Unlocked automatically alongside your first successful binding |
| **First Binding** | `immersive_enchanting:first_binding` | Complete an enchanting ritual and bind at least one enchantment |
| **Perfect Binding** | `immersive_enchanting:perfect_binding` | Achieve a **Perfect Binding** (`90–100` score by default) on a real enchanting ritual |

---

## Next Steps

- Dive into timing windows, complexity tiers, score weights, and partial downgrade priority in [Enchanting Rituals](ENCHANTING_RITUALS.md).
- See how book enchanting, anvil upgrades, and grindstone resets fit together in [Books, Anvils & Grindstones](ANVIL_AND_GRINDSTONE.md).
- Customize camera behavior, classic screen layouts, and accessibility options in [Living Grimoire & Accessibility](WORKSTATIONS_AND_ACCESSIBILITY.md).
