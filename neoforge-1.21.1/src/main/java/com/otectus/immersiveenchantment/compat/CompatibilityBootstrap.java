package com.otectus.immersiveenchantment.compat;

import com.otectus.immersiveenchantment.ImmersiveEnchantment;
import net.neoforged.fml.ModList;

/**
 * Loads dedicated integrations for mods that change the enchanting table itself. Each integration lives in its own
 * package and is reached only by name, after its mod is confirmed present, so no core class ever links against an
 * optional mod. A failing integration is disabled with one warning; the rest of the mod, and generic behaviour, carry on.
 *
 * <p>Mods that merely add enchantments need no integration: the table rolls them and the generic profile handles them.
 */
public final class CompatibilityBootstrap {

    public static void init() {
        load("easymagic", "com.otectus.immersiveenchantment.compat.easymagic.EasyMagicCompat");
        load("apothic_enchanting", "com.otectus.immersiveenchantment.compat.apotheosis.ApotheosisCompat");
    }

    private static void load(String modId, String entryClass) {
        if (!ModList.get().isLoaded(modId)) return;
        try {
            Class.forName(entryClass).getMethod("init").invoke(null);
            ImmersiveEnchantment.LOGGER.info("Immersive Enchantment integration for {} enabled", modId);
        } catch (Throwable t) {
            ImmersiveEnchantment.LOGGER.warn("Immersive Enchantment integration for {} failed to initialize and is disabled; "
                    + "that mod's enchanting is left untouched", modId, t);
        }
    }

    private CompatibilityBootstrap() {}
}
