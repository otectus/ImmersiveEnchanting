# Immersive Enchantment: Living Grimoire & Accessibility

Immersive Enchantment is designed so every player—whether playing in the 3D world-space **Living Grimoire**, preferring the classic 2D enchanting screen, navigating strictly by keyboard, or using colorblind, low-motion, or timing-assist features—can play comfortably and achieve **Perfect Bindings**.

---

## The Living Grimoire (World-Space Table)

With `tablePresentation = AUTO` (default) or `CINEMATIC`, opening any supported enchanting table (Vanilla, Easy Magic, or Apotheosis / Apothic Enchanting) keeps the real container menu alive underneath while transitioning seamlessly into a diegetic 3D workstation:

- **Subdued Approach Highlight:** Looking at an enchanting table displays a subtle prompt (*Open grimoire*, *Lay item on table*, or *Seat fuel in sockets*) without tugging your camera before you interact.
- **Single-Gesture Direct Placement:** Right-clicking an enchanting table while holding a clear enchantable item, book, or valid fuel (`#forge:enchanting_fuels` on `1.20.1` / `#c:enchanting_fuels` on `1.21.1`) opens the table and places that item directly into the cradle or sockets in one motion. Hold `Sneak` while right-clicking if you want to open without auto-placing.
- **Physical Landmarks on the Table:**
  - **Item Cradle (near edge):** Displays your actual 3D item or book resting on the table. During timed play, every `Perfect`, `Good`, `Graze`, and `Miss` flashes lane-colored arcane light directly across the item's silhouette (`item_reaction` core shader, with automatic translucent-tint fallback when external shader packs are active).
  - **Three Fuel Sockets (right shoulder):** Physically render 1 to 3 units of your seated fuel item.
  - **Articulated Grimoire:** Opens toward your approach side with three numbered offer bookmarks (**I**, **II**, **III**) on the left page and full offer terms on the right page—required player level, exact XP levels (or Apotheosis / Apothic XP points) and fuel to be spent, complexity tier, failure policy disclosure, and the embossed **Seal**.
  - **Extra Action Medallion (left shoulder, adapter-driven):** When using **Easy Magic**, exposes **Reroll Offers** alongside your available reroll catalyst count without triggering a ritual.
  - **Setup Hotbar & Materials Drawer (`E` / Items):** Pick stacks straight from the compact hotbar strip (`1–9` or mouse wheel), or press `E` (your Inventory key) / click **Items** to open the **Materials** drawer. Toggle between **Eligible** and **All Items**—ineligible stacks clearly state why (*This item is already enchanted*, *This item cannot be enchanted here*, etc.).
  - **Reading Magnifier (`M` / Read):** Enlarges the grimoire pages in place for effortless reading at any GUI scale or FOV.
  - **Outcome Receipt & Consecutive Enchanting:** After resolving, the book displays a scrollable receipt with kept/weakened/lost enchantments, exact resources spent, and your score breakdown. Collect your item with **Take Item** (`Enter`) and immediately place the next item without closing the table.

> [!TIP]
> **Using a 3D Enchanting Table Resource Pack?** Set `showDecorativeShell = false` in `config/immersive_enchanting-client.toml` to hide the mod's table rim, cradle recess, and socket metalwork overlay while keeping the floating grimoire, item, and rune lanes intact. You can also set `showFirstPersonHand = false` to hide the translucent skin-matched placement sleeve.

---

## Camera Choreography & Obstruction Safety

Motion sickness and mid-ritual camera drift are eliminated by strict camera invariants (`TableCamera`):

1. **Approach (`360 ms`):** Eases from your live eye position into a collision-checked three-quarter working pose.
2. **Working Pose (100% Still):** Never bobs or sways while you click bookmarks, sockets, or the seal.
3. **Overhead Arc (`540 ms`):** When you press **Seal**, the camera arcs overhead and **must arrive completely** before `StartRitualC2S` is sent to the server. Press `Space` or `Left-Click` during this glide to snap straight to the overhead pose, or `Esc` to cancel back to the working pose before any ritual is requested.
4. **Count-In & Timed Play (100% Frozen):** Zero camera movement, view bobbing, FOV pulsing, or screen shake ever occurs while runes are moving.
5. **Readback (`420 ms`) & Exit (`260 ms`):** Lowers smoothly back to the working view when the receipt arrives, and blends back to your live player camera when you leave.

### Camera Modes (`cameraMode`)

| Mode | Behavior |
| --- | --- |
| `SMOOTH` *(default)* | Eased transitions between player view, working view, and overhead play view (`reducedMotion = true` automatically forces instant cuts) |
| `INSTANT` | Cuts immediately to unobstructed working and overhead poses with zero camera glide |
| `NO_CAMERA` | Locks the camera at your own first-person eye level (within `4.2` blocks when unobstructed), falling back cleanly to Screen mode if your angle cannot see the table top clearly |

### Obstruction Ray-Testing & Mid-Song Emergency Fallback

- **Pre-Play Clearance Testing:** Immersive Enchantment tests multiple candidate working and overhead camera rigs (open, compact, and angled variations, plus narrow-aspect FOV adjustments) against nearby solid blocks. If every candidate angle is walled off, it switches cleanly to classic **Screen** mode (*"Could not frame an unobstructed table view; using classic screen."*) before anything starts.
- **Mid-Song Camera Protection:** Every rendered frame verifies that no third-party camera mod overrode the frozen overhead camera (`TableCamera.verifyRenderedCamera`). If an external mod hijacks the camera mid-ritual, Immersive Enchantment **automatically hands off the live ritual to linear `CLASSIC_LANES` screen mode** (*"Switched to linear screen lanes to protect your active ritual."*) while preserving your exact clock, active holds, combo, and score.

