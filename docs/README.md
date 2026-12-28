# Immersive Enchantment Documentation

Welcome to the **Immersive Enchantment `1.3.0`** (*The Living Grimoire*) documentation for **Minecraft 1.20.1 (Forge)** and **Minecraft 1.21.1 (NeoForge)**.

## For Players

| Guide | What it covers |
| --- | --- |
| [Getting Started](GETTING_STARTED.md) | Supported platforms (`1.20.1` Forge & `1.21.1` NeoForge), installation, mouse & keyboard controls, your first ritual walkthrough, and advancements |
| [Enchanting Rituals](ENCHANTING_RITUALS.md) | Taps, holds, chords, timing windows, complexity calculation, the 6 difficulty tiers, score formula, arcane value downgrades, primary protection, and failure costs |
| [Books, Anvils & Grindstones](ANVIL_AND_GRINDSTONE.md) | Enchanting plain books, preserving custom names/components, upgrading `Frayed` or `Weak` rolls on anvils, resetting items on grindstones, and `1.3.0` retirement of `1.2.0` Rune Stitching |
| [Living Grimoire & Accessibility](WORKSTATIONS_AND_ACCESSIBILITY.md) | World-space table landmarks, camera choreography & safe fallbacks, classic `RADIAL` and `CLASSIC_LANES` screen layouts, `/ritualpractice` table rehearsal, and accessibility options |
| [FAQ & Troubleshooting](FAQ.md) | Quick answers on binding outcomes, abandonment rules, camera obstructions, keybind warnings, `1.2` → `1.3.0` upgrades, infusions, and reporting bugs |

## For Server Owners, Pack Makers & Developers

| Guide | What it covers |
| --- | --- |
| [Commands & Permissions](COMMANDS.md) | Client `/ritualpractice` command, all `/immersiveenchanting` operator diagnostic & session subcommands, and the `immersive_enchanting.bypass_ritual` permission node |
| [Configuration](CONFIGURATION.md) | Complete reference for `immersive_enchanting-server.toml` and `immersive_enchanting-client.toml` keys, defaults, ranges, reload rules, and modpack `defaultconfigs` |
| [Pack Authors & Datapacks](PACK_AUTHORS.md) | Inline JSON schemas for `enchantment_profiles` and `pattern_sets`, all 15 built-in motifs, `#forge:enchanting_fuels` vs `#c:enchanting_fuels`, bundled profiles, and resource-pack assets |
| [Compatibility & Java API](COMPATIBILITY.md) | Forge `1.20.1` vs NeoForge `1.21.1` parity matrix, multiplayer protocol `3` & observer privacy, Easy Magic & Apotheosis / Apothic Enchanting adapters, upgrade safety, and `com.otectus.immersiveenchanting.api` |

## Engineering & Release References

| Document | Purpose |
| --- | --- |
| [Upgrading to Immersive Enchantment](UPGRADE.md) | Preserved `immersive_enchanting` identity contracts, backup checklist, and rollback procedure |
| [Cross-Loader Feature Parity](CROSS_LOADER_PARITY.md) | Subsystem-by-subsystem parity matrix comparing Forge `1.20.1` and NeoForge `1.21.1` |
| [NeoForge 1.21.1 Port Report](NEOFORGE_1.21.1_PORT_REPORT.md) | Technical architecture of dynamic `Holder<Enchantment>`, `DataComponents`, `CustomPacketPayload`, shaders, and 1.21.1 compat adapters |
| [NeoForge 1.21.1 Testing Report](NEOFORGE_1.21.1_TESTING.md) | JUnit, GameTest, client smoke-test, and dedicated-server verification results on NeoForge `1.21.1` |
| [Forge Release Verification](VERIFICATION.md) | Build hashes, GameTest, strike-mask layering, and upgrade verification notes for Forge `1.20.1` |
