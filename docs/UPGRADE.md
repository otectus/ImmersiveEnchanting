# Upgrading to Immersive Enchantment

Immersive Enchantment is the successor name for Immersive Enchanting. The Forge 1.20.1 build keeps the installed identity. Existing artifacts and public integration instructions make a clean namespace break unsafe. There is one mod, one registration path and no alias or data conversion.

1. Stop the server and all clients. Back up the complete save, server configuration, client configuration, options, resource packs, datapacks and previous JAR. Test a copy first.
2. Remove the old JAR. Install one matching `immersive-enchantment-<version>.jar` per instance. Keep Forge, Minecraft, dependencies and pack overrides unchanged. The artifact name changed even where the version stayed the same.
3. Check the mod list for **Immersive Enchantment**. Compare player levels, stacks, enchantments, advancements, key bindings and timing preferences before using a table. Visit an unloaded chunk, reload packs, save and restart twice. Check the log for missing mappings and network errors.
4. To roll back, stop the game and restore the original JAR **and the complete pre-upgrade backup**. Start from the restored copy. Downgrade safety for a newer save is unverified.

## Identity and compatibility contracts

| Family | Previous value | Current value | Consumers and strategy | Check |
| --- | --- | --- | --- | --- |
| Display | Immersive Enchanting | Immersive Enchantment | Forge metadata, labels, logs and listing copy use the new name. Historical release references identify the predecessor. | Inspect mods.toml and localized controls |
| Gradle root and entry type | `immersive-enchanting`, `ImmersiveEnchanting` | `ImmersiveEnchantment` | Single Forge project. Generate identity constants from gradle.properties. | Clean build and both sided launches |
| Internal Java and Gradle group | `com.otectus.immersiveenchanting` | `com.otectus.immersiveenchantment` | Move implementation, mixins, reflection, tests and fixtures together. No publication task or remote rename. | Check entry, mixin classes and refmap in JAR |
| Distribution | `immersive-enchanting-<version>.jar` | `immersive-enchantment-<version>.jar` | Keep the existing version-only suffix and original repository URL. | One distributable in build/libs |
| Loader | `immersive_enchanting` | unchanged | Forge dependencies, presence checks and lifecycle require the installed ID. | Single @Mod, matching join |
| Content, packs and data | `immersive_enchanting:*` | unchanged | Keep assets, sounds, shaders, tags, profiles, pattern sets, adapter IDs, advancement IDs and translation prefixes. The mod uses the host table and menu, with no new block, item or block entity ID to remap. | Reload an old override, check first_binding and perfect_binding, reopen a distant chunk |
| File names | `immersive_enchanting-client.toml`, `immersive_enchanting-server.toml` | unchanged | Preserve config/ and world/serverconfig/ respectively. Keep logo, mixin and refmap filenames under the same prefix. | Compare settings on restart and inspect manifest |
| Controls | `key.immersive_enchanting.bind_rune_1` through `_4` | unchanged | Preserve options.txt keys and category ID, localize visible text. | Rebind and restart |
| Public Java | `com.otectus.immersiveenchanting.api` and `.api.event`, `com.otectus.immersiveenchanting.ritual.OutcomeBand` | unchanged | Add-ons keep ImmersiveEnchantingApi, registration, event signatures and enum descriptors. Internal class paths are unsupported. | Compare public bytecode signatures, load both built-in adapter integrations |
| Commands and permissions | `/immersiveenchanting`, `/ritualpractice` | unchanged | Preserve scripts, permission node `immersive_enchanting.bypass_ritual` and practice entry. | Command and practice fixtures |
| Network | `immersive_enchanting:main`, protocol 3 | unchanged | Preserve channel, message order and payloads. Install matching builds on both sides. Ritual attempts are session state, never imported or resumed from a save. | Dedicated paid run, receipt, collection and practice |
| Test-only identifiers | `immersive_enchanting_smoketest`, `immersive_enchanting.smoketest.*`, `ie_test` | unchanged | Existing test launchers and fixture datapacks use these IDs. | Confirm no agent or GameTest classes in the release JAR |

The existing checkout has one Forge target. No separate project listing, alias dependency, new port or automatic registry rewrite is required.
