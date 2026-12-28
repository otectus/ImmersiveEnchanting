# Immersive Enchantment

**Immersive Enchantment is the successor name for Immersive Enchanting.** Back up your world and settings. Replace the old JAR on the server and all clients.

 Immersive Enchantment turns the enchanting table into a **living grimoire** right in
the world — using the same vanilla enchanting table block and inventory with no new station to craft. Lay your item on
the near cradle, seat lapis into the shoulder sockets, choose one of the three embossed bookmarks on the open book, and
press its seal. The camera arcs overhead and locks still as threads of light unspool from the pages to the steel, and
every tap, hold, chord and miss flashes directly across the item itself.

The table decides which enchantments you would receive. Your performance decides how much of that magic takes hold. A
clean ritual preserves the full result; a rough one may weaken it or fail entirely. You cannot use the ritual to pick a
different enchantment or get a higher level than the table rolled.

## How to play

1. **Place your materials by hand.** Right-click an enchanting table to open the three-quarter working view (or place a
   held item/lapis directly). Pick items from the compact hotbar strip, number keys `1–9`, mouse wheel, or the optional
   materials drawer (`E`), and set them onto the cradle and fuel sockets.
2. **Choose an offer.** Read the required level separately from the orb and fuel counts. The book shows the cost of failure before you press **Seal**.
3. **Watch the strike line.** Esc cancels freely during count-in. Tap when a filled rune meets its outline, hold through a ribbon or press both linked keys for a chord.
4. **Read the receipt.** Check the enchantments and exact cost, then choose **Take Item**. Practice is free and leaves real offers alone.

The default keys are **A**, **S**, **W**, and **D** left-to-right (lower tiers use 3 lanes: **A**, **W**, **D**). You
can rebind any lane to keyboard keys or mouse buttons under **Options > Controls > Immersive Enchantment**, and every
setup step also has a full keyboard-only path (`Tab`, arrows, `Enter`, `1–9`, `E`, `M`, `V`).

Other players nearby see only the displayed item, the articulated book, calm ambient magic, and the final binding —
your lanes, strikes, clues, grades, and score stay private.

## What your performance changes

Every enchantment starts with the table's actual roll. The ritual can keep that roll, weaken it, or lose part of it, but never add a new enchantment.

- **Perfect Binding, score 90 to 100:** Keeps the entire roll, with extra visual and sound effects to celebrate it.
- **Stable Binding, score 80 to 89:** Keeps the entire roll.
- **Frayed Binding, score 65 to 79:** Keeps a weakened version. Some enchantment levels may drop or extra enchantments may slip away.
- **Weak Binding, score 50 to 64:** Keeps a smaller portion of the roll.
- **Failed Binding, score 35 to 49:** Nothing is enchanted.
- **Shattered Binding, score below 35:** Nothing is enchanted.

On a Frayed or Weak binding, the enchantment hinted at by the offer is protected until the other enchantments have been weakened or removed. It still survives at no less than its lowest available level. The receipt spells out exactly what happened to each enchantment, including any that were hidden in the offer.

These score ranges are the defaults. A server can adjust them.

## Stronger magic, harder rituals

Ritual difficulty grows with the enchantments the table actually rolled. Higher enchantment levels, rarer magic, and offers containing several enchantments can lead to longer, faster patterns with tighter timing. More advanced rituals introduce holds (from Adept) and linked chords (from Expert).

There are six difficulty tiers: **Initiate, Apprentice, Adept, Expert, Master,** and **Arcane**. Before choosing, you can see a six-step complexity mark beside each bookmark and its tier name on the right page without revealing hidden enchantments.

## Costs and leaving a ritual

Successful bindings use the selected offer's normal experience and lapis cost. At a regular enchanting table, the three offers consume one, two, or three levels and the same number of lapis. The larger level shown on an offer is the level you need to select it, not the number of levels you lose.

**Failures have a cost by default.** A failed or abandoned ritual consumes the offer's normal experience and lapis, and the enchanting offers are rerolled. Server owners can change failed rituals to cost lapis only or nothing, and can change whether failures reroll offers.

You can press **Esc before the first rune arrives** to cancel for free. Once the ritual is underway, pressing Esc asks for a fresh second press within 3 seconds to confirm abandoning. Closing the table, disconnecting, or letting a ritual expire after it has started also counts as an abandoned binding.

## Practice without spending anything

Type **`/ritualpractice [0-5]`** (default tier 2, Adept) to rehearse with the real rune patterns and scoring at zero
cost. Near an enchanting table it rehearses right on the physical table with the real camera, tracks, and item glow;
away from a table it opens the standalone practice screen.

## Set it up your way

- **Presentation & comfort:** Choose `AUTO` (Living Grimoire on supported tables), `CINEMATIC`, or classic `SCREEN` mode
  (or press **`V`** at the table before starting to switch without reopening). Pick `SMOOTH`, `INSTANT`, or `NO_CAMERA`
  camera behavior, adjust item glow `reactionIntensity`, or enable `reducedFlash` and `reducedMotion`.
- **Accessibility:** Distinct shapes per lane (triangle, diamond, circle, star), Okabe-Ito colorblind-safe palette on by
  default, high-contrast outlines, approach-time scaling, optional text judgements and metronome, and server-capped
  client timing assist. Nothing depends on sound, color, shaders, or particles.
- **Classic layouts:** In Screen mode, both **Radial** and **Classic Lanes** layouts remain available.

## Mod compatibility

Immersive Enchantment uses the enchantments chosen by the table, including enchantments added by other mods, 1.21.1
datapack enchantments, and custom fuels tagged `#forge:enchanting_fuels` (Forge 1.20.1) or `#c:enchanting_fuels`
(NeoForge 1.21.1).

There is dedicated Living Grimoire support for **Easy Magic** (`8.x` on Forge 1.20.1; `21.1.x` on NeoForge 1.21.1 —
persistent table inventory, left-shoulder reroll medallion with catalyst count, clue projection, no duplicate floating
items) and **Apotheosis 7.x** (Forge 1.20.1) / **Apothic Enchanting 1.6.x** (NeoForge 1.21.1 — Eterna/Quanta/Arcana/Clues
stats, exact XP-point costs, level caps, and full-binding infusion rules). Unclaimed modded tables are left untouched.

## Requirements

- **Forge 1.20.1:** Minecraft `1.20.1`, Forge `47.x`, Java `17`.
- **NeoForge 1.21.1:** Minecraft `1.21.1`, NeoForge `21.1.150+`, Java `21`.
- Install the matching mod build on both the client and server for multiplayer (network protocol `3`).
- Easy Magic and Apotheosis / Apothic Enchanting are optional. Neither is needed to use Immersive Enchantment.

For updates, source code, and feedback, visit the [Immersive Enchantment GitHub repository](https://github.com/otectus/ImmersiveEnchanting).
