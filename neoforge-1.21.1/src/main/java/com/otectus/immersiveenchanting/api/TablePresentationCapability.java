package com.otectus.immersiveenchanting.api;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * Optional world-space table presentation capability exposed by an {@link EnchantingContextAdapter}.
 *
 * <p>Adapters that do not opt in continue to use the protected screen-based ritual flow unchanged. Returning a
 * capability indicates that the adapter's menu maps to a physical enchanting table with verified target and fuel
 * slots, known offer-clue semantics, and any adapter-specific controls declared through {@link #extraActions}.
 */
public interface TablePresentationCapability {
    /** Extra non-offer button exposed by the owning table (for example, Easy Magic's reroll). */
    record TableAction(int buttonId, Component label, Component costHint, boolean enabled) {}

    /** Optional table stats surfaced on the grimoire (for example, Apotheosis's Eterna, Quanta, Arcana). */
    record TableStats(float eterna, float quanta, float arcana, float rectification, int clues, boolean treasure) {}

    /** Menu slot index for the target item or book (vanilla: 0). */
    default int targetSlotIndex(AbstractContainerMenu menu) {
        return 0;
    }

    /** Menu slot index for enchanting fuel (vanilla: 1). */
    default int fuelSlotIndex(AbstractContainerMenu menu) {
        return 1;
    }

    /** Surface height above the block base in blocks (standard table: 12/16). */
    default double surfaceHeight() {
        return 12.0 / 16.0;
    }

    /** True if the table stores its input items persistently in the block entity (e.g. Easy Magic). */
    default boolean persistentInventory() {
        return false;
    }

    /** Adapter-specific actions available during setup (never intercepted as offers). */
    default List<TableAction> extraActions(ServerPlayer player, AbstractContainerMenu menu) {
        return List.of();
    }

    /** Optional enchanting-table statistics shown on the grimoire while preparing. */
    default Optional<TableStats> tableStats(ServerPlayer player, AbstractContainerMenu menu) {
        return Optional.empty();
    }

    /**
     * Whether a known offer snapshot represents a special transformation (such as an Apotheosis infusion)
     * already indicated by the table's own clue.
     */
    default boolean isTransformationClue(@Nullable OfferSnapshot snapshot) {
        return false;
    }
}