---

## Classic Screen Mode & Layouts

Press **`V`** (or click **Screen** / **Living Grimoire**) at any supported table before starting a ritual to switch freely between the 3D Living Grimoire and the traditional 2D enchanting GUI, or set `tablePresentation = "SCREEN"` permanently in `immersive_enchanting-client.toml`.

![Enchanting table GUI previewing Master ritual tier pips and cost tooltip on the third offer](/screenshots/docs/immersive-enchantment/enchanting-offer-tier-selection.webp "In classic Screen mode, a 6-step complexity gauge sits beside each offer row and the tooltip previews the ritual tier.")

When playing in Screen mode (or on standalone `/ritualpractice` away from a table), you can choose between two visual layouts via `ritualLayout`—both using identical patterns, keys, and timing windows:

- **`RADIAL` *(default)*:** Runes radiate outward from a central arcane sigil toward 3 or 4 shaped anchors around a circular binding ring.
- **`CLASSIC_LANES`:** Runes descend vertically down 3 or 4 parallel lanes toward a horizontal brass binding line above your keycaps.

![Linear Classic Lanes ritual mode showing shaped runes, linked horizontal chord bars, and A S W D keycaps](/screenshots/docs/immersive-enchantment/classic-lanes-ritual-mode.webp "Classic Lanes mode arranges runes into vertical tracks with linked horizontal bars for two-key chords.")

---

## Free Practice & World-Table Rehearsal (`/ritualpractice`)

Run **`/ritualpractice [0-5]`** (default tier `2`, *Adept*) at any time:

- **Near an Enchanting Table (within `4.5` blocks, or while looking at one):** Launches an in-world **Table Rehearsal** (*"Practice · No cost · No binding"*) directly on that physical enchanting table using the real overhead camera, tracks, and item glow (displaying your held enchantable item/book or a practice diamond sword). On NeoForge `1.21.1`, this works on any `EnchantingTableBlock` including `easymagic:enchanting_table`.
- **Away from a Table (or when `tablePresentation = SCREEN`):** Opens the standalone **Ritual Practice** screen using your configured `RADIAL` or `CLASSIC_LANES` layout.
- Nothing is sent to the server, no XP or fuel is spent, and nearby players see nothing.

---

## Accessibility & Comfort Features

Nothing in Immersive Enchantment relies on color, audio, shaders, or mouse precision alone:

| Feature | Config Key & Default | How It Helps |
| --- | --- | --- |
| **Distinct Lane Shapes** | Built-in (always on) | Every lane has a unique silhouette—**Triangle** (`▲`), **Diamond** (`◆`), **Circle** (`●`), **Four-Point Star** (`✦`)—matched on both moving runes and hollow targets, plus distinct judgement marks (4 ticks, lit rim, broken arc, cross) |
| **Okabe-Ito Colorblind Palette** | `colorblindSafeMode = true` | Enabled by default: Sky Blue (`#75C5FF`), Orange (`#FFC443`), Bluish Green (`#4FDDBA`), and Reddish Purple (`#F49AC7`). Set `false` for classic Violet/Cyan/Gold/Rose (`#B48CFF`, `#4DD8E8`, `#FFD466`, `#FF7FAF`) |
| **High-Contrast Runes** | `highContrastRunes = false` | Renders all runes in pure crisp white (`#FFFFFF`) with dark high-contrast borders and brightened anchors |
| **Server-Capped Timing Assist** | `timingAssist = 1.0` (`1.0 – 1.5`) | Widens your `Perfect`, `Good`, and `Graze` windows up to the server's `maxClientTimingAssist` cap (`1.25×` default) on both client and server |
| **Approach Reading Time** | `approachTimeMultiplier = 1.0` (`0.5 – 2.0`) | Controls how long runes remain visible on track before reaching the target without altering BPM or note spacing |
| **Reduced Motion** | `reducedMotion = false` | Replaces camera glides with instant cuts and disables floating bob, idle pulses, sleeve motion, and decorative shards |
| **Reduced Flash & Glow Intensity** | `reducedFlash = false`, `reactionIntensity = 1.0` (`0.25 – 1.5`) | Softens peak luminance spikes on item strikes while keeping relative grade cues clear |
| **Metronome & Subtitled Audio** | `metronomeCue = false`, `ritualSoundVolume = 1.0` | Optional beat-by-beat tick throughout the ritual, dedicated volume slider, and closed-caption subtitles for all `20` ritual and table sound cues |
| **Judgement & Score Readouts** | `showTimingLabels = true`, `showNumericScore = true` | Displays `Perfect` / `Good` / `Graze` / `Miss` words with crisp white borders outside the item silhouette plus live combo and accuracy text |
| **Keyboard-Only & Narrator** | Built-in (`Tab`, arrows, `Enter`, `1–9`, `E`, `M`, `V`) | Full setup, enchanting, receipt scrolling, and item pickup without touching the mouse, with automatic Minecraft Narrator announcements and warnings for unbound or duplicate lane keys |
| **5 Complete Languages** | Built-in | Full localization across English (`en_us`), Spanish (`es_es`), Brazilian Portuguese (`pt_br`), Russian (`ru_ru`), and Simplified Chinese (`zh_cn`) |
